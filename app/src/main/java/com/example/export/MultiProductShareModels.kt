package com.example.export

import android.content.ClipData
import android.content.Context
import android.content.Intent
import com.example.data.local.ExpiryAlertSettingsEntity
import com.example.data.local.ExpiryEvaluator
import com.example.data.local.ProductListItem
import com.example.data.local.ShareListEntity
import com.example.data.local.ShareTemplateEntity
import com.example.media.MediaStorageManager
import com.example.util.DateUtils
import com.example.util.FormatUtils
import com.example.util.TextNormalizer
import java.io.File

enum class ShareLayoutMode(val labelAr: String) {
    COMPACT("جدول مختصر"),
    DETAILED("جدول تفصيلي");

    companion object {
        fun fromName(name: String): ShareLayoutMode = entries.firstOrNull { it.name == name } ?: DETAILED
    }
}

enum class ShareSortOption(val labelAr: String) {
    SUPPLIER("المورد"),
    NAME("الاسم"),
    PRICE_ASC("الأقل سعرًا"),
    PRICE_DESC("الأعلى سعرًا"),
    EXPIRY_ASC("الأقرب انتهاءً"),
    CUSTOM("ترتيب مخصص");

    companion object {
        fun fromName(name: String): ShareSortOption = entries.firstOrNull { it.name == name } ?: SUPPLIER
    }
}

data class ShareExportConfig(
    val reportTitle: String = "",
    val generalNotes: String = "",
    val layoutMode: ShareLayoutMode = ShareLayoutMode.DETAILED,
    val sortOption: ShareSortOption = ShareSortOption.SUPPLIER,
    val groupBySupplier: Boolean = true,
    val showStrength: Boolean = true,
    val showIngredient: Boolean = true,
    val showDosageForm: Boolean = true,
    val showQuantity: Boolean = true,
    val showPrice: Boolean = true,
    val showExpiry: Boolean = true,
    val showOrigin: Boolean = true,
    val showNotes: Boolean = true,
    val showTotals: Boolean = true,
    val includeSupplierInfo: Boolean = true,
    val showImages: Boolean = true,
    val customSupplierOrder: List<Long> = emptyList(),
    val customItemOrder: List<Long> = emptyList()
) {
    fun toTemplateEntity(name: String, isBuiltIn: Boolean = false): ShareTemplateEntity =
        ShareTemplateEntity(
            name = name.trim(),
            defaultTitle = reportTitle.trim(),
            defaultNotes = generalNotes.trim(),
            layoutMode = layoutMode.name,
            sortOrder = sortOption.name,
            groupBySupplier = groupBySupplier,
            showStrength = showStrength,
            showIngredient = showIngredient,
            showDosageForm = showDosageForm,
            showQuantity = showQuantity,
            showPrice = showPrice,
            showExpiry = showExpiry,
            showOrigin = showOrigin,
            showNotes = showNotes,
            showTotals = showTotals,
            includeSupplierInfo = includeSupplierInfo,
            isBuiltIn = isBuiltIn
        )

    fun toShareListEntity(id: Long, name: String, createdAt: Long = System.currentTimeMillis()): ShareListEntity =
        ShareListEntity(
            id = id,
            name = name.trim(),
            reportTitle = reportTitle.trim(),
            generalNotes = generalNotes.trim(),
            layoutMode = layoutMode.name,
            sortOrder = sortOption.name,
            groupBySupplier = groupBySupplier,
            showStrength = showStrength,
            showIngredient = showIngredient,
            showDosageForm = showDosageForm,
            showQuantity = showQuantity,
            showPrice = showPrice,
            showExpiry = showExpiry,
            showOrigin = showOrigin,
            showNotes = showNotes,
            showTotals = showTotals,
            includeSupplierInfo = includeSupplierInfo,
            supplierOrderCsv = customSupplierOrder.joinToString(","),
            createdAt = createdAt,
            updatedAt = System.currentTimeMillis()
        )

    companion object {
        fun fromTemplate(t: ShareTemplateEntity): ShareExportConfig = ShareExportConfig(
            reportTitle = t.defaultTitle,
            generalNotes = t.defaultNotes,
            layoutMode = ShareLayoutMode.fromName(t.layoutMode),
            sortOption = ShareSortOption.fromName(t.sortOrder),
            groupBySupplier = t.groupBySupplier,
            showStrength = t.showStrength,
            showIngredient = t.showIngredient,
            showDosageForm = t.showDosageForm,
            showQuantity = t.showQuantity,
            showPrice = t.showPrice,
            showExpiry = t.showExpiry,
            showOrigin = t.showOrigin,
            showNotes = t.showNotes,
            showTotals = t.showTotals,
            includeSupplierInfo = t.includeSupplierInfo
        )

        fun fromShareList(l: ShareListEntity, orderedItemIds: List<Long>): ShareExportConfig = ShareExportConfig(
            reportTitle = l.reportTitle,
            generalNotes = l.generalNotes,
            layoutMode = ShareLayoutMode.fromName(l.layoutMode),
            sortOption = ShareSortOption.fromName(l.sortOrder),
            groupBySupplier = l.groupBySupplier,
            showStrength = l.showStrength,
            showIngredient = l.showIngredient,
            showDosageForm = l.showDosageForm,
            showQuantity = l.showQuantity,
            showPrice = l.showPrice,
            showExpiry = l.showExpiry,
            showOrigin = l.showOrigin,
            showNotes = l.showNotes,
            showTotals = l.showTotals,
            includeSupplierInfo = l.includeSupplierInfo,
            customSupplierOrder = l.supplierOrderCsv.split(',').mapNotNull { it.trim().toLongOrNull() },
            customItemOrder = orderedItemIds
        )
    }
}

