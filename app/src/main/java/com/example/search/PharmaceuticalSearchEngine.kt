package com.example.search

import com.example.data.local.OriginCountries
import com.example.data.local.ProductListItem
import com.example.util.FormatUtils
import com.example.util.TextNormalizer
import kotlin.math.abs
import kotlin.math.min

/**
 * Filter criteria applied simultaneously & independently by the Advanced Smart Search Engine.
 */
data class OriginFilterOption(
    val nameAr: String,
    val nameEn: String,
    val flag: String,
    val productCount: Int
) {
    val displayLabel: String
        get() = if (flag.isNotEmpty()) "$flag $nameAr" else nameAr
}

data class DosageFormFilterOption(
    val dosageFormId: Long?,
    val nameAr: String,
    val nameEn: String,
    val productCount: Int
) {
    val displayLabel: String
        get() = if (nameAr.isNotBlank() && nameEn.isNotBlank() && !nameAr.equals(nameEn, ignoreCase = true)) {
            "$nameAr | $nameEn"
        } else {
            nameAr.ifBlank { nameEn }
        }
}

data class AdvancedSearchFilter(
    val query: String = "",
    val supplierId: Long? = null,
    val originCountry: OriginFilterOption? = null,
    val dosageForm: DosageFormFilterOption? = null
) {
    val hasActiveFilter: Boolean
        get() = query.isNotBlank() || supplierId != null || originCountry != null || dosageForm != null
}

enum class SearchMatchField(val labelAr: String) {
    NONE(""),
    TRADE_NAME("مطابق بالاسم التجاري"),
    ACTIVE_INGREDIENT("مطابق بالمادة العلمية"),
    ALIAS("مطابق بمرادف المادة العلمية"),
    MANUFACTURER("مطابق بالشركة المصنعة"),
    SUPPLIER("مطابق باسم المورد"),
    STRENGTH("مطابق بالتركيز")
}

enum class StrengthMatchKind {
    NO_STRENGTH_IN_QUERY,
    EXACT_SAME_UNIT,
    EQUIVALENT_UNIT,
    MISMATCH,
    MISSING_PRODUCT_STRENGTH
}

data class StrengthSpec(
    val value: Double,
    val canonicalUnit: String,
    val family: UnitFamily,
    val baseValue: Double
)

enum class UnitFamily {
    MASS_MG,       // 1 g == 1000 mg == 1,000,000 mcg, 1 kg == 1,000,000 mg
    VOLUME_ML,     // 1 L == 1000 ml
    COMPOUND,      // mg/5ml, mg/ml, g/ml, etc. (exact unit match ONLY)
    SPECIAL,       // IU, mIU, U, %, mmol, mEq, CFU (exact unit match ONLY)
    UNITLESS       // bare number with no unit specified
}

data class ParsedSearchQuery(
    val rawQuery: String,
    val textQuery: String,
    val normalizedText: String,
    val compactText: String,
    val tokens: List<String>,
    val strengthSpec: StrengthSpec?
)

data class RankedProductMatch(
    val item: ProductListItem,
    val score: Int,
    val matchedField: SearchMatchField,
    val strengthMatch: StrengthMatchKind,
    val isFuzzy: Boolean = false
)

data class SearchSupplierGroup(
    val supplierId: Long,
    val supplierName: String,
    val supplierPhone: String,
    val bestScore: Int,
    val matches: List<RankedProductMatch>
)

data class PharmaceuticalSearchResult(
    val parsedQuery: ParsedSearchQuery,
    val totalMatches: Int = 0,
    val totalSuppliers: Int = 0,
    val rankedItems: List<RankedProductMatch> = emptyList(),
    val supplierGroups: List<SearchSupplierGroup> = emptyList()
) {
    val isEmpty: Boolean get() = totalMatches == 0
}

/**
 * Pure, high-precision pharmaceutical strength parser & safe unit equivalence evaluator.
 * Strictly converts ONLY exact metric mass (kg/g/mg/mcg) and volume (L/ml) units.
 * Never guesses or cross-converts compound/clinical units (mg/5ml, IU, %, mmol, mEq).
 */
object StrengthParser {

