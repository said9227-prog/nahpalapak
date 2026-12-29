package com.example

import android.content.Context
import android.content.Intent
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ExpiryAlertSettingsEntity
import com.example.data.local.NahbalDatabase
import com.example.data.local.ProductEntity
import com.example.data.local.ReferenceDataSeed
import com.example.data.local.SupplierEntity
import com.example.data.repository.NahbalRepository
import com.example.export.MultiProductExcelExporter
import com.example.export.MultiProductPdfExporter
import com.example.export.MultiProductShareGrouping
import com.example.export.MultiProductShareHelper
import com.example.media.MediaStorageManager
import com.example.util.DateUtils
import com.example.util.TextNormalizer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.FileInputStream
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MultiProductShareTests {

    private lateinit var context: Context
    private lateinit var db: NahbalDatabase
    private lateinit var repository: NahbalRepository
    private lateinit var mediaStorage: MediaStorageManager

    private var supNoorId = 0L
    private var supModernId = 0L
    private var supShifaId = 0L

    private var pCeftriaxone = 0L
    private var pParacetamol = 0L
    private var pAmoxicillin = 0L
    private var pCefixime = 0L
    private var pOmeprazole = 0L

    private val settings = ExpiryAlertSettingsEntity()

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, NahbalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        ReferenceDataSeed.ensureSeeded(context, db)
        mediaStorage = MediaStorageManager(context)
        repository = NahbalRepository(context, db, mediaStorage)

        // Seed 3 suppliers matching the exact example scenario
        supNoorId = db.supplierDao().insertSupplier(
            SupplierEntity(name = "شركة النور", normalizedName = TextNormalizer.normalize("شركة النور"), phone = "770111222")
        )
        supModernId = db.supplierDao().insertSupplier(
            SupplierEntity(name = "شركة الأدوية الحديثة", normalizedName = TextNormalizer.normalize("شركة الأدوية الحديثة"), phone = "770333444")
        )
        supShifaId = db.supplierDao().insertSupplier(
            SupplierEntity(name = "شركة الشفاء", normalizedName = TextNormalizer.normalize("شركة الشفاء"), phone = "770555666")
        )

        pCeftriaxone = insertSampleProduct(supNoorId, "سيفترياكسون", "Ceftriaxone", 1.0, "g", "سيفترياكسون", "Ceftriaxone", 120.0, "حقن", 1200.0, "YER", "شركة النور", 2027, 9, 20)
        pParacetamol = insertSampleProduct(supNoorId, "باراسيتامول", "Paracetamol", 500.0, "mg", "باراسيتامول", "Paracetamol", 300.0, "أقراص", 250.0, "YER", "شركة النور", 2028, 0, 15)
        pAmoxicillin = insertSampleProduct(supModernId, "أموكسيسيلين", "Amoxicillin", 500.0, "mg", "أموكسيسيلين", "Amoxicillin", 200.0, "كبسولات", 450.0, "SAR", "شركة الأدوية الحديثة", 2027, 5, 10)
        pCefixime = insertSampleProduct(supModernId, "سيفيكسيم", "Cefixime", 200.0, "mg", "سيفيكسيم", "Cefixime", 90.0, "أقراص", 900.0, "YER", "شركة الأدوية الحديثة", 2027, 7, 1)
        pOmeprazole = insertSampleProduct(supShifaId, "أوميبرازول", "Omeprazole", 20.0, "mg", "أوميبرازول", "Omeprazole", 150.0, "كبسولات", 600.0, "USD", "شركة الشفاء", 2027, 11, 31)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun insertSampleProduct(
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
        expYear: Int,
        expMonthZeroBased: Int,
        expDay: Int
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
                expiryDateEpochDay = DateUtils.toEpochDay(expYear, expMonthZeroBased, expDay),
                countryOfOrigin = "الهند"
            )
        )
    }

    @Test
    fun singleProductShareContainsFullDetailsAndSupplier() = runBlocking {
        val items = repository.getProductsByIds(listOf(pCeftriaxone))
        val bundle = MultiProductShareGrouping.groupBySupplier(items)
        assertEquals(1, bundle.totalProducts)
        assertEquals(1, bundle.totalSuppliers)
        assertTrue(bundle.isSingleSupplier)

        val text = MultiProductShareHelper.buildFormattedText(bundle, settings)
        assertTrue(text.contains("المورد: شركة النور"))
        assertTrue(text.contains("سيفترياكسون"))
        assertTrue(text.contains("Ceftriaxone"))
        assertTrue(text.contains("1 g"))
        assertTrue(text.contains("120"))
        assertTrue(text.contains("1,200 YER"))
        assertTrue(text.contains("20/10/2027"))
    }

    @Test
    fun singleSupplierMultipleProductsShowsSupplierHeaderOnce() = runBlocking {
        val items = repository.getProductsByIds(listOf(pCeftriaxone, pParacetamol))
        val bundle = MultiProductShareGrouping.groupBySupplier(items)
        assertEquals(2, bundle.totalProducts)
        assertEquals(1, bundle.totalSuppliers)
        assertTrue(bundle.isSingleSupplier)

        val text = MultiProductShareHelper.buildFormattedText(bundle, settings)
        assertTrue(text.contains("المورد: شركة النور"))
        assertTrue(text.contains("عدد الأصناف: 2"))
        // Must NOT switch into multi-supplier numbered group headers
        assertFalse(text.contains("المورد (1):"))
        assertTrue(text.contains("Ceftriaxone"))
        assertTrue(text.contains("Paracetamol"))
    }

    @Test
    fun threeSuppliersGroupSeparatelyWithExactAttributionAndNoDuplicates() = runBlocking {
        // Deliberately pass duplicate IDs across mixed order
        val items = repository.getProductsByIds(
            listOf(pOmeprazole, pCeftriaxone, pAmoxicillin, pCeftriaxone, pParacetamol, pCefixime, pOmeprazole)
        )
        val bundle = MultiProductShareGrouping.groupBySupplier(items)

        assertEquals(5, bundle.totalProducts)
        assertEquals(3, bundle.totalSuppliers)
        assertFalse(bundle.isSingleSupplier)

        val noorGroup = bundle.groups.first { it.supplierId == supNoorId }
        val modernGroup = bundle.groups.first { it.supplierId == supModernId }
        val shifaGroup = bundle.groups.first { it.supplierId == supShifaId }

        assertEquals(setOf(pCeftriaxone, pParacetamol), noorGroup.items.map { it.product.id }.toSet())
        assertEquals(setOf(pAmoxicillin, pCefixime), modernGroup.items.map { it.product.id }.toSet())
        assertEquals(setOf(pOmeprazole), shifaGroup.items.map { it.product.id }.toSet())

        val text = MultiProductShareHelper.buildFormattedText(bundle, settings)
        assertTrue(text.contains("عدد الأصناف: 5 • عدد الموردين: 3"))
        assertTrue(text.contains("شركة النور (2 صنف)"))
        assertTrue(text.contains("شركة الأدوية الحديثة (2 صنف)"))
        assertTrue(text.contains("شركة الشفاء (1 صنف)"))
    }

    @Test
    fun removeOneItemAndClearAllPreserveCorrectStateAndNeverModifyDatabase() = runBlocking {
        val selected = linkedSetOf(pCeftriaxone, pParacetamol, pAmoxicillin)
        // Remove one item
        selected.remove(pParacetamol)
        val afterRemove = MultiProductShareGrouping.groupBySupplier(repository.getProductsByIds(selected))
        assertEquals(2, afterRemove.totalProducts)
        assertEquals(2, afterRemove.totalSuppliers)

        // Clear all
        selected.clear()
        val afterClear = MultiProductShareGrouping.groupBySupplier(repository.getProductsByIds(selected))
        assertTrue(afterClear.isEmpty)

        // Database must still contain all 5 original items intact
        val dbAll = repository.observeProducts(null, "").first()
        assertEquals(5, dbAll.size)
    }

    @Test
    fun liveSupplierRenameReflectsImmediatelyInSearchAndShareBundle() = runBlocking {
        val old = db.supplierDao().getSupplierById(supNoorId)!!
        db.supplierDao().updateSupplier(
            old.copy(name = "شركة النور المحدثة", normalizedName = TextNormalizer.normalize("شركة النور المحدثة"))
        )

        // Search by new live supplier name must find both Noor products
        val found = repository.observeProducts(null, "المحدثة").first()
        assertEquals(2, found.size)

        // Fresh fetch for share bundle must show updated real DB supplier name
        val bundle = MultiProductShareGrouping.groupBySupplier(repository.getProductsByIds(listOf(pCeftriaxone, pOmeprazole)))
        assertEquals("شركة النور المحدثة", bundle.groups.first { it.supplierId == supNoorId }.supplierName)
        val text = MultiProductShareHelper.buildFormattedText(bundle, settings)
        assertTrue(text.contains("شركة النور المحدثة"))
        assertFalse(text.contains("شركة النور ("))
    }

    @Test
    fun excelExportSupportsSingleAndMultiSupplierRtlWorkbooks() = runBlocking {
        // Single supplier Excel
        val singleBundle = MultiProductShareGrouping.groupBySupplier(repository.getProductsByIds(listOf(pCeftriaxone, pParacetamol)))
        val singleXlsx = MultiProductExcelExporter.exportBundleExcel(context, singleBundle, settings, mediaStorage)
        assertTrue(singleXlsx.exists() && singleXlsx.length() > 1000L)
        val singleSheetXml = readSheet1Xml(singleXlsx)
        assertTrue(singleSheetXml.contains("rightToLeft=\"1\""))
        assertTrue(singleSheetXml.contains("شركة النور"))
        assertFalse(singleSheetXml.contains("المورد 1:"))

        // Multi supplier (3 suppliers) Excel
        val multiBundle = MultiProductShareGrouping.groupBySupplier(
            repository.getProductsByIds(listOf(pCeftriaxone, pParacetamol, pAmoxicillin, pCefixime, pOmeprazole))
        )
        val multiXlsx = MultiProductExcelExporter.exportBundleExcel(context, multiBundle, settings, mediaStorage)
        assertTrue(multiXlsx.exists() && multiXlsx.length() > 1000L)
        val multiSheetXml = readSheet1Xml(multiXlsx)
        assertTrue(multiSheetXml.contains("rightToLeft=\"1\""))
        assertTrue(multiSheetXml.contains("شركة النور"))
        assertTrue(multiSheetXml.contains("شركة الأدوية الحديثة"))
        assertTrue(multiSheetXml.contains("شركة الشفاء"))
        assertTrue(multiSheetXml.contains("المورد 1:"))
        assertTrue(multiSheetXml.contains("المورد 2:"))
        assertTrue(multiSheetXml.contains("المورد 3:"))
        // Explicit Supplier column present in multi-supplier sheet
        assertTrue(multiSheetXml.contains(">المورد<"))
    }

    @Test
    fun pdfExportAndShareIntentsWorkWithoutDataLoss() = runBlocking {
        val bundle = MultiProductShareGrouping.groupBySupplier(
            repository.getProductsByIds(listOf(pCeftriaxone, pAmoxicillin, pOmeprazole))
        )
        val text = MultiProductShareHelper.buildFormattedText(bundle, settings)

        // Plain text Sharesheet intent
        val chooserIntent = MultiProductShareHelper.buildPlainTextShareIntent(text)
        assertEquals(Intent.ACTION_CHOOSER, chooserIntent.action)
        val innerSend = chooserIntent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        assertEquals("text/plain", innerSend?.type)
        assertEquals(text, innerSend?.getStringExtra(Intent.EXTRA_TEXT))

        // WhatsApp intent
        val waIntent = MultiProductShareHelper.buildWhatsAppTextIntent(text)
        assertEquals("com.whatsapp", waIntent.`package`)
        assertEquals(Intent.ACTION_SEND, waIntent.action)
        assertEquals(text, waIntent.getStringExtra(Intent.EXTRA_TEXT))

        // PDF export (Robolectric lacks native Skia PdfDocument)
        try {
            val pdfFile = MultiProductPdfExporter.exportBundlePdf(context, bundle, settings, mediaStorage)
            assertTrue(pdfFile.exists() && pdfFile.length() > 500L)
            val header = ByteArray(4)
            FileInputStream(pdfFile).use { it.read(header) }
            assertEquals("%PDF", String(header, Charsets.US_ASCII))
        } catch (e: IllegalStateException) {
            val isRobolectricPdfStub =
                android.os.Build.FINGERPRINT.equals("robolectric", ignoreCase = true) &&
                    e.message?.contains("document is closed") == true
            if (!isRobolectricPdfStub) throw e
        }

        // Verify zero mutation or deletion in Room DB
        val dbAfter = repository.observeProducts(null, "").first()
        assertEquals(5, dbAfter.size)
        assertTrue(dbAfter.any { it.product.id == pCeftriaxone && it.product.supplierId == supNoorId })
        assertTrue(dbAfter.any { it.product.id == pAmoxicillin && it.product.supplierId == supModernId })
        assertTrue(dbAfter.any { it.product.id == pOmeprazole && it.product.supplierId == supShifaId })
    }

    private fun readSheet1Xml(xlsxFile: java.io.File): String {
        ZipFile(xlsxFile).use { zip ->
            val entry = zip.getEntry("xl/worksheets/sheet1.xml")
            return zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).readText()
        }
    }
}