data class CurrencyTotal(
    val currencyCode: String,
    val totalValue: Double,
    val totalQuantity: Double,
    val itemCount: Int
)

data class SupplierTotals(
    val supplierId: Long,
    val supplierName: String,
    val itemCount: Int,
    val totalsByCurrency: List<CurrencyTotal>
)

data class DuplicateWarningGroup(
    val matchKey: String,
    val reasonAr: String,
    val items: List<ProductListItem>
)

data class PriceComparisonEntry(
    val matchKey: String,
    val displayName: String,
    val strengthLabel: String,
    val items: List<ProductListItem>,
    val currencyRanges: List<CurrencyPriceRange>
)

data class CurrencyPriceRange(
    val currencyCode: String,
    val minPrice: Double,
    val maxPrice: Double,
    val cheapestSupplierName: String,
    val highestSupplierName: String
) {
    val difference: Double get() = (maxPrice - minPrice).coerceAtLeast(0.0)
}

/**
 * A distinct supplier group containing only products whose real DB `supplierId`
 * matches this group's `supplierId`.
 */
data class SupplierProductGroup(
    val supplierId: Long,
    val supplierName: String,
    val supplierPhone: String,
    val supplierManagerPhone: String = "",
    val supplierSalesPhone: String = "",
    val supplierEmail: String,
    val supplierAddress: String,
    val items: List<ProductListItem>,
    val totalsByCurrency: List<CurrencyTotal> = emptyList()
)

/**
 * Immutable snapshot ready for Review Screen, PDF Preview, Text, PDF, and Excel export.
 */
data class MultiProductShareBundle(
    val groups: List<SupplierProductGroup> = emptyList(),
    val flatItems: List<ProductListItem> = emptyList(),
    val totalProducts: Int = 0,
    val totalSuppliers: Int = 0,
    val config: ShareExportConfig = ShareExportConfig(),
    val totalsByCurrency: List<CurrencyTotal> = emptyList(),
    val totalsBySupplier: List<SupplierTotals> = emptyList(),
    val duplicateWarnings: List<DuplicateWarningGroup> = emptyList(),
    val priceComparisons: List<PriceComparisonEntry> = emptyList()
) {
    val isSingleSupplier: Boolean get() = totalSuppliers == 1
    val isEmpty: Boolean get() = totalProducts == 0
    val allItems: List<ProductListItem> get() = if (flatItems.isNotEmpty()) flatItems else groups.flatMap { it.items }
}

object MultiProductShareGrouping {

