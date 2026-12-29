package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.contacts.ContactPhoneEntry
import com.example.contacts.ContactsHelper
import com.example.data.local.ExpiryAlertSettingsEntity
import com.example.data.local.NahbalDatabase
import com.example.data.local.ProductEntity
import com.example.data.local.ProductListItem
import com.example.data.local.ReferenceDataSeed
import com.example.data.repository.NahbalRepository
import com.example.data.repository.RepoResult
import com.example.export.MultiProductExcelExporter
import com.example.export.MultiProductPdfExporter
import com.example.export.MultiProductShareGrouping
import com.example.export.MultiProductShareHelper
import com.example.export.ProductExcelExporter
import com.example.export.ProductPdfExporter
import com.example.export.ProductShareHelper
import com.example.export.ShareExportConfig
import com.example.media.MediaStorageManager
import com.example.util.DateUtils
import com.example.util.TextNormalizer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UserRequestEnhancementsTests {

    private lateinit var context: Context
    private lateinit var db: NahbalDatabase
    private lateinit var mediaStorage: MediaStorageManager
    private lateinit var repository: NahbalRepository
    private val settings = ExpiryAlertSettingsEntity()

    @Before
    fun setUp() {
        runBlocking {
            context = ApplicationProvider.getApplicationContext()
            db = Room.inMemoryDatabaseBuilder(context, NahbalDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            ReferenceDataSeed.ensureSeeded(context, db)
            mediaStorage = MediaStorageManager(context)
            repository = NahbalRepository(context, db, mediaStorage)
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun contactsHelper_cleansPhoneNumbersAndFiltersAccurately() {
        val raw = "\u200E\u2066+٩٦٧ (٧٧١) - ٢٣٤-٥٦٧\u200F"
        assertEquals("+967 771 234 567", ContactsHelper.cleanPhoneNumber(raw))
        assertEquals("+967771234567", ContactsHelper.digitsKey(raw))

        val persian = "۰۷۷۹۸۷۶۵۴۳"
        assertEquals("0779876543", ContactsHelper.cleanPhoneNumber(persian))

        val contacts = listOf(
            ContactPhoneEntry(
                id = "1",
                displayName = "أحمد النور",
                phoneNumber = "+967771111222",
                searchableDigits = "967771111222",
                typeLabelAr = "جوال",
                normalizedName = TextNormalizer.normalize("أحمد النور")
            ),
            ContactPhoneEntry(
                id = "2",
                displayName = "شركة الشفاء - المبيعات",
                phoneNumber = "733444555",
                searchableDigits = "733444555",
                typeLabelAr = "عمل",
                normalizedName = TextNormalizer.normalize("شركة الشفاء - المبيعات")
            )
        )

        // Arabic normalization (hamza-less)
        val byName = ContactsHelper.filterContacts(contacts, "احمد")
        assertEquals(1, byName.size)
        assertEquals("+967771111222", byName.first().phoneNumber)

        // Digit search with Arabic-Indic digits
        val byDigits = ContactsHelper.filterContacts(contacts, "٧٣٣٤٤٤")
        assertEquals(1, byDigits.size)
        assertEquals("733444555", byDigits.first().phoneNumber)
    }

    @Test
    fun dateUtils_quickThreeBoxEntryValidatesStrictlyAndRoundTrips() {
        val aprilFirst2027 = DateUtils.tryParseEpochDay("1", "4", "2027")
        assertNotNull(aprilFirst2027)
        assertEquals("01/04/2027", DateUtils.formatFullDate(aprilFirst2027))

        val parts = DateUtils.epochDayToParts(aprilFirst2027!!)
        assertEquals(1, parts.day)
        assertEquals(4, parts.monthOneBased)
        assertEquals(2027, parts.year)

        // Arabic digits
        val fromArabic = DateUtils.tryParseEpochDay("١", "٤", "٢٠٢٧")
        assertEquals(aprilFirst2027, fromArabic)

        // Leap year handling
        assertNotNull(DateUtils.tryParseEpochDay("29", "2", "2028"))
        assertNull(DateUtils.tryParseEpochDay("29", "2", "2027"))

        // Invalid calendar dates and incomplete years rejected
        assertNull(DateUtils.tryParseEpochDay("31", "4", "2027"))
        assertNull(DateUtils.tryParseEpochDay("1", "13", "2027"))
        assertNull(DateUtils.tryParseEpochDay("0", "4", "2027"))
        assertNull(DateUtils.tryParseEpochDay("1", "4", "27"))
        assertNull(DateUtils.tryParseEpochDay("", "4", "2027"))
    }

    @Test
    fun migration4To5_preservesExistingDataAndAddsNewColumns() {
        val dbFile = File(context.cacheDir, "migration_4_5_test.db")
        if (dbFile.exists()) dbFile.delete()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(4) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE suppliers (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                name TEXT NOT NULL,
                                normalized_name TEXT NOT NULL,
                                phone TEXT NOT NULL DEFAULT ''
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE share_lists (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                name TEXT NOT NULL,
                                show_totals INTEGER NOT NULL DEFAULT 1
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE share_templates (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                name TEXT NOT NULL,
                                show_totals INTEGER NOT NULL DEFAULT 1
                            )
                            """.trimIndent()
                        )
                        db.execSQL("INSERT INTO suppliers (id, name, normalized_name, phone) VALUES (1, 'شركة النور', 'شركة النور', '770123456')")
                        db.execSQL("INSERT INTO share_lists (id, name, show_totals) VALUES (5, 'قائمة أبريل', 1)")
                        db.execSQL("INSERT INTO share_templates (id, name, show_totals) VALUES (9, 'قالب افتراضي', 1)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        try {
            val sdb = helper.writableDatabase
            NahbalDatabase.MIGRATION_4_5.migrate(sdb)

            sdb.query("SELECT name, phone, manager_phone, sales_phone FROM suppliers WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("شركة النور", c.getString(0))
                assertEquals("770123456", c.getString(1))
                assertEquals("", c.getString(2))
                assertEquals("", c.getString(3))
            }
            sdb.query("SELECT name, include_supplier_info FROM share_lists WHERE id = 5").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("قائمة أبريل", c.getString(0))
                assertEquals(1, c.getInt(1))
            }
            sdb.query("SELECT name, include_supplier_info FROM share_templates WHERE id = 9").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("قالب افتراضي", c.getString(0))
                assertEquals(1, c.getInt(1))
            }
        } finally {
            helper.close()
            dbFile.delete()
        }
    }

    @Test
    fun saveSupplier_persistsCleanedMainManagerAndSalesPhonesAndProjectsToProducts() = runBlocking {
        val result = repository.saveSupplier(
            name = "شركة النور الدوائية",
            phone = "\u200E+٩٦٧ 770-100-100",
            managerPhone = "٧٧١ ١١١ ٢٢٢",
            salesPhone = "733-222-333"
        )
        assertTrue(result is RepoResult.Success)
        val supplierId = (result as RepoResult.Success).data

        val saved = db.supplierDao().getSupplierById(supplierId)
        assertNotNull(saved)
        assertEquals("+967 770 100 100", saved!!.phone)
        assertEquals("771 111 222", saved.managerPhone)
        assertEquals("733 222 333", saved.salesPhone)

        db.productDao().insertProduct(
            ProductEntity(
                supplierId = supplierId,
                nameAr = "أموكسيسيلين",
                nameEn = "Amoxicillin",
                normalizedSearch = "اموكسيسيلين amoxicillin",
                strengthValue = 500.0,
                strengthUnit = "mg",
                quantity = 5.0,
                price = 1200.0,
                currencyCode = "YER",
                expiryDateEpochDay = DateUtils.tryParseEpochDay("1", "4", "2027")
            )
        )

        val listItems = db.productDao().observeProducts(supplierId = null, query = "").first()
        assertEquals(1, listItems.size)
        val item = listItems.first()
        assertEquals("+967 770 100 100", item.supplierPhone)
        assertEquals("771 111 222", item.supplierManagerPhone)
        assertEquals("733 222 333", item.supplierSalesPhone)
    }

    @Test
    fun optionalSupplierInfo_controlsSmsMultiTextExcelAndPdfExports() = runBlocking {
        val supplierName = "شركة الدواء المتميزة"
        val mainPhone = "770555111"
        val managerPhone = "771555222"
        val salesPhone = "733555333"

        val item = ProductListItem(
            product = ProductEntity(
                id = 101L,
                supplierId = 1L,
                nameAr = "سيفترياكسون",
                nameEn = "Ceftriaxone",
                normalizedSearch = "سيفترياكسون ceftriaxone",
                strengthValue = 1.0,
                strengthUnit = "g",
                ingredientAr = "سيفترياكسون",
                ingredientEn = "Ceftriaxone",
                dosageFormAr = "حقن",
                dosageFormEn = "Injection",
                quantity = 10.0,
                price = 1500.0,
                currencyCode = "YER",
                expiryDateEpochDay = DateUtils.tryParseEpochDay("1", "4", "2027"),
                countryOfOrigin = "الهند"
            ),
            supplierName = supplierName,
            supplierPhone = mainPhone,
            supplierManagerPhone = managerPhone,
            supplierSalesPhone = salesPhone
        )

        // 1. Single-product SMS
        val smsWith = ProductShareHelper.buildSmsBody(item, settings, includeSupplierInfo = true)
        assertTrue(smsWith.contains(supplierName))
        assertTrue(smsWith.contains(mainPhone))
        assertTrue(smsWith.contains(managerPhone))
        assertTrue(smsWith.contains(salesPhone))

        val smsWithout = ProductShareHelper.buildSmsBody(item, settings, includeSupplierInfo = false)
        assertFalse(smsWithout.contains(supplierName))
        assertFalse(smsWithout.contains(mainPhone))
        assertFalse(smsWithout.contains(managerPhone))
        assertFalse(smsWithout.contains(salesPhone))

        // 2. Multi-product formatted text
        val bundleWith = MultiProductShareGrouping.groupBySupplier(
            listOf(item),
            ShareExportConfig(includeSupplierInfo = true, groupBySupplier = true)
        )
        val textWith = MultiProductShareHelper.buildFormattedText(bundleWith, settings)
        assertTrue(textWith.contains(supplierName))
        assertTrue(textWith.contains(managerPhone))
        assertTrue(textWith.contains(salesPhone))

        val bundleWithout = MultiProductShareGrouping.groupBySupplier(
            listOf(item),
            ShareExportConfig(includeSupplierInfo = false, groupBySupplier = true)
        )
        val textWithout = MultiProductShareHelper.buildFormattedText(bundleWithout, settings)
        assertFalse(textWithout.contains(supplierName))
        assertFalse(textWithout.contains(mainPhone))
        assertFalse(textWithout.contains(managerPhone))
        assertFalse(textWithout.contains(salesPhone))
        assertFalse(textWithout.contains("عدد الموردين"))

        // 3. Single-product Excel XML
        val excelWith = ProductExcelExporter.exportProductExcel(context, item, settings, mediaStorage, includeSupplierInfo = true)
        val excelWithXml = readAllZipXml(excelWith)
        assertTrue(excelWithXml.contains(supplierName))
        assertTrue(excelWithXml.contains(managerPhone))
        assertTrue(excelWithXml.contains(salesPhone))

        val excelWithout = ProductExcelExporter.exportProductExcel(context, item, settings, mediaStorage, includeSupplierInfo = false)
        val excelWithoutXml = readAllZipXml(excelWithout)
        assertFalse(excelWithoutXml.contains(supplierName))
        assertFalse(excelWithoutXml.contains(mainPhone))
        assertFalse(excelWithoutXml.contains(managerPhone))
        assertFalse(excelWithoutXml.contains(salesPhone))

        // 4. Multi-product Excel XML
        val multiExcelWith = MultiProductExcelExporter.exportBundleExcel(context, bundleWith, settings, mediaStorage)
        val multiXmlWith = readAllZipXml(multiExcelWith)
        assertTrue(multiXmlWith.contains(supplierName))
        assertTrue(multiXmlWith.contains(managerPhone))
        assertTrue(multiXmlWith.contains(salesPhone))

        val multiExcelWithout = MultiProductExcelExporter.exportBundleExcel(context, bundleWithout, settings, mediaStorage)
        val multiXmlWithout = readAllZipXml(multiExcelWithout)
        assertFalse(multiXmlWithout.contains(supplierName))
        assertFalse(multiXmlWithout.contains(mainPhone))
        assertFalse(multiXmlWithout.contains(managerPhone))
        assertFalse(multiXmlWithout.contains(salesPhone))

        // 5. PDF exporters (Robolectric lacks native Skia PdfDocument)
        listOf<suspend () -> File>(
            { ProductPdfExporter.exportProductPdf(context, item, settings, mediaStorage, includeSupplierInfo = true) },
            { ProductPdfExporter.exportProductPdf(context, item, settings, mediaStorage, includeSupplierInfo = false) },
            { MultiProductPdfExporter.exportBundlePdf(context, bundleWith, settings, mediaStorage) },
            { MultiProductPdfExporter.exportBundlePdf(context, bundleWithout, settings, mediaStorage) }
        ).forEach { export ->
            try {
                val pdf = export()
                assertTrue(pdf.exists() && pdf.length() > 0L)
            } catch (e: IllegalStateException) {
                val isRobolectricPdfStub =
                    android.os.Build.FINGERPRINT.equals("robolectric", ignoreCase = true) &&
                        e.message?.contains("document is closed") == true
                if (!isRobolectricPdfStub) throw e
            }
        }

        // 6. ShareExportConfig entity mapper preserves includeSupplierInfo = false
        val tplEntity = ShareExportConfig(includeSupplierInfo = false).toTemplateEntity("بدون مورد")
        assertFalse(tplEntity.includeSupplierInfo)
        assertFalse(ShareExportConfig.fromTemplate(tplEntity).includeSupplierInfo)

        val listEntity = ShareExportConfig(includeSupplierInfo = false).toShareListEntity(id = 2L, name = "قائمة بدون مورد")
        assertFalse(listEntity.includeSupplierInfo)
        assertFalse(ShareExportConfig.fromShareList(listEntity, emptyList()).includeSupplierInfo)
    }

    private fun readAllZipXml(file: File): String = ZipFile(file).use { zip ->
        val sb = StringBuilder()
        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val entry = entries.nextElement()
            if (entry.name.endsWith(".xml")) {
                zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { reader ->
                    sb.append(reader.readText()).append('\n')
                }
            }
        }
        sb.toString()
    }
}