    // Matches strength expressions with optional spaces, Arabic-Indic digits, decimals, and compound units.
    // Note: ordered longer units first so "mg/5ml" matches before "mg", and "mcg" before "g".
    private val STRENGTH_UNIT_ALTERNATION = listOf(
        "mg/5ml", "mg/ml", "g/ml", "mg/g", "mcg/ml", "mcg/dose", "mg/dose", "iu/ml", "u/ml",
        "miu", "iu", "mmol", "mol", "meq", "cfu", "mcg", "μg", "ug", "kg", "mg", "ng", "pg",
        "gm", "gr", "grams", "gram", "ml", "g", "l", "u", "%",
        "ميكروغرام", "ميكروجرام", "مليغرام", "مليجرام", "ملليلتر", "مليلتر",
        "كيلوغرام", "كيلوجرام", "كجم", "غرام", "جرام", "ملجم", "ملغ", "مجم",
        "مكغ", "جم", "غ", "مل", "لتر"
    ).joinToString("|") { Regex.escape(it) }

    // Boundary check prevents capturing digits inside words like "B12" unless followed by a known unit.
    private val STRENGTH_REGEX = Regex(
        pattern = "(?<![\\d.,])([0-9]+(?:[.,][0-9]+)?)\\s*($STRENGTH_UNIT_ALTERNATION)(?![a-zA-Z\\u0600-\\u06FF])",
        option = RegexOption.IGNORE_CASE
    )

    private val AR_DIGITS_MAP = mapOf(
        '٠' to '0', '١' to '1', '٢' to '2', '٣' to '3', '٤' to '4',
        '٥' to '5', '٦' to '6', '٧' to '7', '٨' to '8', '٩' to '9',
        '٫' to '.'
    )

    fun normalizeDigits(raw: String): String = buildString(raw.length) {
        for (ch in raw) {
            append(AR_DIGITS_MAP[ch] ?: ch)
        }
    }

    fun canonicalizeUnit(rawUnit: String?): Pair<String, UnitFamily>? {
        if (rawUnit.isNullOrBlank()) return null
        val u = rawUnit.trim().lowercase()
            .replace(" ", "")
            .replace("أ", "ا")
            .replace("إ", "ا")
            .replace("آ", "ا")
        return when (u) {
            "kg", "كيلوغرام", "كيلوجرام", "كجم" -> "kg" to UnitFamily.MASS_MG
            "g", "gm", "gr", "gram", "grams", "غرام", "جرام", "جم", "غ" -> "g" to UnitFamily.MASS_MG
            "mg", "مليغرام", "مليجرام", "ملجم", "ملغ", "مجم" -> "mg" to UnitFamily.MASS_MG
            "mcg", "ug", "μg", "ميكروغرام", "ميكروجرام", "مكغ" -> "mcg" to UnitFamily.MASS_MG
            "l", "لتر" -> "l" to UnitFamily.VOLUME_ML
            "ml", "ملليلتر", "مليلتر", "مل" -> "ml" to UnitFamily.VOLUME_ML
            "mg/5ml", "mg/ml", "g/ml", "mg/g", "mcg/ml", "mcg/dose", "mg/dose", "iu/ml", "u/ml" ->
                u to UnitFamily.COMPOUND
            "iu", "miu", "u", "%", "mmol", "mol", "meq", "cfu", "ng", "pg" ->
                u to UnitFamily.SPECIAL
            else -> u to UnitFamily.SPECIAL
        }
    }

    fun toSpec(value: Double?, rawUnit: String?): StrengthSpec? {
        if (value == null || !value.isFinite() || value <= 0.0) return null
        val pair = canonicalizeUnit(rawUnit)
        if (pair == null) {
            return StrengthSpec(value, "", UnitFamily.UNITLESS, value)
        }
        val (canonical, family) = pair
        val base = when (canonical) {
            "kg" -> value * 1_000_000.0
            "g" -> value * 1_000.0
            "mg" -> value
            "mcg" -> value / 1_000.0
            "l" -> value * 1_000.0
            "ml" -> value
            else -> value
        }
        return StrengthSpec(value = value, canonicalUnit = canonical, family = family, baseValue = base)
    }

    fun parseFromQuery(rawQuery: String): ParsedSearchQuery {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) {
            return ParsedSearchQuery("", "", "", "", emptyList(), null)
        }
        val digitNormalized = normalizeDigits(trimmed)
        val match = STRENGTH_REGEX.find(digitNormalized)
        val extractedSpec = match?.let { m ->
            val valStr = m.groupValues[1].replace(',', '.')
            val num = valStr.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
            val unitStr = m.groupValues[2]
            if (num != null) toSpec(num, unitStr) else null
        }