    /**
     * Deduplicates items by real database `product.id`, applies sorting/reordering from config,
     * groups strictly by real `product.supplierId`, and computes:
     *  - Currency-separated grand totals (never mixes currencies!)
     *  - Per-supplier currency-separated totals
     *  - Duplicate / similar item warnings
     *  - Cross-supplier price comparisons
     */
    fun groupBySupplier(
        items: List<ProductListItem>,
        config: ShareExportConfig = ShareExportConfig()
    ): MultiProductShareBundle {
        val uniqueItems = items.distinctBy { it.product.id }
        if (uniqueItems.isEmpty()) return MultiProductShareBundle(config = config)

        val itemOrderIndex = config.customItemOrder.withIndex().associate { (i, id) -> id to i }
        val supplierOrderIndex = config.customSupplierOrder.withIndex().associate { (i, id) -> id to i }

        val itemComparator = buildItemComparator(config.sortOption, itemOrderIndex)
        val sortedFlat = uniqueItems.sortedWith(itemComparator)

        val groupedMap = LinkedHashMap<Long, MutableList<ProductListItem>>()
        uniqueItems.forEach { item ->
            groupedMap.getOrPut(item.product.supplierId) { mutableListOf() }.add(item)
        }

        val groups = groupedMap.entries
            .map { (supplierId, supplierItems) ->
                val ref = supplierItems.first()
                val sortedItems = supplierItems.sortedWith(itemComparator)
                SupplierProductGroup(
                    supplierId = supplierId,
                    supplierName = ref.supplierName.ifBlank { "مورد غير مسمى" },
                    supplierPhone = ref.supplierPhone,
                    supplierManagerPhone = ref.supplierManagerPhone,
                    supplierSalesPhone = ref.supplierSalesPhone,
                    supplierEmail = ref.supplierEmail,
                    supplierAddress = ref.supplierAddress,
                    items = sortedItems,
                    totalsByCurrency = computeCurrencyTotals(sortedItems)
                )
            }
            .sortedWith { a, b ->
                val idxA = supplierOrderIndex[a.supplierId]
                val idxB = supplierOrderIndex[b.supplierId]
                when {
                    idxA != null && idxB != null -> idxA.compareTo(idxB)
                    idxA != null -> -1
                    idxB != null -> 1
                    else -> a.supplierName.lowercase().compareTo(b.supplierName.lowercase())
                }
            }

        val grandTotals = computeCurrencyTotals(uniqueItems)
        val supplierTotals = groups.map { g ->
            SupplierTotals(
                supplierId = g.supplierId,
                supplierName = g.supplierName,
                itemCount = g.items.size,
                totalsByCurrency = g.totalsByCurrency
            )
        }

        return MultiProductShareBundle(
            groups = groups,
            flatItems = if (config.groupBySupplier) groups.flatMap { it.items } else sortedFlat,
            totalProducts = uniqueItems.size,
            totalSuppliers = groups.size,
            config = config,
            totalsByCurrency = grandTotals,
            totalsBySupplier = supplierTotals,
            duplicateWarnings = detectDuplicates(uniqueItems),
            priceComparisons = buildPriceComparisons(uniqueItems)
        )
    }

    private fun buildItemComparator(
        sortOption: ShareSortOption,
        customIndex: Map<Long, Int>
    ): Comparator<ProductListItem> {
        val byName = compareBy<ProductListItem> {
            TextNormalizer.normalize(it.product.nameAr.ifBlank { it.product.nameEn })
        }
        return when (sortOption) {
            ShareSortOption.NAME -> byName
            ShareSortOption.SUPPLIER -> compareBy<ProductListItem> { it.supplierName.lowercase() }.then(byName)
            ShareSortOption.PRICE_ASC -> compareBy<ProductListItem> { it.product.price }.then(byName)
            ShareSortOption.PRICE_DESC -> compareByDescending<ProductListItem> { it.product.price }.then(byName)
            ShareSortOption.EXPIRY_ASC -> compareBy<ProductListItem> { it.product.expiryDateEpochDay ?: Long.MAX_VALUE }.then(byName)
            ShareSortOption.CUSTOM -> compareBy<ProductListItem> { customIndex[it.product.id] ?: Int.MAX_VALUE }.then(byName)
        }
    }

