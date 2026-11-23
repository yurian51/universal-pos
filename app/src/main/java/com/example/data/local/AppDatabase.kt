package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        Product::class,
        CachedProductEntity::class,
        CachedCustomerEntity::class,
        OfflineSaleQueueEntity::class,
        ParkedCartEntity::class,
        OutboxEventEntity::class,
        SimulationScenarioEntity::class,
        BillableServiceEntity::class
    ],
    version = 10,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun productDao(): ProductDao
    abstract fun productCacheDao(): ProductCacheDao
    abstract fun customerCacheDao(): CustomerCacheDao
    abstract fun offlineSaleQueueDao(): OfflineSaleQueueDao
    abstract fun parkedCartDao(): ParkedCartDao
    abstract fun outboxEventDao(): OutboxEventDao
    abstract fun eventDao(): EventDao
    abstract fun simulationScenarioDao(): SimulationScenarioDao
    abstract fun billableServiceDao(): BillableServiceDao

    companion object {
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE billable_services ADD COLUMN syncStatus TEXT NOT NULL DEFAULT 'PENDING'")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS billable_services (
                        id TEXT NOT NULL PRIMARY KEY,
                        businessId TEXT NOT NULL,
                        branchId TEXT NOT NULL,
                        name TEXT NOT NULL,
                        category TEXT NOT NULL,
                        unit TEXT NOT NULL,
                        sellingRateMinor INTEGER NOT NULL,
                        estimatedCostMinor INTEGER NOT NULL,
                        active INTEGER NOT NULL,
                        createdAtEpochMs INTEGER NOT NULL,
                        updatedAtEpochMs INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_billable_services_businessId_branchId_active ON billable_services (businessId, branchId, active)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_billable_services_businessId_name ON billable_services (businessId, name)")
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cached_products ADD COLUMN size TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE cached_products ADD COLUMN color TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE cached_products ADD COLUMN weightOrMeasure TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE cached_products ADD COLUMN warrantyMonths INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE offline_sale_queue ADD COLUMN transactionId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE offline_sale_queue ADD COLUMN terminalId TEXT NOT NULL DEFAULT 'POS-01'")
                db.execSQL("ALTER TABLE offline_sale_queue ADD COLUMN localSequence INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE offline_sale_queue ADD COLUMN payloadVersion INTEGER NOT NULL DEFAULT 2")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS outbox_events (
                        id TEXT NOT NULL PRIMARY KEY,
                        businessId TEXT NOT NULL,
                        branchId TEXT NOT NULL,
                        eventType TEXT NOT NULL,
                        correlationId TEXT NOT NULL,
                        payloadVersion INTEGER NOT NULL,
                        payloadJson TEXT NOT NULL,
                        status TEXT NOT NULL,
                        retryCount INTEGER NOT NULL,
                        lastError TEXT NOT NULL,
                        createdEpochMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS simulation_scenarios (
                        id TEXT NOT NULL PRIMARY KEY,
                        businessId TEXT NOT NULL,
                        name TEXT NOT NULL,
                        scenarioType TEXT NOT NULL,
                        parametersJson TEXT NOT NULL,
                        resultJson TEXT NOT NULL,
                        createdByUid TEXT NOT NULL,
                        createdEpochMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS products (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        price REAL NOT NULL,
                        barcode TEXT NOT NULL,
                        stock_quantity INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_products_barcode ON products (barcode)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE products ADD COLUMN sku TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE products ADD COLUMN min_stock_level INTEGER NOT NULL DEFAULT 5")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_products_sku ON products (sku)")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE offline_sale_queue " +
                        "ADD COLUMN requestFingerprint TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cached_products ADD COLUMN taxCalculationType TEXT NOT NULL DEFAULT 'PERCENTAGE'")
                db.execSQL("ALTER TABLE cached_products ADD COLUMN fixedTaxMinorPerUnit INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cached_products ADD COLUMN hsnCode TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE cached_products ADD COLUMN mrpMinor INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "universal_pos_offline.db"
                ).addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10)
                    .build().also { INSTANCE = it }
            }
        }
    }
}
