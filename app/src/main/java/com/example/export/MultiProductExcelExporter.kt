package com.example.export

import android.content.Context
import android.graphics.Bitmap
import com.example.data.local.AlertLevel
import com.example.data.local.ExpiryAlertSettingsEntity
import com.example.data.local.ExpiryEvaluator
import com.example.data.local.ProductListItem
import com.example.media.MediaStorageManager
import com.example.util.DateUtils
import com.example.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates a genuine standards-compliant Microsoft Excel (.xlsx / OOXML) workbook
 * honoring every option in [ShareExportConfig]: custom report title, general notes,
 * compact/detailed layout, dynamic column visibility, grouped-by-supplier vs flat list,
 * and currency-separated grand totals / per-supplier subtotals.
 */
object MultiProductExcelExporter {

    private const val EMU_PER_PIXEL = 9525L

    private data class CellSpec(
        val col: Int,
        val text: String,
        val styleId: Int,
        val isNumeric: Boolean = false
    )

    private data class RowSpec(
        val cells: List<CellSpec>,
        val heightPt: Double
    )

    private data class EncodedProductImage(
        val bytes: ByteArray,
        val widthPx: Int,
        val heightPx: Int
    )

    private data class ImageAnchor(
        val imageNumberOneBased: Int,
        val rowZeroBased: Int,
        val colZeroBased: Int,
        val image: EncodedProductImage
    )