    fun computeCurrencyTotals(items: List<ProductListItem>): List<CurrencyTotal> {
        return items.groupBy { it.product.currencyCode.ifBlank { "YER" }.uppercase() }
            .entries
            .map { (code, list) ->
                CurrencyTotal(
                    currencyCode = code,
                    totalValue = list.sumOf { item ->
                        val qty = item.product.quantity
                        if (qty > 0.0) item.product.price * qty else item.product.price
                    },
                    totalQuantity = list.sumOf { it.product.quantity },
                    itemCount = list.size
                )
            }
            .sortedBy { codeRank(it.currencyCode) }
    }

    private fun codeRank(code: String): Int = when (code.uppercase()) {
        "YER" -> 0
        "SAR" -> 1
        "USD" -> 2
        else -> 10
    }

    /**
     * Detects duplicate or very similar items within the selected list
     * (matching normalized name + strength, or active ingredient + strength + dosage form).
     */
    fun detectDuplicates(items: List<ProductListItem>): List<DuplicateWarningGroup> {
        if (items.size < 2) return emptyList()
        val seenKeys = LinkedHashMap<String, DuplicateWarningGroup>()

        // Match 1: Same active ingredient + strength (exact pharmaceutical equivalent)
        val byIngredient = items.filter { it.product.ingredientEn.isNotBlank() || it.product.ingredientAr.isNotBlank() }
            .groupBy { item ->
                val ing = TextNormalizer.normalize(item.product.ingredientEn.ifBlank { item.product.ingredientAr })
                val str = item.product.strengthValue?.let { FormatUtils.formatNumber(it) }.orEmpty()
                val unit = TextNormalizer.normalize(item.product.strengthUnit)
                "ing:$ing|$str|$unit"
            }
            .filter { it.value.size > 1 }

        byIngredient.forEach { (key, group) ->
            val supCount = group.map { it.product.supplierId }.distinct().size
            val reason = if (supCount > 1) {
                "نفس المادة العلمية والتركيز لدى $supCount موردين مختلفين"
            } else {
                "أصناف متشابهة تحمل نفس المادة العلمية والتركيز"
            }
            seenKeys[key] = DuplicateWarningGroup(key, reason, group)
        }

        // Match 2: Same normalized trade name + strength (if not already captured above)
        val byName = items.groupBy { item ->
            val nm = TextNormalizer.normalize(item.product.nameEn.ifBlank { item.product.nameAr })
            val str = item.product.strengthValue?.let { FormatUtils.formatNumber(it) }.orEmpty()
            "nm:$nm|$str"
        }.filter { it.value.size > 1 }

        byName.forEach { (key, group) ->
            val ids = group.map { it.product.id }.toSet()
            val alreadyCaptured = seenKeys.values.any { existing ->
                existing.items.map { it.product.id }.toSet() == ids
            }
            if (!alreadyCaptured) {
                seenKeys[key] = DuplicateWarningGroup(key, "أسماء أصناف متطابقة أو مكررة", group)
            }
        }

        return seenKeys.values.toList()
    }

    /**
     * Builds price comparison entries for the same medicine available from 2+ different suppliers.
     */
    fun buildPriceComparisons(items: List<ProductListItem>): List<PriceComparisonEntry> {
        if (items.size < 2) return emptyList()
        return items.groupBy { item ->
            val p = item.product
            val baseKey = TextNormalizer.normalize(
                p.ingredientEn.ifBlank { p.ingredientAr }.ifBlank { p.nameEn.ifBlank { p.nameAr } }
            )
            val str = p.strengthValue?.let { FormatUtils.formatNumber(it) }.orEmpty()
            val unit = TextNormalizer.normalize(p.strengthUnit)
            "$baseKey|$str|$unit"
        }.entries
            .filter { (key, list) ->
                !key.startsWith("|") && list.map { it.product.supplierId }.distinct().size >= 2
            }
            .map { (key, list) ->
                val ref = list.first().product
                val strength = FormatUtils.formatStrength(ref.strengthValue, ref.strengthUnit)
                    .replace("\u2066", "").replace("\u2069", "")
                val ranges = list.groupBy { it.product.currencyCode.ifBlank { "YER" }.uppercase() }
                    .mapNotNull { (code, cItems) ->
                        val minItem = cItems.minByOrNull { it.product.price } ?: return@mapNotNull null
                        val maxItem = cItems.maxByOrNull { it.product.price } ?: return@mapNotNull null
                        CurrencyPriceRange(
                            currencyCode = code,
                            minPrice = minItem.product.price,
                            maxPrice = maxItem.product.price,
                            cheapestSupplierName = minItem.supplierName,
                            highestSupplierName = maxItem.supplierName
                        )
                    }
                    .sortedBy { codeRank(it.currencyCode) }

                PriceComparisonEntry(
                    matchKey = key,
                    displayName = ref.nameAr.ifBlank { ref.nameEn },
                    strengthLabel = strength,
                    items = list.sortedBy { it.product.price },
                    currencyRanges = ranges
                )
            }
            .sortedBy { it.displayName.lowercase() }
    }
}

