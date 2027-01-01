package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SupplierEntity::class,
        ActiveIngredientEntity::class,
        IngredientAliasEntity::class,
        DosageFormEntity::class,
        MeasurementUnitEntity::class,
        CurrencyEntity::class,
        ProductEntity::class,
        ProductIngredientEntity::class,
        ProductMediaEntity::class,
        ExpiryAlertSettingsEntity::class,
        ScheduledExpiryAlertEntity::class,
        NotificationHistoryEntity::class,
        ShareListEntity::class,
        ShareListItemEntity::class,
        ShareTemplateEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class NahbalDatabase : RoomDatabase() {
    abstract fun supplierDao(): SupplierDao
    abstract fun productDao(): ProductDao
    abstract fun activeIngredientDao(): ActiveIngredientDao
    abstract fun referenceDao(): ReferenceDao
    abstract fun alertDao(): AlertDao
    abstract fun shareListDao(): ShareListDao

    companion object {
        const val DATABASE_NAME = "nahbal_pharma.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE products ADD COLUMN country_of_origin TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `share_lists` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `report_title` TEXT NOT NULL DEFAULT '',
                        `general_notes` TEXT NOT NULL DEFAULT '',
                        `layout_mode` TEXT NOT NULL DEFAULT 'DETAILED',
                        `sort_order` TEXT NOT NULL DEFAULT 'SUPPLIER',
                        `group_by_supplier` INTEGER NOT NULL DEFAULT 1,
                        `show_strength` INTEGER NOT NULL DEFAULT 1,
                        `show_ingredient` INTEGER NOT NULL DEFAULT 1,
                        `show_dosage_form` INTEGER NOT NULL DEFAULT 1,
                        `show_quantity` INTEGER NOT NULL DEFAULT 1,
                        `show_price` INTEGER NOT NULL DEFAULT 1,
                        `show_expiry` INTEGER NOT NULL DEFAULT 1,
                        `show_origin` INTEGER NOT NULL DEFAULT 1,
                        `show_notes` INTEGER NOT NULL DEFAULT 1,
                        `show_totals` INTEGER NOT NULL DEFAULT 1,
                        `supplier_order_csv` TEXT NOT NULL DEFAULT '',
                        `created_at` INTEGER NOT NULL,
                        `updated_at` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_share_lists_updated_at` ON `share_lists` (`updated_at`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_share_lists_name` ON `share_lists` (`name`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `share_list_items` (
                        `list_id` INTEGER NOT NULL,
                        `product_id` INTEGER NOT NULL,
                        `display_order` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`list_id`, `product_id`),
                        FOREIGN KEY(`list_id`) REFERENCES `share_lists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`product_id`) REFERENCES `products`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_share_list_items_list_id` ON `share_list_items` (`list_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_share_list_items_product_id` ON `share_list_items` (`product_id`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `share_templates` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `default_title` TEXT NOT NULL DEFAULT '',
                        `default_notes` TEXT NOT NULL DEFAULT '',
                        `layout_mode` TEXT NOT NULL DEFAULT 'DETAILED',
                        `sort_order` TEXT NOT NULL DEFAULT 'SUPPLIER',
                        `group_by_supplier` INTEGER NOT NULL DEFAULT 1,
                        `show_strength` INTEGER NOT NULL DEFAULT 1,
                        `show_ingredient` INTEGER NOT NULL DEFAULT 1,
                        `show_dosage_form` INTEGER NOT NULL DEFAULT 1,
                        `show_quantity` INTEGER NOT NULL DEFAULT 1,
                        `show_price` INTEGER NOT NULL DEFAULT 1,
                        `show_expiry` INTEGER NOT NULL DEFAULT 1,
                        `show_origin` INTEGER NOT NULL DEFAULT 1,
                        `show_notes` INTEGER NOT NULL DEFAULT 1,
                        `show_totals` INTEGER NOT NULL DEFAULT 1,
                        `is_built_in` INTEGER NOT NULL DEFAULT 0,
                        `created_at` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_share_templates_name` ON `share_templates` (`name`)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE products ADD COLUMN manufacturer TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_products_dosage_form_ar` ON `products` (`dosage_form_ar`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_products_country_of_origin` ON `products` (`country_of_origin`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_products_ingredient_ar` ON `products` (`ingredient_ar`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_products_ingredient_en` ON `products` (`ingredient_en`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_products_strength_value` ON `products` (`strength_value`)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE suppliers ADD COLUMN manager_phone TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE suppliers ADD COLUMN sales_phone TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE share_lists ADD COLUMN include_supplier_info INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE share_templates ADD COLUMN include_supplier_info INTEGER NOT NULL DEFAULT 1")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE suppliers ADD COLUMN warehouse_phone TEXT NOT NULL DEFAULT ''")
            }
        }

        @Volatile
        private var INSTANCE: NahbalDatabase? = null

        fun getInstance(context: Context): NahbalDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NahbalDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