        // Remove the matched strength span (even if glued to drug name like "ceftriaxone1g")
        val textWithoutStrength = if (match != null && extractedSpec != null) {
            digitNormalized.removeRange(match.range).trim()
        } else {
            digitNormalized
        }
        val normalizedText = TextNormalizer.normalize(textWithoutStrength)
        val compactText = normalizedText.replace(" ", "")
        val tokens = normalizedText.split(" ").filter { it.isNotEmpty() }

        return ParsedSearchQuery(
            rawQuery = rawQuery,
            textQuery = textWithoutStrength,
            normalizedText = normalizedText,
            compactText = compactText,
            tokens = tokens,
            strengthSpec = extractedSpec
        )
    }

    /**
     * Strict pharmaceutical strength comparison.
     * Prevents mixing e.g. 500mg vs 1g vs 2g, while accurately recognizing 1g == 1000mg.
     */
    fun compareStrength(
        querySpec: StrengthSpec?,
        productValue: Double?,
        productUnit: String?
    ): StrengthMatchKind {
        if (querySpec == null) return StrengthMatchKind.NO_STRENGTH_IN_QUERY
        val prodSpec = toSpec(productValue, productUnit) ?: return StrengthMatchKind.MISSING_PRODUCT_STRENGTH

        // If exact same canonical unit and numeric value
        if (querySpec.canonicalUnit == prodSpec.canonicalUnit &&
            nearlyEqual(querySpec.value, prodSpec.value)
        ) {
            return StrengthMatchKind.EXACT_SAME_UNIT
        }

        // Safe exact metric equivalence ONLY within same physical family (MASS_MG or VOLUME_ML)
        if ((querySpec.family == UnitFamily.MASS_MG && prodSpec.family == UnitFamily.MASS_MG) ||
            (querySpec.family == UnitFamily.VOLUME_ML && prodSpec.family == UnitFamily.VOLUME_ML)
        ) {
            if (nearlyEqual(querySpec.baseValue, prodSpec.baseValue)) {
                return StrengthMatchKind.EQUIVALENT_UNIT
            }
        }

        return StrengthMatchKind.MISMATCH
    }

    private fun nearlyEqual(a: Double, b: Double): Boolean {
        val tol = maxOf(1e-6, maxOf(abs(a), abs(b)) * 1e-6)
        return abs(a - b) <= tol
    }
}

/**
 * Nahbal Pharma — Advanced Smart Pharmaceutical Search Engine.
 *
 * Guarantees:
 * - Bilingual Arabic/English trade name AND active ingredient search (never confusing the two).
 * - Space-insensitive matching (e.g., "ceftriaxone1g" matches "Ceftriaxone 1 g").
 * - Strict strength accuracy (e.g., "1g" matches "1g" & "1000mg" ONLY — never "500mg" or "2g").
 * - Safe bounded fuzzy matching ONLY for longer drug tokens (>= 5 chars), never numbers/strengths.
 * - Simultaneous filtering with Country of Origin, Dosage Form, and Supplier.
 * - Deterministic ranking (Exact > Prefix > Partial > Compact > Alias > Manufacturer/Supplier > Fuzzy).
 * - Supplier-grouped results preserving every supplier carrying the medicine independently.
 */
object PharmaceuticalSearchEngine {