object MultiProductShareHelper {

    fun buildFormattedText(
        bundle: MultiProductShareBundle,
        settings: ExpiryAlertSettingsEntity
    ): String {
        if (bundle.isEmpty) return ""
        val cfg = bundle.config
        val sb = StringBuilder()

        val headerTitle = cfg.reportTitle.trim().ifBlank { "قائمة الأصناف الدوائية — نهبل فارما" }
        sb.appendLine("📋 $headerTitle")
        sb.appendLine("التاريخ: ${DateUtils.formatDateTime(System.currentTimeMillis())}")
        if (cfg.generalNotes.isNotBlank()) {
            sb.appendLine("ملاحظة عامة: ${cfg.generalNotes.trim()}")
        }

        val effectiveGroup = cfg.includeSupplierInfo && cfg.groupBySupplier
        if (effectiveGroup && bundle.isSingleSupplier) {
            val g = bundle.groups.first()
            sb.appendLine("المورد: ${g.supplierName}")
            if (g.supplierPhone.isNotBlank()) sb.appendLine("الهاتف الرئيسي: ${g.supplierPhone}")
            if (g.supplierManagerPhone.isNotBlank()) sb.appendLine("هاتف المدير: ${g.supplierManagerPhone}")
            if (g.supplierSalesPhone.isNotBlank()) sb.appendLine("رقم المبيعات: ${g.supplierSalesPhone}")
            sb.appendLine("عدد الأصناف: ${bundle.totalProducts}")
            sb.appendLine("══════════════════")
            g.items.forEachIndexed { idx, item ->
                appendProductBlock(sb, idx + 1, item, settings, cfg, includeSupplierInline = false)
            }
        } else if (effectiveGroup) {
            sb.appendLine("عدد الأصناف: ${bundle.totalProducts} • عدد الموردين: ${bundle.totalSuppliers}")
            sb.appendLine("══════════════════")
            bundle.groups.forEachIndexed { gIdx, group ->
                if (gIdx > 0) sb.appendLine()
                sb.appendLine("🏢 المورد (${gIdx + 1}): ${group.supplierName} (${group.items.size} صنف)")
                if (group.supplierPhone.isNotBlank()) sb.appendLine("الهاتف الرئيسي: ${group.supplierPhone}")
                if (group.supplierManagerPhone.isNotBlank()) sb.appendLine("هاتف المدير: ${group.supplierManagerPhone}")
                if (group.supplierSalesPhone.isNotBlank()) sb.appendLine("رقم المبيعات: ${group.supplierSalesPhone}")
                sb.appendLine("──────────────")
                group.items.forEachIndexed { pIdx, item ->
                    appendProductBlock(sb, pIdx + 1, item, settings, cfg, includeSupplierInline = false)
                }
                if (cfg.showTotals && group.totalsByCurrency.isNotEmpty()) {
                    val totLine = group.totalsByCurrency.joinToString(" | ") {
                        "${FormatUtils.formatGrouped(it.totalValue)} ${it.currencyCode}"
                    }
                    sb.appendLine("   إجمالي المورد: $totLine")
                }
            }
        } else {
            if (cfg.includeSupplierInfo) {
                sb.appendLine("عدد الأصناف: ${bundle.totalProducts} • عدد الموردين: ${bundle.totalSuppliers}")
            } else {
                sb.appendLine("عدد الأصناف: ${bundle.totalProducts}")
            }
            sb.appendLine("══════════════════")
            bundle.allItems.forEachIndexed { idx, item ->
                appendProductBlock(sb, idx + 1, item, settings, cfg, includeSupplierInline = cfg.includeSupplierInfo)
            }
        }

        if (cfg.showTotals && bundle.totalsByCurrency.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("══════════════════")
            sb.appendLine("الإجمالي الكلي حسب العملة:")
            bundle.totalsByCurrency.forEach { t ->
                sb.appendLine("• ${FormatUtils.formatGrouped(t.totalValue)} ${t.currencyCode} (${t.itemCount} صنف)")
            }
        }

        return sb.toString().trim()
    }