    suspend fun exportBundleExcel(
        context: Context,
        bundle: MultiProductShareBundle,
        settings: ExpiryAlertSettingsEntity,
        mediaStorage: MediaStorageManager
    ): File = withContext(Dispatchers.IO) {
        require(!bundle.isEmpty) { "لا توجد أصناف محددة للتصدير." }
        mediaStorage.cleanupExportsCache()

        val cfg = bundle.config
        val stamp = System.currentTimeMillis() / 1000L
        val titleBase = cfg.reportTitle.ifBlank {
            if (bundle.isSingleSupplier) bundle.groups.first().supplierName else "multi_${bundle.totalProducts}items"
        }
        val outFile = File(mediaStorage.exportsDir, "nahbal_${sanitizeFileName(titleBase)}_${stamp}.xlsx")

        val generatedAt = DateUtils.formatDateTime(System.currentTimeMillis())
        val effectiveGroup = cfg.includeSupplierInfo && cfg.groupBySupplier
        val includeSupplierCol = cfg.includeSupplierInfo && (!cfg.groupBySupplier || !bundle.isSingleSupplier)
        val isCompact = cfg.layoutMode == ShareLayoutMode.COMPACT

        val encodedImages = mutableMapOf<Long, EncodedProductImage>()
        if (cfg.showImages) {
            bundle.allItems.forEach { item ->
                val imgFile = MultiProductShareHelper.resolveProductImageFile(item) ?: return@forEach
                val bmp = mediaStorage.decodeImageForExport(imgFile.absolutePath, maxDim = 320) ?: return@forEach
                try {
                    val baos = ByteArrayOutputStream()
                    if (bmp.compress(Bitmap.CompressFormat.JPEG, 84, baos)) {
                        encodedImages[item.product.id] = EncodedProductImage(
                            bytes = baos.toByteArray(),
                            widthPx = bmp.width,
                            heightPx = bmp.height
                        )
                    }
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }
        }
        val includeImageCol = cfg.showImages && encodedImages.isNotEmpty()
        val imageColIndex = if (includeImageCol) 1 else -1

        val headers = buildList {
            add("#")
            if (includeImageCol) add("الصورة")
            if (includeSupplierCol) add("المورد")
            add("اسم الصنف (عربي)")
            if (!isCompact) add("الاسم الإنجليزي")
            if (cfg.showIngredient) add("المادة العلمية")
            if (cfg.showStrength) add("التركيز والوحدة")
            if (cfg.showDosageForm) add("الشكل العلاجي")
            if (cfg.showQuantity) add("الكمية")
            if (cfg.showPrice) {
                add("السعر")
                add("العملة")
            }
            if (cfg.showExpiry) {
                add("تاريخ الانتهاء")
                if (!isCompact) add("حالة الصلاحية")
            }
            if (cfg.showOrigin) add("بلد المنشأ")
            if (cfg.showNotes && !isCompact) add("ملاحظات")
        }
        val colCount = headers.size
        val lastCol = colName(colCount - 1)

        val rows = mutableListOf<RowSpec>()
        val merges = mutableListOf<String>()
        val imageAnchors = mutableListOf<ImageAnchor>()

        // Row 1: Title Banner
        val bannerTitle = cfg.reportTitle.trim().ifBlank {
            if (bundle.isSingleSupplier && effectiveGroup) {
                "نهبل فارما — قائمة الأصناف (${bundle.groups.first().supplierName})"
            } else if (cfg.includeSupplierInfo) {
                "نهبل فارما — قائمة الأصناف متعددة الموردين"
            } else {
                "نهبل فارما — قائمة الأصناف الدوائية"
            }
        }
        rows += RowSpec(cells = listOf(CellSpec(0, bannerTitle, 1)), heightPt = 36.0)
        merges += "A1:${lastCol}1"

        // Row 2: Summary Strip
        val summaryText = if (bundle.isSingleSupplier && effectiveGroup) {
            val g = bundle.groups.first()
            buildString {
                append("المورد: ${g.supplierName}  •  عدد الأصناف: ${bundle.totalProducts}")
                if (g.supplierPhone.isNotBlank()) append("  •  هاتف: ${g.supplierPhone}")
                if (g.supplierManagerPhone.isNotBlank()) append("  •  المدير: ${g.supplierManagerPhone}")
                if (g.supplierSalesPhone.isNotBlank()) append("  •  المبيعات: ${g.supplierSalesPhone}")
                append("  •  ${cfg.layoutMode.labelAr}  •  $generatedAt")
            }
        } else if (cfg.includeSupplierInfo) {
            "إجمالي الأصناف: ${bundle.totalProducts}  •  عدد الموردين: ${bundle.totalSuppliers}  •  ${cfg.layoutMode.labelAr}  •  $generatedAt"
        } else {
            "إجمالي الأصناف: ${bundle.totalProducts}  •  ${cfg.layoutMode.labelAr}  •  $generatedAt"
        }
        rows += RowSpec(cells = listOf(CellSpec(0, summaryText, 2)), heightPt = 24.0)
        merges += "A2:${lastCol}2"

        // Optional General Notes Row
        if (cfg.generalNotes.isNotBlank()) {
            val rNum = rows.size + 1
            val lines = countLines(cfg.generalNotes, 72)
            rows += RowSpec(cells = listOf(CellSpec(0, "ملاحظات عامة: ${cfg.generalNotes.trim()}", 8)), heightPt = (lines * 18.0 + 8.0).coerceAtLeast(24.0))
            merges += "A$rNum:${lastCol}$rNum"
        }

        // Blank spacer
        rows += RowSpec(cells = emptyList(), heightPt = 8.0)

        fun addTableHeaderRow() {
            rows += RowSpec(cells = headers.mapIndexed { idx, h -> CellSpec(idx, h, 4) }, heightPt = 26.0)
        }

        fun addProductRow(globalIdx: Int, item: ProductListItem, alt: Boolean) {
            val p = item.product
            val eval = ExpiryEvaluator.evaluate(p.expiryDateEpochDay, settings)
            val textStyle = if (alt) 6 else 5
            val expiryStyle = when (eval.level) {
                AlertLevel.VALID -> 7
                AlertLevel.EARLY, AlertLevel.IMPORTANT -> 8
                AlertLevel.URGENT, AlertLevel.CRITICAL, AlertLevel.EXPIRED -> 9
            }
            val cells = mutableListOf<CellSpec>()
            var c = 0
            cells += CellSpec(c++, globalIdx.toString(), 10, isNumeric = true)
            if (includeImageCol) {
                val img = encodedImages[p.id]
                cells += CellSpec(c++, if (img != null) "" else "—", 12)
            }
            if (includeSupplierCol) cells += CellSpec(c++, item.supplierName, textStyle)
            cells += CellSpec(c++, p.nameAr.ifBlank { p.nameEn.ifBlank { "—" } }, textStyle)
            if (!isCompact) cells += CellSpec(c++, p.nameEn.ifBlank { "—" }, textStyle)
            if (cfg.showIngredient) {
                val ing = buildString {
                    if (p.ingredientAr.isNotBlank()) append(p.ingredientAr)
                    if (p.ingredientAr.isNotBlank() && p.ingredientEn.isNotBlank()) append(" / ")
                    if (p.ingredientEn.isNotBlank()) append(p.ingredientEn)
                }.ifBlank { "—" }
                cells += CellSpec(c++, ing, textStyle)
            }
            if (cfg.showStrength) {
                val strength = FormatUtils.formatStrength(p.strengthValue, p.strengthUnit)
                    .replace("\u2066", "").replace("\u2069", "").ifBlank { "—" }
                cells += CellSpec(c++, strength, 12)
            }
            if (cfg.showDosageForm) cells += CellSpec(c++, p.dosageFormAr.ifBlank { "—" }, textStyle)
            if (cfg.showQuantity) cells += CellSpec(c++, FormatUtils.formatNumber(p.quantity), 10, isNumeric = true)
            if (cfg.showPrice) {
                cells += CellSpec(c++, FormatUtils.formatNumber(p.price), 11, isNumeric = true)
                cells += CellSpec(c++, p.currencyCode.ifBlank { "YER" }, 12)
            }
            if (cfg.showExpiry) {
                cells += CellSpec(c++, p.expiryDateEpochDay?.let { DateUtils.formatFullDate(it) } ?: "غير محدد", 12)
                if (!isCompact) cells += CellSpec(c++, if (p.expiryDateEpochDay != null) eval.level.labelAr else "بدون تاريخ", expiryStyle)
            }
            if (cfg.showOrigin) cells += CellSpec(c++, p.countryOfOrigin.ifBlank { "—" }, textStyle)
            if (cfg.showNotes && !isCompact) cells += CellSpec(c, p.notes.ifBlank { "—" }, textStyle)

            val maxLines = cells.maxOf { countLines(it.text, 24) }.coerceAtLeast(1)
            val minImageHeight = when {
                includeImageCol && isCompact -> 48.0
                includeImageCol -> 58.0
                else -> 22.0
            }
            val rowZeroBased = rows.size
            rows += RowSpec(cells = cells, heightPt = (maxLines * 17.5 + 8.0).coerceAtLeast(minImageHeight))
            if (includeImageCol) {
                encodedImages[p.id]?.let { img ->
                    imageAnchors += ImageAnchor(
                        imageNumberOneBased = imageAnchors.size + 1,
                        rowZeroBased = rowZeroBased,
                        colZeroBased = imageColIndex,
                        image = img
                    )
                }
            }
        }

        var globalIndex = 0
        if (effectiveGroup) {
            if (bundle.isSingleSupplier) addTableHeaderRow()
            bundle.groups.forEachIndexed { gIdx, group ->
                if (!bundle.isSingleSupplier) {
                    if (gIdx > 0) rows += RowSpec(cells = emptyList(), heightPt = 10.0)
                    val rNum = rows.size + 1
                    val phones = listOfNotNull(
                        group.supplierPhone.takeIf { it.isNotBlank() }?.let { "هاتف: $it" },
                        group.supplierManagerPhone.takeIf { it.isNotBlank() }?.let { "مدير: $it" },
                        group.supplierSalesPhone.takeIf { it.isNotBlank() }?.let { "مبيعات: $it" }
                    )
                    val phoneSuffix = if (phones.isNotEmpty()) " — ${phones.joinToString(" | ")}" else ""
                    rows += RowSpec(
                        cells = listOf(CellSpec(0, "المورد ${gIdx + 1}: ${group.supplierName} (${group.items.size} صنف)$phoneSuffix", 3)),
                        heightPt = 26.0
                    )
                    merges += "A$rNum:${lastCol}$rNum"
                    addTableHeaderRow()
                }
                group.items.forEachIndexed { idx, item ->
                    globalIndex++
                    addProductRow(globalIndex, item, idx % 2 == 1)
                }
                if (cfg.showTotals && group.totalsByCurrency.isNotEmpty()) {
                    val rNum = rows.size + 1
                    val totLine = group.totalsByCurrency.joinToString("  |  ") {
                        "${FormatUtils.formatGrouped(it.totalValue)} ${it.currencyCode}"
                    }
                    rows += RowSpec(
                        cells = listOf(CellSpec(0, "إجمالي ${group.supplierName}: $totLine", 2)),
                        heightPt = 23.0
                    )
                    merges += "A$rNum:${lastCol}$rNum"
                }
            }
        } else {
            addTableHeaderRow()
            bundle.allItems.forEachIndexed { idx, item ->
                globalIndex++
                addProductRow(globalIndex, item, idx % 2 == 1)
            }
        }

        // Grand Totals Section (strictly separated by currency)
        if (cfg.showTotals && bundle.totalsByCurrency.isNotEmpty()) {
            rows += RowSpec(cells = emptyList(), heightPt = 10.0)
            val hdrRow = rows.size + 1
            rows += RowSpec(cells = listOf(CellSpec(0, "الإجمالي الكلي حسب العملة (${bundle.totalProducts} صنف)", 3)), heightPt = 25.0)
            merges += "A$hdrRow:${lastCol}$hdrRow"
            bundle.totalsByCurrency.forEach { t ->
                val rNum = rows.size + 1
                rows += RowSpec(
                    cells = listOf(
                        CellSpec(0, "${FormatUtils.formatGrouped(t.totalValue)} ${t.currencyCode} — ${t.itemCount} صنف • إجمالي الكمية: ${FormatUtils.formatQuantity(t.totalQuantity)}", 2)
                    ),
                    heightPt = 22.0
                )
                merges += "A$rNum:${lastCol}$rNum"
            }
        }

        val colWidths = DoubleArray(colCount) { idx ->
            when (headers[idx]) {
                "#" -> 6.0
                "الصورة" -> 13.5
                "المورد" -> 26.0
                "اسم الصنف (عربي)" -> 24.0
                "الاسم الإنجليزي" -> 24.0
                "المادة العلمية" -> 28.0
                "التركيز والوحدة" -> 16.0
                "الشكل العلاجي" -> 16.0
                "الكمية" -> 12.0
                "السعر" -> 14.0
                "العملة" -> 10.0
                "تاريخ الانتهاء" -> 15.0
                "حالة الصلاحية" -> 16.0
                "بلد المنشأ" -> 15.0
                "ملاحظات" -> 26.0
                else -> 16.0
            }
        }

        val hasImages = imageAnchors.isNotEmpty()
        ZipOutputStream(FileOutputStream(outFile)).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", buildContentTypesXml(hasImages))
            writeZipEntry(zip, "_rels/.rels", buildRootRelsXml())
            writeZipEntry(zip, "docProps/app.xml", buildAppXml())
            writeZipEntry(zip, "docProps/core.xml", buildCoreXml(bannerTitle))
            writeZipEntry(zip, "xl/workbook.xml", buildWorkbookXml())
            writeZipEntry(zip, "xl/_rels/workbook.xml.rels", buildWorkbookRelsXml())
            writeZipEntry(zip, "xl/styles.xml", buildStylesXml())
            writeZipEntry(zip, "xl/worksheets/sheet1.xml", buildSheetXml(rows, colWidths, merges, hasImages))
            if (hasImages) {
                writeZipEntry(zip, "xl/worksheets/_rels/sheet1.xml.rels", buildSheetRelsXml())
                writeZipEntry(zip, "xl/drawings/drawing1.xml", buildDrawingXml(imageAnchors, isCompact))
                writeZipEntry(zip, "xl/drawings/_rels/drawing1.xml.rels", buildDrawingRelsXml(imageAnchors))
                imageAnchors.forEach { anchor ->
                    zip.putNextEntry(ZipEntry("xl/media/product_image_${anchor.imageNumberOneBased}.jpg"))
                    zip.write(anchor.image.bytes)
                    zip.closeEntry()
                }
            }
        }

        outFile
    }