    /**
     * Evaluates and ranks candidate products (already filtered by SQL indices when possible,
     * and defensively double-checked for origin/dosage/supplier accuracy).
     */
    fun search(
        candidates: List<ProductListItem>,
        filter: AdvancedSearchFilter,
        aliasMatchedProductIds: Set<Long> = emptySet()
    ): PharmaceuticalSearchResult {
        val parsed = StrengthParser.parseFromQuery(filter.query)

        // Filter defensively by supplier, origin, and dosage form so pure engine calls remain exact
        val prefiltered = candidates.filter { item ->
            val p = item.product
            if (filter.supplierId != null && p.supplierId != filter.supplierId) return@filter false
            if (filter.originCountry != null) {
                val target = filter.originCountry.nameAr.ifBlank { filter.originCountry.nameEn }
                if (!OriginCountries.matches(p.countryOfOrigin, target) &&
                    !OriginCountries.matches(p.countryOfOrigin, filter.originCountry.nameEn)
                ) {
                    return@filter false
                }
            }
            if (filter.dosageForm != null) {
                val df = filter.dosageForm
                val matchesById = df.dosageFormId != null && p.dosageFormId == df.dosageFormId
                val matchesLegacyLabel = p.dosageFormId == null && (
                    TextNormalizer.normalize(p.dosageFormAr) == TextNormalizer.normalize(df.nameAr) ||
                        (df.nameEn.isNotBlank() && TextNormalizer.normalize(p.dosageFormEn) == TextNormalizer.normalize(df.nameEn))
                    )
                if (!matchesById && !matchesLegacyLabel) return@filter false
            }
            true
        }

        val ranked = if (parsed.normalizedText.isEmpty() && parsed.strengthSpec == null) {
            // No text query: return all prefiltered items in recency order
            prefiltered.map {
                RankedProductMatch(
                    item = it,
                    score = 100,
                    matchedField = SearchMatchField.NONE,
                    strengthMatch = StrengthMatchKind.NO_STRENGTH_IN_QUERY
                )
            }
        } else {
            val strictMatches = mutableListOf<RankedProductMatch>()
            val fuzzyCandidates = mutableListOf<ProductListItem>()

            for (item in prefiltered) {
                val p = item.product
                val strengthKind = StrengthParser.compareStrength(
                    parsed.strengthSpec,
                    p.strengthValue,
                    p.strengthUnit
                )
                // STRICT RULE: If the query specifies a strength (e.g. 1g), reject mismatches (500mg, 2g)
                if (parsed.strengthSpec != null &&
                    (strengthKind == StrengthMatchKind.MISMATCH || strengthKind == StrengthMatchKind.MISSING_PRODUCT_STRENGTH)
                ) {
                    continue
                }

                // Pure strength search (e.g., user typed "1g" or "500mg" only)
                if (parsed.normalizedText.isEmpty()) {
                    val baseScore = when (strengthKind) {
                        StrengthMatchKind.EXACT_SAME_UNIT -> 1000
                        StrengthMatchKind.EQUIVALENT_UNIT -> 940
                        else -> 0
                    }
                    if (baseScore > 0) {
                        strictMatches += RankedProductMatch(
                            item = item,
                            score = baseScore,
                            matchedField = SearchMatchField.STRENGTH,
                            strengthMatch = strengthKind
                        )
                    }
                    continue
                }

                val textMatch = scoreTextMatch(item, parsed, item.product.id in aliasMatchedProductIds)
                if (textMatch != null) {
                    val strengthBonus = when (strengthKind) {
                        StrengthMatchKind.EXACT_SAME_UNIT -> 160
                        StrengthMatchKind.EQUIVALENT_UNIT -> 120
                        else -> 0
                    }
                    strictMatches += RankedProductMatch(
                        item = item,
                        score = textMatch.first + strengthBonus,
                        matchedField = textMatch.second,
                        strengthMatch = strengthKind,
                        isFuzzy = false
                    )
                } else if (parsed.normalizedText.length >= 5) {
                    fuzzyCandidates += item
                }
            }

            // Conservative fuzzy fallback runs ONLY when strict matches are sparse or empty
            val finalMatches = if (strictMatches.isEmpty() && fuzzyCandidates.isNotEmpty()) {
                val fuzzyMatches = mutableListOf<RankedProductMatch>()
                for (item in fuzzyCandidates) {
                    val strengthKind = StrengthParser.compareStrength(
                        parsed.strengthSpec,
                        item.product.strengthValue,
                        item.product.strengthUnit
                    )
                    val fm = scoreFuzzyMatch(item, parsed)
                    if (fm != null) {
                        val strengthBonus = when (strengthKind) {
                            StrengthMatchKind.EXACT_SAME_UNIT -> 60
                            StrengthMatchKind.EQUIVALENT_UNIT -> 40
                            else -> 0
                        }
                        fuzzyMatches += RankedProductMatch(
                            item = item,
                            score = fm.first + strengthBonus,
                            matchedField = fm.second,
                            strengthMatch = strengthKind,
                            isFuzzy = true
                        )
                    }
                }
                fuzzyMatches
            } else {
                strictMatches
            }

            finalMatches.sortedWith(
                compareByDescending<RankedProductMatch> { it.score }
                    .thenBy { it.item.product.strengthValue ?: Double.MAX_VALUE }
                    .thenBy { it.item.product.price }
                    .thenBy { TextNormalizer.normalize(it.item.product.nameAr.ifBlank { it.item.product.nameEn }) }
            )
        }

        // Group strictly by supplierId so every supplier carrying the medicine appears clearly with its own price
        val grouped = ranked
            .groupBy { it.item.product.supplierId }
            .entries
            .map { (supplierId, list) ->
                val ref = list.first().item
                SearchSupplierGroup(
                    supplierId = supplierId,
                    supplierName = ref.supplierName.ifBlank { "مورد غير مسمى" },
                    supplierPhone = ref.supplierPhone,
                    bestScore = list.maxOf { it.score },
                    matches = list
                )
            }
            .sortedWith(
                compareByDescending<SearchSupplierGroup> { it.bestScore }
                    .thenBy { it.matches.minOfOrNull { m -> m.item.product.price } ?: Double.MAX_VALUE }
                    .thenBy { it.supplierName.lowercase() }
            )

        return PharmaceuticalSearchResult(
            parsedQuery = parsed,
            totalMatches = ranked.size,
            totalSuppliers = grouped.size,
            rankedItems = ranked,
            supplierGroups = grouped
        )
    }

