package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ActiveIngredientEntity
import com.example.data.local.IngredientAliasEntity
import com.example.data.local.NahbalDatabase
import com.example.data.local.ProductEntity
import com.example.data.local.ProductFormDraft
import com.example.data.local.ProductIngredientEntity
import com.example.data.local.ProductListItem
import com.example.data.local.ReferenceDataSeed
import com.example.data.local.SupplierEntity
import com.example.data.repository.NahbalRepository
import com.example.data.repository.RepoResult
import com.example.media.MediaStorageManager
import com.example.search.AdvancedSearchFilter
import com.example.search.DosageFormFilterOption
import com.example.search.OriginFilterOption
import com.example.search.PharmaceuticalSearchEngine
import com.example.search.SearchMatchField
import com.example.search.StrengthMatchKind
import com.example.search.StrengthParser
import com.example.util.DateUtils
import com.example.util.TextNormalizer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SmartSearchEngineTests {

    private lateinit var context: Context
    private lateinit var db: NahbalDatabase
    private lateinit var repository: NahbalRepository

    private var supNoor = 0L
    private var supModern = 0L
    private var supShifa = 0L

    private var dfInjectionId = 0L
    private var dfSyrupId = 0L
    private var dfTabletId = 0L

    private val today = DateUtils.todayEpochDay()

    @Before
    fun setUp() {
        runBlocking {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, NahbalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        ReferenceDataSeed.ensureSeeded(context, db)
        repository = NahbalRepository(context, db, MediaStorageManager(context))

        val forms = db.referenceDao().observeDosageForms().first()
        dfInjectionId = forms.firstOrNull {
            it.nameEn.contains("Injection", ignoreCase = true) || it.nameAr.contains("حقن")
        }?.id ?: 0L
        dfSyrupId = forms.firstOrNull {
            it.nameEn.contains("Syrup", ignoreCase = true) || it.nameAr.contains("شراب")
        }?.id ?: 0L
        dfTabletId = forms.firstOrNull {
            it.nameEn.contains("Tablet", ignoreCase = true) || it.nameAr.contains("أقراص")
        }?.id ?: 0L

        supNoor = db.supplierDao().insertSupplier(
            SupplierEntity(
                name = "شركة النور الدوائية",
                normalizedName = TextNormalizer.normalize("شركة النور الدوائية"),
                phone = "770100100"
            )
        )
        supModern = db.supplierDao().insertSupplier(
            SupplierEntity(
                name = "الشركة الحديثة للأدوية",
                normalizedName = TextNormalizer.normalize("الشركة الحديثة للأدوية"),
                phone = "770200200"
            )
        )
        supShifa = db.supplierDao().insertSupplier(
            SupplierEntity(
                name = "شركة الشفاء",
                normalizedName = TextNormalizer.normalize("شركة الشفاء"),
                phone = "770300300"
            )
        )

        // Ceftriaxone variants across suppliers, strengths, and origins
        insertProduct(
            supplierId = supNoor,
            nameAr = "سيفترياكسون النور",
            nameEn = "Ceftriaxone",
            strengthVal = 1.0,
            strengthUnit = "g",
            ingAr = "سيفترياكسون",
            ingEn = "Ceftriaxone",
            dfId = dfInjectionId,
            dfAr = "حقن",
            dfEn = "Injection",
            price = 1200.0,
            origin = "الهند",
            manufacturer = "Cipla Pharma"
        )
        insertProduct(
            supplierId = supModern,
            nameAr = "روسيفين",
            nameEn = "Rocephin",
            strengthVal = 1000.0,
            strengthUnit = "mg",
            ingAr = "سيفترياكسون",
            ingEn = "Ceftriaxone",
            dfId = dfInjectionId,
            dfAr = "حقن",
            dfEn = "Injection",
            price = 1050.0,
            origin = "India", // English spelling to verify bilingual deduplication
            manufacturer = "Sun Pharma"
        )
        insertProduct(
            supplierId = supShifa,
            nameAr = "سيفترياكسون 500",
            nameEn = "Ceftriaxone",
            strengthVal = 500.0,
            strengthUnit = "mg",
            ingAr = "سيفترياكسون",
            ingEn = "Ceftriaxone",
            dfId = dfInjectionId,
            dfAr = "حقن",
            dfEn = "Injection",
            price = 750.0,
            origin = "ألمانيا",
            manufacturer = "Bayer"
        )
        insertProduct(
            supplierId = supNoor,
            nameAr = "سيفترياكسون 2 جرام",
            nameEn = "Ceftriaxone",
            strengthVal = 2.0,
            strengthUnit = "g",
            ingAr = "سيفترياكسون",
            ingEn = "Ceftriaxone",
            dfId = dfInjectionId,
            dfAr = "حقن",
            dfEn = "Injection",
            price = 2100.0,
            origin = "الهند",
            manufacturer = "Cipla Pharma"
        )
        // Cefixime syrup (India)
        insertProduct(
            supplierId = supModern,
            nameAr = "سوبراكس شراب",
            nameEn = "Suprax",
            strengthVal = 100.0,
            strengthUnit = "mg/5ml",
            ingAr = "سيفيكسيم",
            ingEn = "Cefixime",
            dfId = dfSyrupId,
            dfAr = "شراب",
            dfEn = "Syrup",
            price = 1800.0,
            origin = "الهند",
            manufacturer = "Lupin"
        )
        // Paracetamol tablet (Egypt)
        insertProduct(
            supplierId = supShifa,
            nameAr = "بنادول",
            nameEn = "Panadol",
            strengthVal = 500.0,
            strengthUnit = "mg",
            ingAr = "باراسيتامول",
            ingEn = "Paracetamol",
            dfId = dfTabletId,
            dfAr = "أقراص",
            dfEn = "Tablet",
            price = 350.0,
            origin = "مصر",
            manufacturer = "GSK Egypt"
        )
        // Special / compound unit items for non-conversion safety
        insertProduct(
            supplierId = supNoor,
            nameAr = "أموكسيسيلين معلق",
            nameEn = "Amoxicillin Suspension",
            strengthVal = 250.0,
            strengthUnit = "mg/5ml",
            ingAr = "أموكسيسيلين",
            ingEn = "Amoxicillin",
            dfId = dfSyrupId,
            dfAr = "شراب",
            dfEn = "Syrup",
            price = 900.0,
            origin = "الأردن",
            manufacturer = "Hikma"
        )
        insertProduct(
            supplierId = supShifa,
            nameAr = "فيتامين د3",
            nameEn = "Vitamin D3",
            strengthVal = 5000.0,
            strengthUnit = "IU",
            ingAr = "كوليكالسيفيرول",
            ingEn = "Cholecalciferol",
            dfId = dfTabletId,
            dfAr = "أقراص",
            dfEn = "Tablet",
            price = 1500.0,
            origin = "تركيا",
            manufacturer = "Abdi Ibrahim"
        )
        // Medicine whose NAME mentions "حقن" misleadingly while its linked DB dosage form is Tablet
        insertProduct(
            supplierId = supModern,
            nameAr = "اختبار دواء حقن بالاسم",
            nameEn = "FakeInjTest",
            strengthVal = 100.0,
            strengthUnit = "mg",
            ingAr = "مادة اختبار",
            ingEn = "TestIng",
            dfId = dfTabletId,
            dfAr = "أقراص",
            dfEn = "Tablet",
            price = 200.0,
            origin = "مصر",
            manufacturer = "DemoMfg"
        )
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun insertProduct(
        supplierId: Long,
        nameAr: String,
        nameEn: String,
        strengthVal: Double,
        strengthUnit: String,
        ingAr: String,
        ingEn: String,
        dfId: Long,
        dfAr: String,
        dfEn: String,
        price: Double,
        origin: String,
        manufacturer: String
    ): Long {
        val searchIdx = TextNormalizer.buildProductSearchIndex(
            nameAr = nameAr,
            nameEn = nameEn,
            ingredientAr = ingAr,
            ingredientEn = ingEn,
            strengthValue = strengthVal,
            strengthUnit = strengthUnit,
            supplierName = "",
            manufacturer = manufacturer
        )
        return db.productDao().insertProduct(
            ProductEntity(
                supplierId = supplierId,
                nameAr = nameAr,
                nameEn = nameEn,
                normalizedSearch = searchIdx,
                strengthValue = strengthVal,
                strengthUnit = strengthUnit,
                ingredientAr = ingAr,
                ingredientEn = ingEn,
                quantity = 10.0,
                dosageFormId = dfId.takeIf { it > 0L },
                dosageFormAr = dfAr,
                dosageFormEn = dfEn,
                price = price,
                currencyCode = "YER",
                expiryDateEpochDay = today + 180,
                manufacturer = manufacturer,
                countryOfOrigin = origin
            )
        )
    }

    @Test
    fun englishAndArabicTradeAndIngredientSearch_matchAccurately() = runBlocking {
        // 1. English trade name (case-insensitive)
        val resEn = repository.observeSmartSearchResults(AdvancedSearchFilter(query = "CEFTRIAXONE")).first()
        assertEquals(4, resEn.totalMatches)
        assertEquals(3, resEn.totalSuppliers)

        // 2. Arabic trade name
        val resAr = repository.observeSmartSearchResults(AdvancedSearchFilter(query = "سيفترياكسون")).first()
        assertEquals(4, resAr.totalMatches)

        // 3. Active ingredient matches different trade name ("Rocephin" via Ceftriaxone ingredient)
        val rocephinMatch = resEn.rankedItems.firstOrNull { it.item.product.nameEn == "Rocephin" }
        assertNotNull(rocephinMatch)
        assertEquals(SearchMatchField.ACTIVE_INGREDIENT, rocephinMatch!!.matchedField)

        // 4. Arabic active ingredient ("سيفيكسيم" finds "سوبراكس شراب")
        val cefiximeRes = repository.observeSmartSearchResults(AdvancedSearchFilter(query = "سيفيكسيم")).first()
        assertEquals(1, cefiximeRes.totalMatches)
        assertEquals("Suprax", cefiximeRes.rankedItems.first().item.product.nameEn)
        assertEquals(SearchMatchField.ACTIVE_INGREDIENT, cefiximeRes.rankedItems.first().matchedField)
    }

    @Test
    fun partialMissingSpacesAndArabicUnits_matchProperly() = runBlocking {
        // Partial drug name
        val partial = repository.observeSmartSearchResults(AdvancedSearchFilter(query = "ceftri")).first()
        assertEquals(4, partial.totalMatches)

        // Missing space between name and strength ("ceftriaxone1g")
        val noSpace = repository.observeSmartSearchResults(AdvancedSearchFilter(query = "ceftriaxone1g")).first()
        assertEquals(2, noSpace.totalMatches)
        assertTrue(noSpace.rankedItems.any { it.item.product.strengthValue == 1.0 && it.item.product.strengthUnit == "g" })
        assertTrue(noSpace.rankedItems.any { it.item.product.strengthValue == 1000.0 && it.item.product.strengthUnit == "mg" })

        // Arabic unit ("سيفترياكسون 1 جرام")
        val arUnit = repository.observeSmartSearchResults(AdvancedSearchFilter(query = "سيفترياكسون 1 جرام")).first()
        assertEquals(2, arUnit.totalMatches)

        // Arabic digits + Arabic mg unit ("سيفترياكسون ١٠٠٠ ملغ")
        val arDigits = repository.observeSmartSearchResults(AdvancedSearchFilter(query = "سيفترياكسون ١٠٠٠ ملغ")).first()
        assertEquals(2, arDigits.totalMatches)
        // Exact unit (1000 mg) ranked ahead of equivalent unit (1 g)
        assertEquals(StrengthMatchKind.EXACT_SAME_UNIT, arDigits.rankedItems.first().strengthMatch)
        assertEquals(StrengthMatchKind.EQUIVALENT_UNIT, arDigits.rankedItems.last().strengthMatch)
    }

    @Test
    fun strictStrengthMatching_excludesMismatchesAndRanksExactFirst() = runBlocking {
        val oneGram = repository.observeSmartSearchResults(AdvancedSearchFilter(query = "Ceftriaxone 1g")).first()
        assertEquals(2, oneGram.totalMatches)
        assertEquals(StrengthMatchKind.EXACT_SAME_UNIT, oneGram.rankedItems[0].strengthMatch)
        assertEquals(StrengthMatchKind.EQUIVALENT_UNIT, oneGram.rankedItems[1].strengthMatch)
        assertTrue(oneGram.rankedItems.none { it.item.product.strengthValue == 500.0 })
        assertTrue(oneGram.rankedItems.none { it.item.product.strengthValue == 2.0 })

        // No strength -> returns all 4 strengths
        val allStrengths = repository.observeSmartSearchResults(AdvancedSearchFilter(query = "Ceftriaxone")).first()
        assertEquals(4, allStrengths.totalMatches)
    }

    @Test
    fun compoundAndSpecialUnits_areNeverCrossConverted() {
        val mg250 = StrengthParser.parseFromQuery("250mg").strengthSpec
        assertEquals(StrengthMatchKind.MISMATCH, StrengthParser.compareStrength(mg250, 250.0, "mg/5ml"))

        val mg5000 = StrengthParser.parseFromQuery("5000mg").strengthSpec
        assertEquals(StrengthMatchKind.MISMATCH, StrengthParser.compareStrength(mg5000, 5000.0, "IU"))

        val spec250Compound = StrengthParser.parseFromQuery("250mg/5ml").strengthSpec
        assertEquals(StrengthMatchKind.EXACT_SAME_UNIT, StrengthParser.compareStrength(spec250Compound, 250.0, "mg/5ml"))
        assertEquals(StrengthMatchKind.MISMATCH, StrengthParser.compareStrength(spec250Compound, 250.0, "mg"))

        val oneLiter = StrengthParser.parseFromQuery("1L").strengthSpec
        assertEquals(StrengthMatchKind.EQUIVALENT_UNIT, StrengthParser.compareStrength(oneLiter, 1000.0, "ml"))
    }

    @Test
    fun conservativeFuzzyMatching_findsCloseTyposAndRejectsNoiseAndStrengthMismatch() = runBlocking {
        // Close typo (missing internal 'i' -> NOT a prefix/substring, distance = 1)
        val typo = repository.observeSmartSearchResults(AdvancedSearchFilter(query = "ceftraxone")).first()
        assertTrue(typo.totalMatches >= 1)
        assertTrue(typo.rankedItems.all { it.isFuzzy })

        // Typo WITH mismatched strength (3g doesn't exist) -> must still return empty
        val typoBadStrength = repository.observeSmartSearchResults(AdvancedSearchFilter(query = "ceftraxone 3g")).first()
        assertTrue(typoBadStrength.isEmpty)

        // Distant unrelated gibberish -> must return empty
        val junk = repository.observeSmartSearchResults(AdvancedSearchFilter(query = "zzzzxxxxq")).first()
        assertTrue(junk.isEmpty)
    }

    @Test
    fun dynamicOriginAndDosageFormFilters_deduplicateAndExcludeUnregisteredCountries() = runBlocking {
        val origins = repository.observeAvailableOriginFilters().first()
        // India appears ONCE even though stored as both "الهند" and "India"
        val indiaEntries = origins.filter { it.nameEn == "India" }
        assertEquals(1, indiaEntries.size)
        assertEquals(4, indiaEntries.first().productCount)
        // Countries with zero products (e.g., Japan / France) MUST NOT appear
        assertTrue(origins.none { it.nameEn == "Japan" })
        assertTrue(origins.none { it.nameEn == "France" })

        val forms = repository.observeAvailableDosageFormFilters().first()
        assertTrue(forms.any { it.dosageFormId == dfInjectionId && it.productCount == 4 })
        assertTrue(forms.any { it.dosageFormId == dfSyrupId && it.productCount == 2 })
    }

    @Test
    fun originDosageAndCombinedFilters_workIndependentlyAndSimultaneously() = runBlocking {
        val indiaOpt = OriginFilterOption("الهند", "India", "🇮🇳", 4)
        val injOpt = DosageFormFilterOption(dfInjectionId, "حقن", "Injection", 4)
        val syrupOpt = DosageFormFilterOption(dfSyrupId, "شراب", "Syrup", 2)

        // Origin only (matches both "الهند" and "India")
        val byOrigin = repository.observeSmartSearchResults(
            AdvancedSearchFilter(originCountry = indiaOpt)
        ).first()
        assertEquals(4, byOrigin.totalMatches)

        // Dosage form only (MUST NOT include FakeInjTest which is linked to Tablet)
        val byForm = repository.observeSmartSearchResults(
            AdvancedSearchFilter(dosageForm = injOpt)
        ).first()
        assertEquals(4, byForm.totalMatches)
        assertTrue(byForm.rankedItems.none { it.item.product.nameEn == "FakeInjTest" })

        // Origin + Dosage Form
        val originAndForm = repository.observeSmartSearchResults(
            AdvancedSearchFilter(originCountry = indiaOpt, dosageForm = injOpt)
        ).first()
        assertEquals(3, originAndForm.totalMatches) // 1g Noor, 1000mg Modern (India), 2g Noor

        // All 3 combined: الهند + حقن + Ceftriaxone 1g
        val allThree = repository.observeSmartSearchResults(
            AdvancedSearchFilter(query = "Ceftriaxone 1g", originCountry = indiaOpt, dosageForm = injOpt)
        ).first()
        assertEquals(2, allThree.totalMatches)
        assertEquals(2, allThree.totalSuppliers)
        val prices = allThree.supplierGroups.map { it.matches.first().item.product.price }.toSet()
        assertEquals(setOf(1200.0, 1050.0), prices)

        // All 3 combined: الهند + شراب + سيفيكسيم
        val syrupThree = repository.observeSmartSearchResults(
            AdvancedSearchFilter(query = "سيفيكسيم", originCountry = indiaOpt, dosageForm = syrupOpt)
        ).first()
        assertEquals(1, syrupThree.totalMatches)
        assertEquals("Suprax", syrupThree.rankedItems.first().item.product.nameEn)
    }

    @Test
    fun manufacturerSearchAndAliasMatching_workEndToEnd() = runBlocking {
        // Save a new product with manufacturer via repository
        val draft = ProductFormDraft(
            supplierId = supShifa,
            nameAr = "أموكسيكلار",
            nameEn = "Amoxiclar",
            strengthValueText = "625",
            strengthUnit = "mg",
            ingredientAr = "أموكسيسيلين",
            ingredientEn = "Amoxicillin",
            quantityText = "20",
            dosageFormId = dfTabletId,
            dosageFormAr = "أقراص",
            dosageFormEn = "Tablet",
            priceText = "1600",
            currencyCode = "YER",
            expiryDateEpochDay = today + 240,
            manufacturer = "Sandoz International",
            countryOfOrigin = "سويسرا"
        )
        val saveResult = repository.saveProduct(draft)
        assertTrue(saveResult is RepoResult.Success)
        val savedId = (saveResult as RepoResult.Success).data

        val reloaded = repository.loadDraftForEdit(savedId)
        assertNotNull(reloaded)
        assertEquals("Sandoz International", reloaded!!.manufacturer)

        val byMfr = repository.observeSmartSearchResults(AdvancedSearchFilter(query = "Sandoz")).first()
        assertEquals(1, byMfr.totalMatches)
        assertEquals(SearchMatchField.MANUFACTURER, byMfr.rankedItems.first().matchedField)

        // Alias search via ingredient_aliases table linked via product_ingredients junction
        val panadolId = repository.observeSmartSearchResults(AdvancedSearchFilter(query = "Panadol"))
            .first().rankedItems.first().item.product.id
        val ingId = db.activeIngredientDao().findByNormalizedEn("paracetamol")?.id
            ?: db.activeIngredientDao().insertOne(
                ActiveIngredientEntity(
                    nameAr = "باراسيتامول",
                    nameEn = "Paracetamol",
                    normalizedEn = "paracetamol",
                    normalizedAr = TextNormalizer.normalize("باراسيتامول")
                )
            )
        db.productDao().insertProductIngredients(
            listOf(ProductIngredientEntity(productId = panadolId, ingredientId = ingId, displayOrder = 0))
        )
        db.activeIngredientDao().insertAliases(
            listOf(
                IngredientAliasEntity(
                    ingredientId = ingId,
                    aliasText = "اسيتامينوفين",
                    normalizedAlias = TextNormalizer.normalize("اسيتامينوفين"),
                    language = "ar"
                )
            )
        )
        val byAlias = repository.observeSmartSearchResults(AdvancedSearchFilter(query = "اسيتامينوفين")).first()
        assertTrue(byAlias.rankedItems.any { it.item.product.nameEn == "Panadol" })
    }

    @Test
    fun migration3To4_preservesExistingDataAndCreatesSearchIndices() {
        val dbFile = File(context.cacheDir, "migration_3_4_test.db")
        if (dbFile.exists()) dbFile.delete()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE products (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                supplier_id INTEGER NOT NULL,
                                name_ar TEXT NOT NULL,
                                name_en TEXT NOT NULL,
                                normalized_search TEXT NOT NULL,
                                strength_value REAL,
                                strength_unit TEXT,
                                ingredient_ar TEXT NOT NULL DEFAULT '',
                                ingredient_en TEXT NOT NULL DEFAULT '',
                                dosage_form_id INTEGER,
                                dosage_form_ar TEXT NOT NULL DEFAULT '',
                                dosage_form_en TEXT NOT NULL DEFAULT '',
                                country_of_origin TEXT NOT NULL DEFAULT ''
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            "INSERT INTO products (id, supplier_id, name_ar, name_en, normalized_search, strength_value, strength_unit, ingredient_ar, ingredient_en, dosage_form_ar, country_of_origin) " +
                                "VALUES (10, 1, 'سيفترياكسون', 'Ceftriaxone', 'سيفترياكسون ceftriaxone', 1.0, 'g', 'سيفترياكسون', 'Ceftriaxone', 'حقن', 'الهند')"
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        try {
            val sdb = helper.writableDatabase
            NahbalDatabase.MIGRATION_3_4.migrate(sdb)

            // Verify existing row survived with empty default manufacturer
            sdb.query("SELECT name_en, country_of_origin, manufacturer FROM products WHERE id = 10").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Ceftriaxone", c.getString(0))
                assertEquals("الهند", c.getString(1))
                assertEquals("", c.getString(2))
            }

            // Verify all 5 new indices were created
            val indices = mutableSetOf<String>()
            sdb.query("PRAGMA index_list('products')").use { c ->
                while (c.moveToNext()) {
                    indices += c.getString(c.getColumnIndexOrThrow("name"))
                }
            }
            assertTrue("index_products_dosage_form_ar" in indices)
            assertTrue("index_products_country_of_origin" in indices)
            assertTrue("index_products_ingredient_ar" in indices)
            assertTrue("index_products_ingredient_en" in indices)
            assertTrue("index_products_strength_value" in indices)
        } finally {
            helper.close()
            dbFile.delete()
        }
    }

    @Test
    fun largeCatalog2000Products_searchesAccuratelyAndQuickly() {
        val catalog = ArrayList<ProductListItem>(2000)
        val origins = listOf("الهند", "India", "ألمانيا", "مصر", "تركيا", "الأردن")
        for (i in 0 until 2000) {
            val supplierId = (i % 20).toLong() + 1L
            val isTarget = i % 200 == 0 // 10 target products across 10 suppliers
            val origin = if (isTarget) (if (i % 400 == 0) "الهند" else "India") else origins[i % origins.size]
            val strengthVal = when {
                isTarget -> if (i % 400 == 0) 1.0 else 1000.0
                i % 3 == 0 -> 500.0
                else -> 2.0
            }
            val strengthUnit = when {
                isTarget -> if (i % 400 == 0) "g" else "mg"
                i % 3 == 0 -> "mg"
                else -> "g"
            }
            val nameEn = if (isTarget) "Ceftriaxone" else "DrugItem $i"
            val ingEn = if (isTarget) "Ceftriaxone" else "Ingredient$i"
            val dfId = if (isTarget || i % 2 == 0) 1L else 2L
            val dfAr = if (dfId == 1L) "حقن" else "أقراص"
            val dfEn = if (dfId == 1L) "Injection" else "Tablet"
            catalog += ProductListItem(
                product = ProductEntity(
                    id = i.toLong() + 1L,
                    supplierId = supplierId,
                    nameAr = if (isTarget) "سيفترياكسون" else "دواء $i",
                    nameEn = nameEn,
                    normalizedSearch = "$nameEn $ingEn $strengthVal $strengthUnit".lowercase(),
                    strengthValue = strengthVal,
                    strengthUnit = strengthUnit,
                    ingredientAr = if (isTarget) "سيفترياكسون" else "مادة $i",
                    ingredientEn = ingEn,
                    dosageFormId = dfId,
                    dosageFormAr = dfAr,
                    dosageFormEn = dfEn,
                    price = 900.0 + (i % 100),
                    currencyCode = "YER",
                    manufacturer = "Mfr ${i % 15}",
                    countryOfOrigin = origin
                ),
                supplierName = "مورد رقم $supplierId",
                supplierPhone = "770000$supplierId",
                currencyFlag = ""
            )
        }

        val startMs = System.currentTimeMillis()
        val result = PharmaceuticalSearchEngine.search(
            candidates = catalog,
            filter = AdvancedSearchFilter(
                query = "ceftriaxone 1g",
                originCountry = OriginFilterOption("الهند", "India", "🇮🇳", 10),
                dosageForm = DosageFormFilterOption(1L, "حقن", "Injection", 1000)
            )
        )
        val elapsedMs = System.currentTimeMillis() - startMs

        assertEquals(10, result.totalMatches)
        assertFalse(result.supplierGroups.isEmpty())
        assertTrue("Search took too long: ${elapsedMs}ms", elapsedMs < 2000L)
    }
}