    private fun appendProductBlock(
        sb: StringBuilder,
        index: Int,
        item: ProductListItem,
        settings: ExpiryAlertSettingsEntity,
        cfg: ShareExportConfig,
        includeSupplierInline: Boolean
    ) {
        val p = item.product
        val eval = ExpiryEvaluator.evaluate(p.expiryDateEpochDay, settings)
        val primaryName = p.nameAr.ifBlank { p.nameEn }
        val secondaryName = if (p.nameAr.isNotBlank() && p.nameEn.isNotBlank()) p.nameEn else ""
        val strength = FormatUtils.formatStrength(p.strengthValue, p.strengthUnit)
            .replace("\u2066", "").replace("\u2069", "")

        sb.append("$index) $primaryName")
        if (cfg.showStrength && strength.isNotBlank()) sb.append(" — $strength")
        sb.appendLine()

        if (cfg.layoutMode == ShareLayoutMode.COMPACT) {
            val parts = mutableListOf<String>()
            if (includeSupplierInline) parts += item.supplierName
            if (cfg.showDosageForm && p.dosageFormAr.isNotBlank()) parts += p.dosageFormAr
            if (cfg.showQuantity) parts += "الكمية: ${FormatUtils.formatNumber(p.quantity)}"
            if (cfg.showPrice) parts += "السعر: ${FormatUtils.formatGrouped(p.price)} ${p.currencyCode}"
            if (cfg.showExpiry && p.expiryDateEpochDay != null) parts += "انتهاء: ${DateUtils.formatFullDate(p.expiryDateEpochDay)}"
            if (parts.isNotEmpty()) sb.appendLine("   ${parts.joinToString(" | ")}")
            return
        }

        if (secondaryName.isNotBlank()) sb.appendLine("   الاسم الإنجليزي: $secondaryName")
        if (includeSupplierInline) sb.appendLine("   المورد: ${item.supplierName}")
        if (cfg.showIngredient) {
            val ing = buildString {
                if (p.ingredientAr.isNotBlank()) append(p.ingredientAr)
                if (p.ingredientAr.isNotBlank() && p.ingredientEn.isNotBlank()) append(" / ")
                if (p.ingredientEn.isNotBlank()) append(p.ingredientEn)
            }
            if (ing.isNotBlank()) sb.appendLine("   المادة العلمية: $ing")
        }
        if (cfg.showDosageForm && p.dosageFormAr.isNotBlank()) sb.appendLine("   الشكل العلاجي: ${p.dosageFormAr}")
        if (cfg.showOrigin && p.countryOfOrigin.isNotBlank()) sb.appendLine("   بلد المنشأ: ${p.countryOfOrigin}")
        if (cfg.showQuantity) sb.appendLine("   الكمية: ${FormatUtils.formatNumber(p.quantity)}")
        if (cfg.showPrice) sb.appendLine("   السعر: ${FormatUtils.formatGrouped(p.price)} ${p.currencyCode}")
        if (cfg.showExpiry && p.expiryDateEpochDay != null) {
            sb.appendLine("   تاريخ الانتهاء: ${DateUtils.formatFullDate(p.expiryDateEpochDay)} (${eval.level.labelAr})")
        }
        if (cfg.showNotes && p.notes.isNotBlank()) sb.appendLine("   ملاحظات: ${p.notes}")
    }