    private fun scoreTextMatch(
        item: ProductListItem,
        parsed: ParsedSearchQuery,
        matchedViaAliasTable: Boolean
    ): Pair<Int, SearchMatchField>? {
        val p = item.product
        val q = parsed.normalizedText
        val qc = parsed.compactText

        val nameAr = TextNormalizer.normalize(p.nameAr)
        val nameEn = TextNormalizer.normalize(p.nameEn)
        val ingAr = TextNormalizer.normalize(p.ingredientAr)
        val ingEn = TextNormalizer.normalize(p.ingredientEn)
        val mfr = TextNormalizer.normalize(p.manufacturer)
        val sup = TextNormalizer.normalize(item.supplierName)

        // 1. Exact Trade Name (highest priority)
        if (q == nameAr || q == nameEn) return 1000 to SearchMatchField.TRADE_NAME
        // 2. Exact Active Ingredient (distinct priority just below trade name)
        if (q == ingAr || q == ingEn) return 930 to SearchMatchField.ACTIVE_INGREDIENT
        // 3. Prefix on Trade Name
        if ((nameAr.isNotEmpty() && nameAr.startsWith(q)) || (nameEn.isNotEmpty() && nameEn.startsWith(q))) {
            return 820 to SearchMatchField.TRADE_NAME
        }
        // 4. Prefix on Active Ingredient
        if ((ingAr.isNotEmpty() && ingAr.startsWith(q)) || (ingEn.isNotEmpty() && ingEn.startsWith(q))) {
            return 780 to SearchMatchField.ACTIVE_INGREDIENT
        }
        // 5. Partial substring on Trade Name
        if ((nameAr.isNotEmpty() && nameAr.contains(q)) || (nameEn.isNotEmpty() && nameEn.contains(q))) {
            return 680 to SearchMatchField.TRADE_NAME
        }
        // 6. Partial substring on Active Ingredient
        if ((ingAr.isNotEmpty() && ingAr.contains(q)) || (ingEn.isNotEmpty() && ingEn.contains(q))) {
            return 650 to SearchMatchField.ACTIVE_INGREDIENT
        }
        // 7. Space-insensitive compact matching (e.g., "ceftriaxone1g" or "amoxclav")
        if (qc.length >= 3) {
            val cNameAr = nameAr.replace(" ", "")
            val cNameEn = nameEn.replace(" ", "")
            val cIngAr = ingAr.replace(" ", "")
            val cIngEn = ingEn.replace(" ", "")
            if (cNameAr == qc || cNameEn == qc) return 620 to SearchMatchField.TRADE_NAME
            if (cIngAr == qc || cIngEn == qc) return 610 to SearchMatchField.ACTIVE_INGREDIENT
            if ((cNameAr.isNotEmpty() && cNameAr.contains(qc)) || (cNameEn.isNotEmpty() && cNameEn.contains(qc))) {
                return 570 to SearchMatchField.TRADE_NAME
            }
            if ((cIngAr.isNotEmpty() && cIngAr.contains(qc)) || (cIngEn.isNotEmpty() && cIngEn.contains(qc))) {
                return 555 to SearchMatchField.ACTIVE_INGREDIENT
            }
        }
        // 8. Multi-token AND match across trade name & ingredient
        if (parsed.tokens.size > 1) {
            val combinedTrade = "$nameAr $nameEn"
            val combinedIng = "$ingAr $ingEn"
            if (parsed.tokens.all { combinedTrade.contains(it) }) {
                return 540 to SearchMatchField.TRADE_NAME
            }
            if (parsed.tokens.all { combinedIng.contains(it) || combinedTrade.contains(it) }) {
                return 525 to SearchMatchField.ACTIVE_INGREDIENT
            }
        }
        // 9. Active ingredient alias (from Room ingredient_aliases or stored normalized_search)
        if (matchedViaAliasTable) {
            return 510 to SearchMatchField.ALIAS
        }
        // 10. Manufacturer or Supplier name match
        if (mfr.isNotEmpty() && mfr.contains(q)) {
            return 440 to SearchMatchField.MANUFACTURER
        }
        if (sup.isNotEmpty() && sup.contains(q)) {
            return 410 to SearchMatchField.SUPPLIER
        }

        // 11. Check normalized_search ONLY for whole-token/substring safety (avoids noise if alias cached there)
        val normIdx = p.normalizedSearch
        if (normIdx.isNotEmpty() && normIdx.contains(q)) {
            return 490 to SearchMatchField.ALIAS
        }

        return null
    }

