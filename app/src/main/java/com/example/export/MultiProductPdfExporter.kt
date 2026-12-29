package com.example.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.local.AlertLevel
import com.example.data.local.ExpiryAlertSettingsEntity
import com.example.data.local.ExpiryEvaluator
import com.example.data.local.ProductListItem
import com.example.media.MediaStorageManager
import com.example.util.DateUtils
import com.example.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Generates a commercial-grade, multi-page A4 Arabic RTL PDF report honoring every option in
 * [ShareExportConfig]: custom title, general notes, compact/detailed layout, dynamic column
 * visibility, grouped-by-supplier vs flat sorted view, and currency/supplier totals breakdown.
 */
object MultiProductPdfExporter {

    private const val PAGE_WIDTH = 595 // A4 pt
    private const val PAGE_HEIGHT = 842 // A4 pt
    private const val MARGIN = 28f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN * 2f)
    private const val FOOTER_RESERVED = 42f
    private const val MAX_Y = PAGE_HEIGHT - FOOTER_RESERVED

    private val COLOR_PRIMARY = Color.parseColor("#006B5E")
    private val COLOR_PRIMARY_DARK = Color.parseColor("#004D43")
    private val COLOR_PRIMARY_LIGHT = Color.parseColor("#E3F5EE")
    private val COLOR_SLATE = Color.parseColor("#2B5B6C")
    private val COLOR_BG_ALT = Color.parseColor("#F4F7F6")
    private val COLOR_BORDER = Color.parseColor("#CFDAD6")
    private val COLOR_TEXT_MAIN = Color.parseColor("#141D1B")
    private val COLOR_TEXT_MUTED = Color.parseColor("#4D5E59")
    private val COLOR_WHITE = Color.WHITE

    private data class ColumnDef(
        val id: String,
        val header: String,
        val weight: Float,
        val align: Layout.Alignment = Layout.Alignment.ALIGN_CENTER
    )

    suspend fun exportBundlePdf(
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
        val outFile = File(mediaStorage.exportsDir, "nahbal_${sanitizeFileName(titleBase)}_${stamp}.pdf")

        val titleTypeface = try {
            ResourcesCompat.getFont(context, R.font.cairo) ?: Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        } catch (_: Exception) {
            Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyTypeface = try {
            ResourcesCompat.getFont(context, R.font.ibm_plex_sans_arabic) ?: Typeface.DEFAULT
        } catch (_: Exception) {
            Typeface.DEFAULT
        }

        val imageBitmaps = mutableMapOf<Long, Bitmap>()
        if (cfg.showImages) {
            bundle.allItems.forEach { item ->
                val imgFile = MultiProductShareHelper.resolveProductImageFile(item) ?: return@forEach
                val bmp = mediaStorage.decodeImageForExport(imgFile.absolutePath, maxDim = 260)
                if (bmp != null) {
                    imageBitmaps[item.product.id] = bmp
                }
            }
        }
        val showImageColumn = cfg.showImages && imageBitmaps.isNotEmpty()

        val effectiveGroup = cfg.includeSupplierInfo && cfg.groupBySupplier
        val showSupplierColumn = cfg.includeSupplierInfo && !cfg.groupBySupplier
        val columns = buildColumns(cfg, showSupplierColumn, showImageColumn)
        val totalWeight = columns.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(1f)
        val colWidths = columns.map { (it.weight / totalWeight) * CONTENT_WIDTH }

        val generatedAt = DateUtils.formatDateTime(System.currentTimeMillis())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val document = PdfDocument()

        var pageNumber = 1
        var currentPage = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
        var canvas = currentPage.canvas
        var y = 0f

        val reportHeadline = cfg.reportTitle.trim().ifBlank {
            if (bundle.isSingleSupplier && effectiveGroup) {
                "تقرير الأصناف الدوائية — ${bundle.groups.first().supplierName}"
            } else {
                "تقرير الأصناف المحددة للمشاركة"
            }
        }

        fun drawFooter() {
            val footerY = PAGE_HEIGHT - 30f
            paint.color = COLOR_BORDER
            paint.strokeWidth = 0.8f
            canvas.drawLine(MARGIN, footerY, PAGE_WIDTH - MARGIN, footerY, paint)
            drawRtlParagraph(
                canvas = canvas,
                text = "صفحة $pageNumber",
                x = MARGIN,
                y = footerY + 7f,
                width = CONTENT_WIDTH,
                typeface = bodyTypeface,
                sizeSp = 8.2f,
                color = COLOR_TEXT_MUTED,
                align = Layout.Alignment.ALIGN_CENTER
            )
        }

        fun drawContinuationHeader(): Float {
            canvas.drawColor(COLOR_WHITE)
            paint.color = COLOR_PRIMARY
            canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 44f, paint)
            drawRtlParagraph(
                canvas = canvas,
                text = "نهبل فارما — $reportHeadline",
                x = MARGIN + 120f,
                y = 13f,
                width = CONTENT_WIDTH - 120f,
                typeface = titleTypeface,
                sizeSp = 10.5f,
                color = COLOR_WHITE,
                isBold = true,
                maxLines = 1
            )
            drawRtlParagraph(
                canvas = canvas,
                text = FormatUtils.ltr(generatedAt),
                x = MARGIN,
                y = 15f,
                width = 115f,
                typeface = bodyTypeface,
                sizeSp = 8f,
                color = COLOR_PRIMARY_LIGHT,
                align = Layout.Alignment.ALIGN_NORMAL
            )
            return 58f
        }

        fun ensureSpace(neededHeight: Float, repeatSupplierBanner: SupplierProductGroup? = null, repeatTableHeader: Boolean = true) {
            if (y + neededHeight > MAX_Y) {
                drawFooter()
                document.finishPage(currentPage)
                pageNumber++
                currentPage = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                canvas = currentPage.canvas
                y = drawContinuationHeader()
                if (repeatSupplierBanner != null && effectiveGroup && !bundle.isSingleSupplier) {
                    y = drawSupplierBanner(canvas, paint, repeatSupplierBanner, "تابع مورد: ", y, titleTypeface)
                }
                if (repeatTableHeader) {
                    y = drawTableHeader(canvas, paint, columns, colWidths, y, titleTypeface)
                }
            }
        }

        try {
            // === Page 1 Header Banner ===
            canvas.drawColor(COLOR_WHITE)
            paint.color = COLOR_PRIMARY
            canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 84f, paint)
            paint.color = COLOR_PRIMARY_DARK
            canvas.drawRect(0f, 78f, PAGE_WIDTH.toFloat(), 84f, paint)

            val badgeRect = RectF(MARGIN, 20f, MARGIN + 148f, 62f)
            paint.color = Color.argb(46, 255, 255, 255)
            canvas.drawRoundRect(badgeRect, 10f, 10f, paint)
            drawTextInRect(
                canvas, "NAHBAL PHARMA",
                RectF(badgeRect.left + 8f, badgeRect.top + 8f, badgeRect.right - 8f, badgeRect.top + 24f),
                titleTypeface, 10f, COLOR_WHITE, true, Layout.Alignment.ALIGN_CENTER, false
            )
            drawTextInRect(
                canvas, generatedAt,
                RectF(badgeRect.left + 8f, badgeRect.top + 23f, badgeRect.right - 8f, badgeRect.bottom - 4f),
                bodyTypeface, 8f, Color.parseColor("#D9F2EC"), false, Layout.Alignment.ALIGN_CENTER, false
            )

            drawRtlParagraph(canvas, "نهبل فارما", MARGIN + 156f, 17f, CONTENT_WIDTH - 156f, titleTypeface, 17f, COLOR_WHITE, true)
            drawRtlParagraph(canvas, reportHeadline, MARGIN + 156f, 45f, CONTENT_WIDTH - 156f, bodyTypeface, 10.5f, COLOR_PRIMARY_LIGHT, maxLines = 1)

            y = 95f

            // === Summary Strip ===
            val summaryRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 34f)
            paint.color = COLOR_PRIMARY_LIGHT
            canvas.drawRoundRect(summaryRect, 9f, 9f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 0.8f
            paint.color = COLOR_BORDER
            canvas.drawRoundRect(summaryRect, 9f, 9f, paint)
            paint.style = Paint.Style.FILL

            val summaryText = if (effectiveGroup && bundle.isSingleSupplier) {
                val g = bundle.groups.first()
                buildString {
                    append("عدد الأصناف: ${bundle.totalProducts}")
                    append("   •   المورد: ${g.supplierName}")
                    val phones = listOfNotNull(
                        g.supplierPhone.takeIf { it.isNotBlank() },
                        g.supplierManagerPhone.takeIf { it.isNotBlank() }?.let { "مدير: $it" },
                        g.supplierSalesPhone.takeIf { it.isNotBlank() }?.let { "مبيعات: $it" }
                    )
                    if (phones.isNotEmpty()) append("   •   ${FormatUtils.ltr(phones.joinToString(" | "))}")
                    append("   •   العرض: ${cfg.layoutMode.labelAr}")
                }
            } else if (cfg.includeSupplierInfo) {
                "إجمالي الأصناف: ${bundle.totalProducts} صنف   •   الموردون: ${bundle.totalSuppliers} مورد   •   العرض: ${cfg.layoutMode.labelAr}"
            } else {
                "إجمالي الأصناف: ${bundle.totalProducts} صنف   •   العرض: ${cfg.layoutMode.labelAr}"
            }
            drawRtlParagraph(canvas, summaryText, summaryRect.left + 12f, summaryRect.top + 10f, summaryRect.width() - 24f, titleTypeface, 9f, COLOR_PRIMARY_DARK, true, maxLines = 1)
            y += 42f

            // Optional General Notes Box
            if (cfg.generalNotes.isNotBlank()) {
                val notesLayout = buildLayout(
                    text = "ملاحظات عامة: ${cfg.generalNotes.trim()}",
                    width = (CONTENT_WIDTH - 20f).toInt().coerceAtLeast(100),
                    typeface = bodyTypeface,
                    sizeSp = 8.8f,
                    color = COLOR_TEXT_MAIN,
                    rtl = true
                )
                val boxH = notesLayout.height + 14f
                val notesRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + boxH)
                paint.color = Color.parseColor("#FFF8EB")
                canvas.drawRoundRect(notesRect, 8f, 8f, paint)
                paint.style = Paint.Style.STROKE
                paint.color = Color.parseColor("#E6C98E")
                paint.strokeWidth = 0.8f
                canvas.drawRoundRect(notesRect, 8f, 8f, paint)
                paint.style = Paint.Style.FILL
                canvas.save()
                canvas.translate(notesRect.left + 10f, notesRect.top + 7f)
                notesLayout.draw(canvas)
                canvas.restore()
                y += boxH + 10f
            }

            // === Data Rows (Grouped by Supplier OR Flat Sorted) ===
            val isCompact = cfg.layoutMode == ShareLayoutMode.COMPACT
            if (effectiveGroup) {
                bundle.groups.forEachIndexed { gIdx, group ->
                    if (!bundle.isSingleSupplier) {
                        if (gIdx > 0) y += 10f
                        ensureSpace(neededHeight = 96f, repeatTableHeader = false)
                        y = drawSupplierBanner(canvas, paint, group, "المورد ${gIdx + 1}: ", y, titleTypeface)
                    }
                    y = drawTableHeader(canvas, paint, columns, colWidths, y, titleTypeface)
                    group.items.forEachIndexed { rowIdx, item ->
                        val values = buildCellValues(rowIdx + 1, item, settings, cfg, isCompact)
                        val rowH = measureRowHeight(values, colWidths, isCompact, showImageColumn, bodyTypeface)
                        ensureSpace(neededHeight = rowH, repeatSupplierBanner = group, repeatTableHeader = true)
                        y = drawProductRow(canvas, paint, columns, colWidths, values, item, imageBitmaps[item.product.id], settings, y, rowH, rowIdx % 2 == 1, isCompact, titleTypeface, bodyTypeface)
                    }
                    if (cfg.showTotals && group.totalsByCurrency.isNotEmpty()) {
                        ensureSpace(neededHeight = 26f, repeatTableHeader = false)
                        val supTotStr = group.totalsByCurrency.joinToString("   |   ") {
                            "${FormatUtils.formatGrouped(it.totalValue)} ${it.currencyCode}"
                        }
                        val totRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 22f)
                        paint.color = COLOR_PRIMARY_LIGHT
                        canvas.drawRect(totRect, paint)
                        paint.style = Paint.Style.STROKE
                        paint.strokeWidth = 0.7f
                        paint.color = COLOR_BORDER
                        canvas.drawRect(totRect, paint)
                        paint.style = Paint.Style.FILL
                        drawRtlParagraph(
                            canvas,
                            "إجمالي ${group.supplierName}:  $supTotStr",
                            MARGIN + 8f, y + 5f, CONTENT_WIDTH - 16f,
                            titleTypeface, 8.5f, COLOR_PRIMARY_DARK, true, maxLines = 1
                        )
                        y += 26f
                    }
                }
            } else {
                y = drawTableHeader(canvas, paint, columns, colWidths, y, titleTypeface)
                bundle.allItems.forEachIndexed { rowIdx, item ->
                    val values = buildCellValues(rowIdx + 1, item, settings, cfg, isCompact)
                    val rowH = measureRowHeight(values, colWidths, isCompact, showImageColumn, bodyTypeface)
                    ensureSpace(neededHeight = rowH, repeatTableHeader = true)
                    y = drawProductRow(canvas, paint, columns, colWidths, values, item, imageBitmaps[item.product.id], settings, y, rowH, rowIdx % 2 == 1, isCompact, titleTypeface, bodyTypeface)
                }
            }

            // === Grand Totals Section (strictly separated by currency) ===
            if (cfg.showTotals && bundle.totalsByCurrency.isNotEmpty()) {
                y += 12f
                val totBoxH = 28f + bundle.totalsByCurrency.size * 18f
                ensureSpace(neededHeight = totBoxH + 8f, repeatTableHeader = false)
                val boxRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + totBoxH)
                paint.color = COLOR_BG_ALT
                canvas.drawRoundRect(boxRect, 8f, 8f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 0.9f
                paint.color = COLOR_PRIMARY
                canvas.drawRoundRect(boxRect, 8f, 8f, paint)
                paint.style = Paint.Style.FILL
                drawRtlParagraph(
                    canvas,
                    "ملخص الإجماليات الكلية حسب العملة (${bundle.totalProducts} صنف)",
                    boxRect.left + 12f, boxRect.top + 8f, boxRect.width() - 24f,
                    titleTypeface, 9.5f, COLOR_PRIMARY_DARK, true, maxLines = 1
                )
                var ty = boxRect.top + 26f
                bundle.totalsByCurrency.forEach { t ->
                    drawRtlParagraph(
                        canvas,
                        "• ${FormatUtils.formatGrouped(t.totalValue)} ${t.currencyCode}   (${t.itemCount} صنف • إجمالي الكمية: ${FormatUtils.formatQuantity(t.totalQuantity)})",
                        boxRect.left + 14f, ty, boxRect.width() - 28f,
                        bodyTypeface, 8.8f, COLOR_TEXT_MAIN, true, maxLines = 1
                    )
                    ty += 17f
                }
            }

            drawFooter()
            document.finishPage(currentPage)
            FileOutputStream(outFile).use { fos -> document.writeTo(fos) }
            outFile
        } finally {
            document.close()
            imageBitmaps.values.forEach { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
    }

    private fun buildColumns(cfg: ShareExportConfig, showSupplier: Boolean, showImage: Boolean): List<ColumnDef> = buildList {
        add(ColumnDef("idx", "#", 0.45f, Layout.Alignment.ALIGN_CENTER))
        if (showImage) add(ColumnDef("image", "الصورة", 1.35f, Layout.Alignment.ALIGN_CENTER))
        if (showSupplier) add(ColumnDef("supplier", "المورد", 1.65f, Layout.Alignment.ALIGN_NORMAL))
        add(ColumnDef("name", if (cfg.showIngredient) "الصنف / المادة" else "الصنف", if (cfg.showIngredient) 2.8f else 2.2f, Layout.Alignment.ALIGN_NORMAL))
        if (cfg.showStrength) add(ColumnDef("strength", "التركيز", 0.95f, Layout.Alignment.ALIGN_CENTER))
        if (cfg.showDosageForm || cfg.showOrigin) {
            val h = when {
                cfg.showDosageForm && cfg.showOrigin -> "الشكل والمنشأ"
                cfg.showDosageForm -> "الشكل العلاجي"
                else -> "بلد المنشأ"
            }
            add(ColumnDef("form_origin", h, 1.4f, Layout.Alignment.ALIGN_CENTER))
        }
        if (cfg.showQuantity) add(ColumnDef("qty", "الكمية", 0.9f, Layout.Alignment.ALIGN_CENTER))
        if (cfg.showPrice) add(ColumnDef("price", "السعر", 1.4f, Layout.Alignment.ALIGN_CENTER))
        if (cfg.showExpiry) add(ColumnDef("expiry", "الصلاحية", 1.7f, Layout.Alignment.ALIGN_CENTER))
    }

    private fun buildCellValues(
        index: Int,
        item: ProductListItem,
        settings: ExpiryAlertSettingsEntity,
        cfg: ShareExportConfig,
        isCompact: Boolean
    ): Map<String, String> {
        val p = item.product
        val eval = ExpiryEvaluator.evaluate(p.expiryDateEpochDay, settings)
        val map = mutableMapOf<String, String>()
        map["idx"] = "$index"
        map["supplier"] = item.supplierName
        map["name"] = buildString {
            append(p.nameAr.ifBlank { FormatUtils.ltr(p.nameEn) })
            if (!isCompact && p.nameAr.isNotBlank() && p.nameEn.isNotBlank()) {
                append("\n").append(FormatUtils.ltr(p.nameEn))
            }
            if (cfg.showIngredient) {
                val ing = buildString {
                    if (p.ingredientAr.isNotBlank()) append(p.ingredientAr)
                    if (p.ingredientAr.isNotBlank() && p.ingredientEn.isNotBlank()) append(" / ")
                    if (p.ingredientEn.isNotBlank()) append(FormatUtils.ltr(p.ingredientEn))
                }
                if (ing.isNotBlank()) append("\n").append(ing)
            }
            if (!isCompact && cfg.showNotes && p.notes.isNotBlank()) {
                append("\nملاحظة: ").append(p.notes.take(70))
            }
        }
        map["strength"] = FormatUtils.formatStrength(p.strengthValue, p.strengthUnit).ifBlank { "—" }
        map["form_origin"] = buildString {
            if (cfg.showDosageForm) append(p.dosageFormAr.ifBlank { "—" })
            if (cfg.showDosageForm && cfg.showOrigin && p.countryOfOrigin.isNotBlank()) append("\n")
            if (cfg.showOrigin && p.countryOfOrigin.isNotBlank()) append(p.countryOfOrigin)
            if (isEmpty()) append("—")
        }
        map["qty"] = FormatUtils.formatQuantity(p.quantity)
        map["price"] = FormatUtils.formatPrice(p.price, p.currencyCode)
        map["expiry"] = p.expiryDateEpochDay?.let {
            val d = FormatUtils.ltr(DateUtils.formatFullDate(it))
            if (isCompact) d else "$d\n${eval.level.labelAr}"
        } ?: "غير محدد"
        return map
    }

    private fun drawSupplierBanner(
        canvas: Canvas,
        paint: Paint,
        group: SupplierProductGroup,
        prefix: String,
        startY: Float,
        titleTypeface: Typeface
    ): Float {
        val h = 28f
        val rect = RectF(MARGIN, startY, PAGE_WIDTH - MARGIN, startY + h)
        paint.color = COLOR_SLATE
        canvas.drawRoundRect(rect, 6f, 6f, paint)
        paint.color = COLOR_PRIMARY
        canvas.drawRoundRect(RectF(rect.right - 7f, rect.top, rect.right, rect.bottom), 3f, 3f, paint)
        val phones = listOfNotNull(
            group.supplierPhone.takeIf { it.isNotBlank() },
            group.supplierManagerPhone.takeIf { it.isNotBlank() }?.let { "مدير: $it" },
            group.supplierSalesPhone.takeIf { it.isNotBlank() }?.let { "مبيعات: $it" }
        )
        val phonePart = if (phones.isNotEmpty()) "  •  ${FormatUtils.ltr(phones.joinToString(" | "))}" else ""
        drawRtlParagraph(
            canvas, "$prefix${group.supplierName}  (${group.items.size} صنف)$phonePart",
            rect.left + 12f, rect.top + 6f, rect.width() - 28f,
            titleTypeface, 9.2f, COLOR_WHITE, true, maxLines = 1
        )
        return startY + h + 3f
    }

    private fun drawTableHeader(
        canvas: Canvas,
        paint: Paint,
        columns: List<ColumnDef>,
        colWidths: List<Float>,
        startY: Float,
        titleTypeface: Typeface
    ): Float {
        val h = 23f
        val rect = RectF(MARGIN, startY, PAGE_WIDTH - MARGIN, startY + h)
        paint.color = Color.parseColor("#DAEBE4")
        canvas.drawRect(rect, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 0.8f
        paint.color = COLOR_BORDER
        canvas.drawRect(rect, paint)
        paint.style = Paint.Style.FILL

        var right = PAGE_WIDTH - MARGIN
        columns.forEachIndexed { idx, col ->
            val w = colWidths[idx]
            val left = right - w
            drawRtlParagraph(
                canvas, col.header, left + 3f, startY + 5f, (w - 6f).coerceAtLeast(10f),
                titleTypeface, 7.6f, COLOR_PRIMARY_DARK, true, col.align, 1
            )
            if (idx > 0) {
                paint.color = COLOR_BORDER
                paint.strokeWidth = 0.6f
                canvas.drawLine(right, startY, right, startY + h, paint)
            }
            right = left
        }
        return startY + h
    }

    private fun measureRowHeight(
        values: Map<String, String>,
        colWidths: List<Float>,
        isCompact: Boolean,
        showImageColumn: Boolean,
        bodyTypeface: Typeface
    ): Float {
        var maxH = when {
            showImageColumn && isCompact -> 36
            showImageColumn -> 46
            isCompact -> 18
            else -> 26
        }
        // Primary measure on name column or any multi-line column
        val nameText = values["name"].orEmpty()
        if (nameText.isNotEmpty()) {
            val l = buildLayout(nameText, 120, bodyTypeface, if (isCompact) 7.4f else 7.8f, COLOR_TEXT_MAIN, rtl = true)
            if (l.height > maxH) maxH = l.height
        }
        val fo = values["form_origin"].orEmpty()
        if (fo.contains('\n')) {
            val l = buildLayout(fo, 65, bodyTypeface, 7.3f, COLOR_TEXT_MAIN, rtl = true)
            if (l.height > maxH) maxH = l.height
        }
        return maxH + if (isCompact) 8f else 11f
    }

    private fun drawProductRow(
        canvas: Canvas,
        paint: Paint,
        columns: List<ColumnDef>,
        colWidths: List<Float>,
        values: Map<String, String>,
        item: ProductListItem,
        bitmap: Bitmap?,
        settings: ExpiryAlertSettingsEntity,
        startY: Float,
        rowHeight: Float,
        isAlt: Boolean,
        isCompact: Boolean,
        titleTypeface: Typeface,
        bodyTypeface: Typeface
    ): Float {
        val eval = ExpiryEvaluator.evaluate(item.product.expiryDateEpochDay, settings)
        paint.color = if (isAlt) COLOR_BG_ALT else COLOR_WHITE
        canvas.drawRect(MARGIN, startY, PAGE_WIDTH - MARGIN, startY + rowHeight, paint)

        paint.color = COLOR_BORDER
        paint.strokeWidth = 0.6f
        canvas.drawLine(MARGIN, startY + rowHeight, PAGE_WIDTH - MARGIN, startY + rowHeight, paint)
        canvas.drawLine(MARGIN, startY, MARGIN, startY + rowHeight, paint)
        canvas.drawLine(PAGE_WIDTH - MARGIN, startY, PAGE_WIDTH - MARGIN, startY + rowHeight, paint)

        val fontSize = if (isCompact) 7.2f else 7.6f
        var right = PAGE_WIDTH - MARGIN
        columns.forEachIndexed { idx, col ->
            val w = colWidths[idx]
            val left = right - w

            if (col.id == "image") {
                val pad = 4f
                val availW = (w - pad * 2f).coerceAtLeast(16f)
                val availH = (rowHeight - pad * 2f).coerceAtLeast(16f)
                val frameSide = minOf(availW, availH)
                val frameLeft = left + (w - frameSide) / 2f
                val frameTop = startY + (rowHeight - frameSide) / 2f
                val frameRect = RectF(frameLeft, frameTop, frameLeft + frameSide, frameTop + frameSide)

                if (bitmap != null && !bitmap.isRecycled) {
                    val clipPath = Path().apply {
                        addRoundRect(frameRect, 4f, 4f, Path.Direction.CW)
                    }
                    paint.color = COLOR_WHITE
                    canvas.drawRoundRect(frameRect, 4f, 4f, paint)
                    canvas.save()
                    canvas.clipPath(clipPath)
                    val bw = bitmap.width.toFloat().coerceAtLeast(1f)
                    val bh = bitmap.height.toFloat().coerceAtLeast(1f)
                    val scale = minOf(frameRect.width() / bw, frameRect.height() / bh)
                    val dw = bw * scale
                    val dh = bh * scale
                    val dst = RectF(
                        frameRect.centerX() - dw / 2f,
                        frameRect.centerY() - dh / 2f,
                        frameRect.centerX() + dw / 2f,
                        frameRect.centerY() + dh / 2f
                    )
                    val src = Rect(0, 0, bitmap.width, bitmap.height)
                    paint.isFilterBitmap = true
                    canvas.drawBitmap(bitmap, src, dst, paint)
                    canvas.restore()

                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 0.6f
                    paint.color = COLOR_BORDER
                    canvas.drawRoundRect(frameRect, 4f, 4f, paint)
                    paint.style = Paint.Style.FILL
                } else {
                    paint.color = Color.parseColor("#EEF3F1")
                    canvas.drawRoundRect(frameRect, 4f, 4f, paint)
                    drawRtlParagraph(
                        canvas, "—", frameRect.left, frameRect.centerY() - 5f,
                        frameRect.width(), bodyTypeface, 8f, COLOR_TEXT_MUTED,
                        false, Layout.Alignment.ALIGN_CENTER, 1
                    )
                }
            } else {
                val cellText = values[col.id].orEmpty()
                val textColor = when (col.id) {
                    "idx" -> COLOR_TEXT_MUTED
                    "price" -> COLOR_PRIMARY
                    "expiry" -> if (item.product.expiryDateEpochDay != null) statusColors(eval.level).first else COLOR_TEXT_MUTED
                    else -> COLOR_TEXT_MAIN
                }
                val tf = if (col.id == "idx" || col.id == "price" || col.id == "qty") titleTypeface else bodyTypeface
                val isBold = col.id == "idx" || col.id == "price" || col.id == "qty" || col.id == "expiry"

                val layout = buildLayout(
                    text = cellText,
                    width = (w - 6f).toInt().coerceAtLeast(12),
                    typeface = tf,
                    sizeSp = fontSize,
                    color = textColor,
                    isBold = isBold,
                    align = col.align,
                    rtl = true
                )
                if (col.id == "expiry" && item.product.expiryDateEpochDay != null) {
                    val bg = statusColors(eval.level).second
                    paint.color = bg
                    canvas.drawRoundRect(
                        RectF(left + 3f, startY + 3f, right - 3f, startY + rowHeight - 3f),
                        4f, 4f, paint
                    )
                }
                canvas.save()
                val topPad = ((rowHeight - layout.height) / 2f).coerceAtLeast(3f)
                canvas.translate(left + 3f, startY + topPad)
                layout.draw(canvas)
                canvas.restore()
            }

            if (idx > 0) {
                paint.color = COLOR_BORDER
                paint.strokeWidth = 0.6f
                canvas.drawLine(right, startY, right, startY + rowHeight, paint)
            }
            right = left
        }
        return startY + rowHeight
    }

    private fun drawRtlParagraph(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        width: Float,
        typeface: Typeface,
        sizeSp: Float,
        color: Int,
        isBold: Boolean = false,
        align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
        maxLines: Int = Int.MAX_VALUE
    ): Float {
        val layout = buildLayout(text, width.toInt().coerceAtLeast(16), typeface, sizeSp, color, isBold, align, true, maxLines)
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
        return layout.height.toFloat()
    }

    private fun drawTextInRect(
        canvas: Canvas,
        text: String,
        rect: RectF,
        typeface: Typeface,
        sizeSp: Float,
        color: Int,
        isBold: Boolean,
        align: Layout.Alignment,
        rtl: Boolean
    ) {
        val layout = buildLayout(text, rect.width().toInt().coerceAtLeast(16), typeface, sizeSp, color, isBold, align, rtl)
        canvas.save()
        canvas.translate(rect.left, rect.top)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun buildLayout(
        text: String,
        width: Int,
        typeface: Typeface,
        sizeSp: Float,
        color: Int,
        isBold: Boolean = false,
        align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
        rtl: Boolean = true,
        maxLines: Int = Int.MAX_VALUE
    ): StaticLayout {
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.textSize = sizeSp
            this.typeface = if (isBold) Typeface.create(typeface, Typeface.BOLD) else typeface
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, tp, width)
            .setAlignment(align)
            .setTextDirection(if (rtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR)
            .setIncludePad(false)
            .setLineSpacing(1.15f, 1.04f)
            .setMaxLines(maxLines)
            .build()
    }

    private fun statusColors(level: AlertLevel): Pair<Int, Int> = when (level) {
        AlertLevel.VALID -> Color.parseColor("#0E7A56") to Color.parseColor("#E3F5EE")
        AlertLevel.EARLY -> Color.parseColor("#9A5B00") to Color.parseColor("#FFF3DC")
        AlertLevel.IMPORTANT -> Color.parseColor("#C24E08") to Color.parseColor("#FFEAE0")
        AlertLevel.URGENT, AlertLevel.CRITICAL -> Color.parseColor("#B3261E") to Color.parseColor("#FDECEB")
        AlertLevel.EXPIRED -> Color.parseColor("#7D1119") to Color.parseColor("#F8DCE0")
    }

    private fun sanitizeFileName(raw: String): String {
        return raw.replace(Regex("[^a-zA-Z0-9\u0600-\u06FF_-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .take(28)
            .ifBlank { "list" }
    }
}