    private fun writeZipEntry(zip: ZipOutputStream, path: String, content: String) {
        zip.putNextEntry(ZipEntry(path))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun buildContentTypesXml(hasImages: Boolean): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        if (hasImages) append("""<Default Extension="jpg" ContentType="image/jpeg"/>""")
        append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        append("""<Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
        if (hasImages) {
            append("""<Override PartName="/xl/drawings/drawing1.xml" ContentType="application/vnd.openxmlformats-officedocument.drawing+xml"/>""")
        }
        append("""<Override PartName="/docProps/core.xml" ContentType="application/vnd.openxmlformats-package.core-properties+xml"/>""")
        append("""<Override PartName="/docProps/app.xml" ContentType="application/vnd.openxmlformats-officedocument.extended-properties+xml"/>""")
        append("""</Types>""")
    }

    private fun buildRootRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/metadata/core-properties" Target="docProps/core.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/extended-properties" Target="docProps/app.xml"/>
</Relationships>"""

    private fun buildAppXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Properties xmlns="http://schemas.openxmlformats.org/officeDocument/2006/extended-properties">
  <Application>Nahbal Pharma</Application>
</Properties>"""

    private fun buildCoreXml(title: String): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties" xmlns:dc="http://purl.org/dc/elements/1.1/">
  <dc:title>${xmlEscape(title)}</dc:title>
  <dc:creator>نهبل فارما</dc:creator>
</cp:coreProperties>"""

    private fun buildWorkbookXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="قائمة الأصناف" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""

    private fun buildWorkbookRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    private fun buildStylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <numFmts count="1">
    <numFmt numFmtId="164" formatCode="#,##0.##"/>
  </numFmts>
  <fonts count="8">
    <font><sz val="11"/><name val="Arial"/></font>
    <font><b/><sz val="14"/><color rgb="FFFFFFFF"/><name val="Arial"/></font>
    <font><b/><sz val="10"/><color rgb="FF004D43"/><name val="Arial"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Arial"/></font>
    <font><b/><sz val="10"/><color rgb="FF141D1B"/><name val="Arial"/></font>
    <font><sz val="10"/><color rgb="FF141D1B"/><name val="Arial"/></font>
    <font><b/><sz val="10"/><color rgb="FF0E7A56"/><name val="Arial"/></font>
    <font><b/><sz val="10"/><color rgb="FFB3261E"/><name val="Arial"/></font>
  </fonts>
  <fills count="8">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF006B5E"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFE3F5EE"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF2B5B6C"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFDAEBE4"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFF4F7F6"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFFDECEB"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFBECBC7"/></left>
      <right style="thin"><color rgb="FFBECBC7"/></right>
      <top style="thin"><color rgb="FFBECBC7"/></top>
      <bottom style="thin"><color rgb="FFBECBC7"/></bottom>
      <diagonal/>
    </border>
  </borders>
  <cellStyleXfs count="1">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
  </cellStyleXfs>
  <cellXfs count="13">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1">
      <alignment horizontal="center" vertical="center" wrapText="1" readingOrder="2"/>
    </xf>
    <xf numFmtId="0" fontId="2" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1">
      <alignment horizontal="center" vertical="center" wrapText="1" readingOrder="2"/>
    </xf>
    <xf numFmtId="0" fontId="3" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1">
      <alignment horizontal="right" vertical="center" wrapText="1" readingOrder="2"/>
    </xf>
    <xf numFmtId="0" fontId="4" fillId="5" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1">
      <alignment horizontal="center" vertical="center" wrapText="1" readingOrder="2"/>
    </xf>
    <xf numFmtId="0" fontId="5" fillId="0" borderId="1" xfId="0" applyFont="1" applyBorder="1" applyAlignment="1">
      <alignment horizontal="right" vertical="center" wrapText="1" readingOrder="2"/>
    </xf>
    <xf numFmtId="0" fontId="5" fillId="6" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1">
      <alignment horizontal="right" vertical="center" wrapText="1" readingOrder="2"/>
    </xf>
    <xf numFmtId="0" fontId="6" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1">
      <alignment horizontal="center" vertical="center" wrapText="1" readingOrder="2"/>
    </xf>
    <xf numFmtId="0" fontId="4" fillId="6" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1">
      <alignment horizontal="center" vertical="center" wrapText="1" readingOrder="2"/>
    </xf>
    <xf numFmtId="0" fontId="7" fillId="7" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1">
      <alignment horizontal="center" vertical="center" wrapText="1" readingOrder="2"/>
    </xf>
    <xf numFmtId="164" fontId="4" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyBorder="1" applyAlignment="1">
      <alignment horizontal="center" vertical="center"/>
    </xf>
    <xf numFmtId="164" fontId="6" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyBorder="1" applyAlignment="1">
      <alignment horizontal="center" vertical="center"/>
    </xf>
    <xf numFmtId="0" fontId="4" fillId="0" borderId="1" xfId="0" applyFont="1" applyBorder="1" applyAlignment="1">
      <alignment horizontal="center" vertical="center" readingOrder="1"/>
    </xf>
  </cellXfs>
</styleSheet>"""

    private fun buildSheetXml(
        rows: List<RowSpec>,
        colWidths: DoubleArray,
        merges: List<String>,
        hasImages: Boolean
    ): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        append("""<sheetViews><sheetView workbookViewId="0" rightToLeft="1" showGridLines="1"/></sheetViews>""")
        append("""<cols>""")
        colWidths.forEachIndexed { idx, w ->
            val oneBased = idx + 1
            append("""<col min="$oneBased" max="$oneBased" width="$w" customWidth="1"/>""")
        }
        append("""</cols>""")
        append("""<sheetData>""")
        rows.forEachIndexed { rIdx, row ->
            val rNum = rIdx + 1
            append("""<row r="$rNum" ht="${row.heightPt}" customHeight="1">""")
            row.cells.forEach { cell ->
                val ref = "${colName(cell.col)}$rNum"
                if (cell.isNumeric && cell.text.toDoubleOrNull() != null) {
                    append("""<c r="$ref" s="${cell.styleId}"><v>${cell.text}</v></c>""")
                } else {
                    val safeText = sanitizeFormulaInjection(cell.text)
                    append("""<c r="$ref" s="${cell.styleId}" t="inlineStr"><is><t xml:space="preserve">${xmlEscape(safeText)}</t></is></c>""")
                }
            }
            append("""</row>""")
        }
        append("""</sheetData>""")
        if (merges.isNotEmpty()) {
            append("""<mergeCells count="${merges.size}">""")
            merges.forEach { append("""<mergeCell ref="$it"/>""") }
            append("""</mergeCells>""")
        }
        if (hasImages) {
            append("""<drawing r:id="rId1"/>""")
        }
        append("""</worksheet>""")
    }

    private fun buildSheetRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/drawing" Target="../drawings/drawing1.xml"/>
</Relationships>"""

    private fun buildDrawingRelsXml(anchors: List<ImageAnchor>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        anchors.forEach { a ->
            append("""<Relationship Id="rId${a.imageNumberOneBased}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="../media/product_image_${a.imageNumberOneBased}.jpg"/>""")
        }
        append("""</Relationships>""")
    }

    private fun buildDrawingXml(anchors: List<ImageAnchor>, isCompact: Boolean): String = buildString {
        val maxBoxPx = if (isCompact) 54.0 else 66.0
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<xdr:wsDr xmlns:xdr="http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        anchors.forEach { a ->
            val w = a.image.widthPx.toDouble().coerceAtLeast(1.0)
            val h = a.image.heightPx.toDouble().coerceAtLeast(1.0)
            val scale = minOf(maxBoxPx / w, maxBoxPx / h)
            val cx = (w * scale * EMU_PER_PIXEL).toLong().coerceAtLeast(100_000L)
            val cy = (h * scale * EMU_PER_PIXEL).toLong().coerceAtLeast(100_000L)
            val id = a.imageNumberOneBased + 1
            append(
                """<xdr:oneCellAnchor>
  <xdr:from><xdr:col>${a.colZeroBased}</xdr:col><xdr:colOff>57150</xdr:colOff><xdr:row>${a.rowZeroBased}</xdr:row><xdr:rowOff>38100</xdr:rowOff></xdr:from>
  <xdr:ext cx="$cx" cy="$cy"/>
  <xdr:pic>
    <xdr:nvPicPr><xdr:cNvPr id="$id" name="ProductImage$id"/><xdr:cNvPicPr><a:picLocks noChangeAspect="1"/></xdr:cNvPicPr></xdr:nvPicPr>
    <xdr:blipFill><a:blip r:embed="rId${a.imageNumberOneBased}"/><a:stretch><a:fillRect/></a:stretch></xdr:blipFill>
    <xdr:spPr>
      <a:xfrm><a:off x="0" y="0"/><a:ext cx="$cx" cy="$cy"/></a:xfrm>
      <a:prstGeom prst="roundRect"><a:avLst><a:gd name="adj" fmla="val 6000"/></a:avLst></a:prstGeom>
      <a:ln w="6350"><a:solidFill><a:srgbClr val="CFDAD6"/></a:solidFill></a:ln>
    </xdr:spPr>
  </xdr:pic>
  <xdr:clientData/>
</xdr:oneCellAnchor>"""
            )
        }
        append("""</xdr:wsDr>""")
    }

    private fun colName(zeroBased: Int): String = ('A' + zeroBased).toString()

    private fun countLines(text: String, approxCharsPerLine: Int): Int {
        if (text.isEmpty()) return 1
        return text.split('\n').sumOf { line ->
            ((line.length + approxCharsPerLine - 1) / approxCharsPerLine).coerceAtLeast(1)
        }
    }

    private fun sanitizeFormulaInjection(text: String): String {
        return if (text.isNotEmpty() && text[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
            "'$text"
        } else {
            text
        }
    }

    private fun xmlEscape(raw: String): String = buildString(raw.length + 16) {
        for (ch in raw) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                '\n', '\r', '\t' -> append(ch)
                else -> if (ch.code >= 0x20) append(ch)
            }
        }
    }

    private fun sanitizeFileName(raw: String): String {
        return raw.replace(Regex("[^a-zA-Z0-9\u0600-\u06FF_-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .take(28)
            .ifBlank { "list" }
    }
}