    /**
     * Conservative bounded Levenshtein fuzzy matcher.
     * ONLY runs on drug name / active ingredient tokens of length >= 5 (never numbers/strengths)
     * with strict distance caps so unrelated drugs are NEVER surfaced.
     */
    private fun scoreFuzzyMatch(
        item: ProductListItem,
        parsed: ParsedSearchQuery
    ): Pair<Int, SearchMatchField>? {
        val q = parsed.normalizedText
        if (q.length < 5) return null
        val maxAllowed = if (q.length <= 7) 1 else 2

        val p = item.product
        val tradeCandidates = listOf(p.nameEn, p.nameAr)
            .map { TextNormalizer.normalize(it) }
            .filter { it.length >= 4 }
        val ingCandidates = listOf(p.ingredientEn, p.ingredientAr)
            .map { TextNormalizer.normalize(it) }
            .filter { it.length >= 4 }

        val bestTradeDist = bestTokenDistance(q, tradeCandidates, maxAllowed)
        if (bestTradeDist != null) {
            return (300 - bestTradeDist * 40) to SearchMatchField.TRADE_NAME
        }
        val bestIngDist = bestTokenDistance(q, ingCandidates, maxAllowed)
        if (bestIngDist != null) {
            return (270 - bestIngDist * 40) to SearchMatchField.ACTIVE_INGREDIENT
        }
        return null
    }

    private fun bestTokenDistance(query: String, fields: List<String>, maxAllowed: Int): Int? {
        var best: Int? = null
        for (field in fields) {
            val candidates = buildList {
                add(field)
                field.split(' ').filter { it.length >= 4 }.forEach { add(it) }
            }
            for (cand in candidates) {
                if (abs(query.length - cand.length) > maxAllowed) continue
                val d = levenshtein(query, cand, maxAllowed)
                if (d <= maxAllowed && (best == null || d < best)) {
                    best = d
                }
            }
        }
        return best
    }

    /**
     * Early-exit bounded Levenshtein distance (fast & zero heavy allocation on large catalogs).
     */
    internal fun levenshtein(a: String, b: String, maxDistance: Int): Int {
        if (a == b) return 0
        val n = a.length
        val m = b.length
        if (abs(n - m) > maxDistance) return maxDistance + 1

        var prev = IntArray(m + 1) { it }
        var curr = IntArray(m + 1)

        for (i in 1..n) {
            curr[0] = i
            var rowMin = curr[0]
            val ai = a[i - 1]
            for (j in 1..m) {
                val cost = if (ai == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(prev[j] + 1, curr[j - 1] + 1),
                    prev[j - 1] + cost
                )
                if (curr[j] < rowMin) rowMin = curr[j]
            }
            if (rowMin > maxDistance) return maxDistance + 1
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[m]
    }
}
