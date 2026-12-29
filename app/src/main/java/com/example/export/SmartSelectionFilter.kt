package com.example.export

import com.example.data.local.ProductListItem
import com.example.util.DateUtils
import com.example.util.FormatUtils
import com.example.util.TextNormalizer

enum class ExpiryWindowFilter(val labelAr: String, val maxDays: Long?) {
    ALL("كل الصلاحيات", null),
    EXPIRED_ONLY("منتهية فقط", -1L),
    WITHIN_30("خلال 30 يوم", 30L),
    WITHIN_60("خلال 60 يوم", 60L),
    WITHIN_90("خلال 90 يوم", 90L),
    WITHIN_180("خلال 6 أشهر", 180L),
    WITHIN_365("خلال سنة", 365L)
}

/**
 * Multi-criteria smart filter for Selection Mode.
 * Supports multi-term search (comma/Arabic-comma/semicolon/newline separated),
 * supplier filter, dosage form filter, expiry window filter, and price range filter.
 */
data class SmartSelectionFilter(
    val searchQuery: String = "",
    val supplierId: Long? = null,
    val dosageFormAr: String? = null,
    val expiryWindow: ExpiryWindowFilter = ExpiryWindowFilter.ALL,
    val minPriceText: String = "",
    val maxPriceText: String = "",
    val priceCurrencyCode: String? = null
) {
    val activeFilterCount: Int
        get() {
            var count = 0
            if (supplierId != null) count++
            if (!dosageFormAr.isNullOrBlank()) count++
            if (expiryWindow != ExpiryWindowFilter.ALL) count++
            if (minPriceText.isNotBlank() || maxPriceText.isNotBlank()) count++
            return count
        }

    val isMultiTermQuery: Boolean
        get() = parseTerms(searchQuery).size > 1

    val parsedTerms: List<String>
        get() = parseTerms(searchQuery)

    fun minPriceValue(): Double? = FormatUtils.parseFlexibleNumber(minPriceText)
    fun maxPriceValue(): Double? = FormatUtils.parseFlexibleNumber(maxPriceText)

    companion object {
        private val TERM_SPLIT_REGEX = Regex("[,،;؛\\n]+")

        fun parseTerms(raw: String): List<String> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return emptyList()
            return trimmed.split(TERM_SPLIT_REGEX)
                .map { TextNormalizer.normalize(it) }
                .filter { it.isNotEmpty() }
                .distinct()
        }

        /**
         * Filters items cleanly in-memory from live Room rows so multi-term search,
         * dosage form, expiry window, and price range update instantaneously with zero lag.
         */
        fun apply(
            allItems: List<ProductListItem>,
            filter: SmartSelectionFilter,
            todayEpochDay: Long = DateUtils.todayEpochDay()
        ): List<ProductListItem> {
            val terms = filter.parsedTerms
            val minP = filter.minPriceValue()
            val maxP = filter.maxPriceValue()
            val formNorm = TextNormalizer.normalize(filter.dosageFormAr)

            return allItems.filter { item ->
                val p = item.product

                // 1. Supplier filter
                if (filter.supplierId != null && p.supplierId != filter.supplierId) return@filter false

                // 2. Dosage form filter
                if (formNorm.isNotEmpty()) {
                    val pFormAr = TextNormalizer.normalize(p.dosageFormAr)
                    val pFormEn = TextNormalizer.normalize(p.dosageFormEn)
                    if (pFormAr != formNorm && pFormEn != formNorm && !pFormAr.contains(formNorm)) {
                        return@filter false
                    }
                }

                // 3. Expiry window filter
                if (filter.expiryWindow != ExpiryWindowFilter.ALL) {
                    val expDay = p.expiryDateEpochDay ?: return@filter false
                    val remaining = DateUtils.daysUntil(expDay, todayEpochDay)
                    val matchExpiry = when (filter.expiryWindow) {
                        ExpiryWindowFilter.EXPIRED_ONLY -> remaining < 0
                        ExpiryWindowFilter.ALL -> true
                        else -> remaining <= (filter.expiryWindow.maxDays ?: Long.MAX_VALUE)
                    }
                    if (!matchExpiry) return@filter false
                }

                // 4. Price range filter (optionally scoped to currency)
                if (minP != null || maxP != null) {
                    if (!filter.priceCurrencyCode.isNullOrBlank() &&
                        !p.currencyCode.equals(filter.priceCurrencyCode, ignoreCase = true)
                    ) {
                        return@filter false
                    }
                    if (minP != null && p.price < minP) return@filter false
                    if (maxP != null && p.price > maxP) return@filter false
                }

                // 5. Single or Multi-term search (OR across separated terms)
                if (terms.isNotEmpty()) {
                    val haystack = buildString {
                        append(p.normalizedSearch)
                        append(" | ")
                        append(TextNormalizer.normalize(item.supplierName))
                        append(" | ")
                        append(TextNormalizer.normalize(p.nameAr))
                        append(" | ")
                        append(TextNormalizer.normalize(p.nameEn))
                        append(" | ")
                        append(TextNormalizer.normalize(p.ingredientAr))
                        append(" | ")
                        append(TextNormalizer.normalize(p.ingredientEn))
                        append(" | ")
                        append(TextNormalizer.normalize(p.dosageFormAr))
                        append(" | ")
                        append(TextNormalizer.normalize(p.countryOfOrigin))
                        if (p.strengthValue != null) {
                            val s = FormatUtils.formatNumber(p.strengthValue)
                            append(" | ").append(s)
                            if (!p.strengthUnit.isNullOrBlank()) {
                                append(" | ").append(TextNormalizer.normalize("$s ${p.strengthUnit}"))
                                append(" | ").append(TextNormalizer.normalize("$s${p.strengthUnit}"))
                            }
                        }
                    }
                    val matchedAny = terms.any { term -> haystack.contains(term) }
                    if (!matchedAny) return@filter false
                }

                true
            }
        }
    }
}