    fun buildPlainTextShareIntent(text: String, chooserTitle: String = "مشاركة قائمة الأصناف"): Intent {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            putExtra(Intent.EXTRA_SUBJECT, "قائمة أصناف نهبل فارما")
        }
        return Intent.createChooser(sendIntent, chooserTitle)
    }

    fun sharePlainText(context: Context, text: String, chooserTitle: String = "مشاركة قائمة الأصناف"): Boolean {
        return try {
            context.startActivity(buildPlainTextShareIntent(text, chooserTitle))
            true
        } catch (_: Exception) {
            false
        }
    }

    fun buildWhatsAppTextIntent(text: String, packageName: String = "com.whatsapp"): Intent {
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            setPackage(packageName)
        }
    }

    fun launchWhatsAppText(context: Context, text: String): Boolean {
        val pm = context.packageManager
        for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            val intent = buildWhatsAppTextIntent(text, pkg)
            if (intent.resolveActivity(pm) != null) {
                return try {
                    context.startActivity(intent)
                    true
                } catch (_: Exception) {
                    continue
                }
            }
        }
        return sharePlainText(context, text, "مشاركة عبر WhatsApp أو تطبيق آخر")
    }

    fun launchWhatsAppFile(
        context: Context,
        file: File,
        mimeType: String,
        caption: String,
        chooserTitle: String,
        mediaStorage: MediaStorageManager
    ): Boolean {
        val uri = mediaStorage.getFileProviderUri(file)
        val pm = context.packageManager
        for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                if (caption.isNotBlank()) putExtra(Intent.EXTRA_TEXT, caption)
                clipData = ClipData.newRawUri(file.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                setPackage(pkg)
            }
            if (intent.resolveActivity(pm) != null) {
                return try {
                    context.startActivity(intent)
                    true
                } catch (_: Exception) {
                    continue
                }
            }
        }
        return ProductShareHelper.shareExportedFile(context, file, mimeType, chooserTitle, mediaStorage)
    }

    /**
     * Resolves the best existing local image file for a product (preferring full image, falling back to thumbnail).
     */
    fun resolveProductImageFile(item: ProductListItem): File? {
        val p = item.product
        val full = p.imagePath?.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
        if (full != null) return full
        return p.thumbnailPath?.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
    }

    fun collectImageFiles(bundle: MultiProductShareBundle): List<Pair<ProductListItem, File>> {
        return bundle.allItems.mapNotNull { item ->
            resolveProductImageFile(item)?.let { file -> item to file }
        }
    }

    fun buildMultipleImagesIntent(
        context: Context,
        imageFiles: List<File>,
        caption: String,
        mediaStorage: MediaStorageManager
    ): Intent? {
        if (imageFiles.isEmpty()) return null
        val uris = ArrayList<android.net.Uri>(imageFiles.size)
        for (file in imageFiles) {
            uris.add(mediaStorage.getFileProviderUri(file))
        }
        val clip = ClipData.newRawUri(imageFiles.first().name, uris.first())
        for (i in 1 until uris.size) {
            clip.addItem(ClipData.Item(uris[i]))
        }
        return if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uris.first())
                if (caption.isNotBlank()) putExtra(Intent.EXTRA_TEXT, caption)
                clipData = clip
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "image/jpeg"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                if (caption.isNotBlank()) putExtra(Intent.EXTRA_TEXT, caption)
                clipData = clip
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    fun shareMultipleProductImages(
        context: Context,
        bundle: MultiProductShareBundle,
        settings: ExpiryAlertSettingsEntity,
        mediaStorage: MediaStorageManager,
        chooserTitle: String = "مشاركة صور جميع الأصناف"
    ): Boolean {
        val pairs = collectImageFiles(bundle)
        if (pairs.isEmpty()) return false
        val caption = buildFormattedText(bundle, settings)
        val intent = buildMultipleImagesIntent(context, pairs.map { it.second }, caption, mediaStorage) ?: return false
        return try {
            context.startActivity(Intent.createChooser(intent, chooserTitle))
            true
        } catch (_: Exception) {
            false
        }
    }
}
