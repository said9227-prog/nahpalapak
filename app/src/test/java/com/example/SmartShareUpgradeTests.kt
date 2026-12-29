package com.example

import android.content.Context
import android.os.Build
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ExpiryAlertSettingsEntity
import com.example.data.local.NahbalDatabase
import com.example.data.local.ProductEntity
import com.example.data.local.ReferenceDataSeed
import com.example.data.local.SupplierEntity
import com.example.data.repository.NahbalRepository
import com.example.data.repository.RepoResult
import com.example.export.ExpiryWindowFilter
import com.example.export.MultiProductExcelExporter
import com.example.export.MultiProductPdfExporter
import com.example.export.MultiProductShareGrouping
import com.example.export.MultiProductShareHelper
import com.example.export.ShareExportConfig
import com.example.export.ShareLayoutMode
import com.example.export.ShareSortOption
import com.example.export.SmartSelectionFilter
import com.example.media.MediaStorageManager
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
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SmartShareUpgradeTests {

    private lateinit var context: Context
    private lateinit var db: NahbalDatabase
    private lateinit var repository: NahbalRepository
    private lateinit var mediaStorage: MediaStorageManager

    private var supA = 0L
    private var supB = 0L
    private var supC = 0L

    private var p1 = 0L // Ceftriaxone 1g (Noor) 1200 YER qty=10 exp=+20d
    private var p2 = 0L // Paracetamol 500mg (Noor) 250 YER qty=4 exp=-5d (expired)
    private var p3 = 0L // Ceftriaxone 1g (Modern) 950 YER qty=5 exp=+120d (cheaper duplicate!)
    private var p4 = 0L // Amoxicillin 500mg (Modern) 40 SAR qty=3 exp=+75d
    private var p5 = 0L // Omeprazole 20mg (Shifa) 15 USD qty=2 exp=+300d

    private val settings = ExpiryAlertSettingsEntity()
    private val today = DateUtils.todayEpochDay()

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, NahbalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        ReferenceDataSeed.ensureSeeded(context, db)
        mediaStorage = MediaStorageManager(context)
        repository = NahbalRepository(context, db, mediaStorage)

        supA = db.supplierDao().insertSupplier(
            SupplierEntity(name = "شركة النور", normalizedName = TextNormalizer.normalize("شركة النور"), phone = "770111222")
        )
        supB = db.supplierDao().insertSupplier(
            SupplierEntity(name = "شركة الحديثة", normalizedName = TextNormalizer.normalize("شركة الحديثة"), phone = "770333444")
        )
        supC = db.supplierDao().insertSupplier(
            SupplierEntity(name = "شركة الشفاء", normalizedName = TextNormalizer.normalize("شركة الشفاء"), phone = "770555666")
        )

        p1 = insertProduct(supA, "سيفترياكسون", "Ceftriaxone", 1.0, "g", "سيفترياكسون", "Ceftriaxone", 10.0, "حقن", 1200.0, "YER", "شركة النور", today + 20)
        p2 = insertProduct(supA, "باراسيتامول", "Paracetamol", 500.0, "mg", "باراسيتامول", "Paracetamol", 4.0, "أقراص", 250.0, "YER", "شركة النور", today - 5)
        p3 = insertProduct(supB, "سيفترياكسون برو", "Ceftriaxone Pro", 1.0, "g", "سيفترياكسون", "Ceftriaxone", 5.0, "حقن", 950.0, "YER", "شركة الحديثة", today + 120)
        p4 = insertProduct(supB, "أموكسيسيلين", "Amoxicillin", 500.0, "mg", "أموكسيسيلين", "Amoxicillin", 3.0, "كبسولات", 40.0, "SAR", "شركة الحديثة", today + 75)
        p5 = insertProduct(supC, "أوميبرازول", "Omeprazole", 20.0, "mg", "أوميبرازول", "Omeprazole", 2.0, "كبسولات", 15.0, "USD", "شركة الشفاء", today + 300)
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
        qty: Double,
        dosageAr: String,
        price: Double,
        currency: String,
        supplierName: String,
        expiryEpochDay: Long
    ): Long {
        return db.productDao().insertProduct(
            ProductEntity(
                supplierId = supplierId,
                nameAr = nameAr,
                nameEn = nameEn,
                normalizedSearch = TextNormalizer.buildProductSearchIndex(
                    nameAr, nameEn, ingAr, ingEn, strengthVal, strengthUnit, supplierName
                ),
                strengthValue = strengthVal,
                strengthUnit = strengthUnit,
                ingredientAr = ingAr,
                ingredientEn = ingEn,
                quantity = qty,
                dosageFormAr = dosageAr,
                price = price,
                currencyCode = currency,
                countryOfOrigin = "الأردن",
                notes = "ملاحظة تجريبية",
                expiryDateEpochDay = expiryEpochDay
            )
        )
    }

    @Test
    fun smartSelectionFilter_multiTermAndAttributesWorkAccurately() = runBlocking {
        val all = repository.observeProducts(null, "").first()

        // Multi-term search with Arabic comma and Latin comma
        val multi = SmartSelectionFilter.apply(
            all,
            SmartSelectionFilter(searchQuery = "باراسيتامول، omeprazole"),
            todayEpochDay = today
        )
        assertEquals(setOf(p2, p5), multi.map { it.product.id }.toSet())

        // Dosage form filter
        val caps = SmartSelectionFilter.apply(
            all,
            SmartSelectionFilter(dosageFormAr = "كبسولات"),
            todayEpochDay = today
        )
        assertEquals(setOf(p4, p5), caps.map { it.product.id }.toSet())

        // Expiry window filter
        val expiredOnly = SmartSelectionFilter.apply(
            all,
            SmartSelectionFilter(expiryWindow = ExpiryWindowFilter.EXPIRED_ONLY),
            todayEpochDay = today
        )
        assertEquals(listOf(p2), expiredOnly.map { it.product.id })

        val within30 = SmartSelectionFilter.apply(
            all,
            SmartSelectionFilter(expiryWindow = ExpiryWindowFilter.WITHIN_30),
            todayEpochDay = today
        )
        assertEquals(setOf(p1, p2), within30.map { it.product.id }.toSet())

        // Price range filter scoped to YER
        val yerRange = SmartSelectionFilter.apply(
            all,
            SmartSelectionFilter(minPriceText = "900", maxPriceText = "1300", priceCurrencyCode = "YER"),
            todayEpochDay = today
        )
        assertEquals(setOf(p1, p3), yerRange.map { it.product.id }.toSet())
    }

    @Test
    fun grouping_totalsSeparatedByCurrency_duplicateWarningsAndPriceComparison() = runBlocking {
        val items = repository.getProductsByIds(listOf(p1, p2, p3, p4, p5))
        val bundle = MultiProductShareGrouping.groupBySupplier(items, ShareExportConfig())

        // Grand totals must NEVER sum YER + SAR + USD together
        assertEquals(3, bundle.totalsByCurrency.size)
        val yerTotal = bundle.totalsByCurrency.first { it.currencyCode == "YER" }
        val sarTotal = bundle.totalsByCurrency.first { it.currencyCode == "SAR" }
        val usdTotal = bundle.totalsByCurrency.first { it.currencyCode == "USD" }

        // p1: 1200*10=12000, p2: 250*4=1000, p3: 950*5=4750 -> 17750 YER
        assertEquals(17750.0, yerTotal.totalValue, 0.001)
        assertEquals(3, yerTotal.itemCount)
        // p4: 40*3=120 SAR
        assertEquals(120.0, sarTotal.totalValue, 0.001)
        // p5: 15*2=30 USD
        assertEquals(30.0, usdTotal.totalValue, 0.001)

        // Per-supplier totals check
        val noorTotal = bundle.totalsBySupplier.first { it.supplierId == supA }
        assertEquals(13000.0, noorTotal.totalsByCurrency.first { it.currencyCode == "YER" }.totalValue, 0.001)

        // Duplicate warning & Cross-supplier price comparison for Ceftriaxone 1g
        assertTrue(bundle.duplicateWarnings.isNotEmpty())
        assertTrue(bundle.duplicateWarnings.any { d -> d.items.map { it.product.id }.containsAll(listOf(p1, p3)) })

        assertEquals(1, bundle.priceComparisons.size)
        val cmp = bundle.priceComparisons.first()
        val rangeYer = cmp.currencyRanges.first { it.currencyCode == "YER" }
        assertEquals("شركة الحديثة", rangeYer.cheapestSupplierName)
        assertEquals("شركة النور", rangeYer.highestSupplierName)
        assertEquals(950.0, rangeYer.minPrice, 0.001)
        assertEquals(1200.0, rangeYer.maxPrice, 0.001)
        assertEquals(250.0, rangeYer.difference, 0.001)
    }

    @Test
    fun shareConfig_sortingCustomOrderHiddenColumnsTitleAndNotes() = runBlocking {
        val items = repository.getProductsByIds(listOf(p1, p2, p3, p4, p5))
        val cfg = ShareExportConfig(
            reportTitle = "طلبية شهر ديسمبر",
            generalNotes = "يرجى تأكيد التوفر قبل الخميس",
            layoutMode = ShareLayoutMode.COMPACT,
            sortOption = ShareSortOption.PRICE_ASC,
            groupBySupplier = false,
            showIngredient = false,
            showPrice = false,
            showExpiry = false,
            showTotals = false,
            customSupplierOrder = listOf(supC, supB, supA)
        )
        val bundle = MultiProductShareGrouping.groupBySupplier(items, cfg)
        assertEquals(listOf(supC, supB, supA), bundle.groups.map { it.supplierId })
        assertEquals(p5, bundle.flatItems.first().product.id) // 15.0 is lowest numeric price

        val text = MultiProductShareHelper.buildFormattedText(bundle, settings)
        assertTrue(text.contains("طلبية شهر ديسمبر"))
        assertTrue(text.contains("يرجى تأكيد التوفر قبل الخميس"))
        assertFalse(text.contains("السعر:"))
        assertFalse(text.contains("انتهاء:"))
        assertFalse(text.contains("المادة العلمية:"))
        assertFalse(text.contains("الإجمالي الكلي حسب العملة:"))
        assertTrue(text.contains("شركة النور")) // supplier shown inline when flat
        assertTrue(text.contains("شركة الشفاء"))

        // Excel export honors custom title, notes, compact & hidden columns
        val xlsx = MultiProductExcelExporter.exportBundleExcel(context, bundle, settings, mediaStorage)
        assertTrue(xlsx.exists() && xlsx.length() > 0L)
        ZipFile(xlsx).use { zip ->
            val sheetXml = zip.getInputStream(zip.getEntry("xl/worksheets/sheet1.xml"))
                .bufferedReader(Charsets.UTF_8).readText()
            assertTrue(sheetXml.contains("rightToLeft=\"1\""))
            assertTrue(sheetXml.contains("طلبية شهر ديسمبر"))
            assertTrue(sheetXml.contains("يرجى تأكيد التوفر قبل الخميس"))
            assertFalse(sheetXml.contains("تاريخ الانتهاء"))
            assertFalse(sheetXml.contains("المادة العلمية"))
            assertFalse(sheetXml.contains("الإجمالي الكلي حسب العملة"))
        }

        // PDF export (guarded for Robolectric JVM stub)
        try {
            val pdf = MultiProductPdfExporter.exportBundlePdf(context, bundle, settings, mediaStorage)
            assertTrue(pdf.exists() && pdf.length() > 0L)
        } catch (e: IllegalStateException) {
            if (!(Build.FINGERPRINT.equals("robolectric", ignoreCase = true) && e.message?.contains("document is closed") == true)) {
                throw e
            }
        }
    }

    @Test
    fun savedShareListsAndTemplates_crudWithoutDeletingProducts() = runBlocking {
        // Seed built-in templates (idempotent)
        repository.ensureBuiltInShareTemplates()
        repository.ensureBuiltInShareTemplates()
        val builtIns = repository.observeShareTemplates().first()
        assertEquals(3, builtIns.size)
        assertTrue(builtIns.all { it.isBuiltIn })

        // Save custom template & delete only custom template
        val customTmpl = ShareExportConfig(
            reportTitle = "قالب عميل خاص",
            layoutMode = ShareLayoutMode.COMPACT,
            showQuantity = false
        ).toTemplateEntity("عميل جملة", isBuiltIn = false)
        val tmplId = (repository.saveCustomTemplate(customTmpl) as RepoResult.Success).data
        assertEquals(4, repository.observeShareTemplates().first().size)
        repository.deleteCustomTemplate(builtIns.first().id) // must NOT delete built-in
        assertEquals(4, repository.observeShareTemplates().first().size)
        repository.deleteCustomTemplate(tmplId)
        assertEquals(3, repository.observeShareTemplates().first().size)

        // Save a multi-supplier share list
        val cfg = ShareExportConfig(
            reportTitle = "طلبية الربع الأول",
            generalNotes = "توصيل صباحًا",
            layoutMode = ShareLayoutMode.DETAILED,
            sortOption = ShareSortOption.CUSTOM,
            customSupplierOrder = listOf(supB, supA)
        )
        val listId = (repository.saveShareList(cfg.toShareListEntity(0L, "طلبية مهمة"), listOf(p3, p1, p4)) as RepoResult.Success).data
        val metas = repository.observeShareListsWithMeta().first()
        assertEquals(1, metas.size)
        assertEquals(3, metas.first().itemCount)
        assertEquals(2, metas.first().supplierCount)

        // Load preserves exact item ordering
        val loaded = repository.loadShareListWithIds(listId)
        assertNotNull(loaded)
        assertEquals(listOf(p3, p1, p4), loaded!!.second)
        assertEquals("طلبية الربع الأول", loaded.first.reportTitle)

        // Duplicate & Rename
        val dupId = (repository.duplicateShareList(listId) as RepoResult.Success).data
        repository.renameShareList(dupId, "طلبية مهمة - معدلة")
        val renamed = repository.loadShareListWithIds(dupId)
        assertEquals("طلبية مهمة - معدلة", renamed!!.first.name)
        assertEquals(listOf(p3, p1, p4), renamed.second)

        // Deleting a share list must NOT delete underlying products
        repository.deleteShareList(listId)
        repository.deleteShareList(dupId)
        assertEquals(0, repository.observeShareListsWithMeta().first().size)
        assertEquals(5, repository.observeProducts(null, "").first().size)
    }
}
