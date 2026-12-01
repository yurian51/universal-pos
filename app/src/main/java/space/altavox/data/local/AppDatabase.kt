package space.altavox.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Single source of truth for the Room schema version; backups validate against it. */
const val APP_DATABASE_VERSION = 16

@Database(
    entities = [
        Product::class,
        CachedProductEntity::class,
        CachedCustomerEntity::class,
        OfflineSaleQueueEntity::class,
        OfflineExpenseQueueEntity::class,
        ParkedCartEntity::class,
        OutboxEventEntity::class,
        SimulationScenarioEntity::class,
        CsvDatasetEntity::class,
        ServiceOrderEntity::class,
        DocumentSequenceEntity::class
    ],
    version = APP_DATABASE_VERSION,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun productDao(): ProductDao
    abstract fun productCacheDao(): ProductCacheDao
    abstract fun customerCacheDao(): CustomerCacheDao
    abstract fun offlineSaleQueueDao(): OfflineSaleQueueDao
    abstract fun offlineExpenseQueueDao(): OfflineExpenseQueueDao
    abstract fun parkedCartDao(): ParkedCartDao
    abstract fun outboxEventDao(): OutboxEventDao
    abstract fun eventDao(): EventDao
    abstract fun simulationScenarioDao(): SimulationScenarioDao
    abstract fun csvDatasetDao(): CsvDatasetDao
    abstract fun serviceOrderDao(): ServiceOrderDao
    abstract fun documentSequenceDao(): DocumentSequenceDao

    companion object {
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
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS outbox_events (
                        id TEXT NOT NULL PRIMARY KEY, businessId TEXT NOT NULL, branchId TEXT NOT NULL,
                        eventType TEXT NOT NULL, correlationId TEXT NOT NULL, payloadVersion INTEGER NOT NULL,
                        payloadJson TEXT NOT NULL, status TEXT NOT NULL, retryCount INTEGER NOT NULL,
                        lastError TEXT NOT NULL, createdEpochMs INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS simulation_scenarios (
                        id TEXT NOT NULL PRIMARY KEY, businessId TEXT NOT NULL, name TEXT NOT NULL,
                        scenarioType TEXT NOT NULL, parametersJson TEXT NOT NULL, resultJson TEXT NOT NULL,
                        createdByUid TEXT NOT NULL, createdEpochMs INTEGER NOT NULL
                    )
                """.trimIndent())
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS products (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL, price REAL NOT NULL, barcode TEXT NOT NULL, stock_quantity INTEGER NOT NULL
                    )
                """.trimIndent())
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
                db.execSQL("ALTER TABLE offline_sale_queue ADD COLUMN requestFingerprint TEXT NOT NULL DEFAULT ''")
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

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cached_products ADD COLUMN itemType TEXT NOT NULL DEFAULT 'PRODUCT'")
                db.execSQL("ALTER TABLE cached_products ADD COLUMN description TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE cached_products ADD COLUMN secondaryUnit TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE cached_products ADD COLUMN unitConversionFactor INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE cached_products ADD COLUMN secondaryStockRemainder INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE cached_products ADD COLUMN openingStockQty INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE cached_products ADD COLUMN customFieldsJson TEXT NOT NULL DEFAULT '{}'")
                db.execSQL("ALTER TABLE offline_sale_queue ADD COLUMN invoicePrefix TEXT NOT NULL DEFAULT 'INV'")
                db.execSQL("ALTER TABLE offline_sale_queue ADD COLUMN taxEnabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE offline_sale_queue ADD COLUMN additionalChargeLabel TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE offline_sale_queue ADD COLUMN additionalChargeMinor INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE offline_sale_queue ADD COLUMN roundOffMinor INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE offline_sale_queue ADD COLUMN dueDateIso TEXT NOT NULL DEFAULT ''")
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS offline_expense_queue (
                        localId TEXT NOT NULL PRIMARY KEY, businessId TEXT NOT NULL, branchId TEXT NOT NULL,
                        expenseNumber TEXT NOT NULL, expenseDateIso TEXT NOT NULL, expenseTimeLabel TEXT NOT NULL,
                        firmName TEXT NOT NULL, title TEXT NOT NULL, category TEXT NOT NULL, taxEnabled INTEGER NOT NULL,
                        taxMinor INTEGER NOT NULL, amountMinor INTEGER NOT NULL, paymentMethod TEXT NOT NULL,
                        billedItemsJson TEXT NOT NULL, notes TEXT NOT NULL, recordedByUid TEXT NOT NULL,
                        syncStatus TEXT NOT NULL, retryCount INTEGER NOT NULL, lastError TEXT NOT NULL,
                        createdEpochMs INTEGER NOT NULL
                    )
                """.trimIndent())
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS bi_csv_datasets (businessId TEXT NOT NULL PRIMARY KEY, fileName TEXT NOT NULL, csvContent TEXT NOT NULL, rowCount INTEGER NOT NULL, importedEpochMs INTEGER NOT NULL)")
                db.execSQL("ALTER TABLE parked_carts ADD COLUMN cashierUid TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE parked_carts ADD COLUMN cashierName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE parked_carts ADD COLUMN taxEnabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE parked_carts ADD COLUMN additionalChargeLabel TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE parked_carts ADD COLUMN additionalChargeMinor INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE parked_carts ADD COLUMN roundOffStepMinor INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE parked_carts ADD COLUMN totalMinor INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE parked_carts ADD COLUMN itemCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE parked_carts ADD COLUMN stockReserved INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS service_orders (
                        id TEXT NOT NULL PRIMARY KEY,
                        businessId TEXT NOT NULL, branchId TEXT NOT NULL, orderNumber TEXT NOT NULL,
                        customerId TEXT NOT NULL, customerName TEXT NOT NULL, customerPhone TEXT NOT NULL,
                        serviceProductId TEXT NOT NULL, serviceName TEXT NOT NULL, serviceCategory TEXT NOT NULL,
                        quantity INTEGER NOT NULL, unit TEXT NOT NULL, paperSize TEXT NOT NULL, paperType TEXT NOT NULL,
                        printSides TEXT NOT NULL, colourMode TEXT NOT NULL, pageCount INTEGER NOT NULL,
                        copyCount INTEGER NOT NULL, finishingJson TEXT NOT NULL, eventDateIso TEXT NOT NULL,
                        dueDateIso TEXT NOT NULL, designNotes TEXT NOT NULL, customerInstructions TEXT NOT NULL,
                        quotedAmountMinor INTEGER NOT NULL, depositAmountMinor INTEGER NOT NULL,
                        balanceAmountMinor INTEGER NOT NULL, status TEXT NOT NULL, statusNote TEXT NOT NULL,
                        createdEpochMs INTEGER NOT NULL, updatedEpochMs INTEGER NOT NULL
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_service_orders_businessId_createdEpochMs ON service_orders (businessId, createdEpochMs)")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS document_sequences (
                        businessId TEXT NOT NULL, branchId TEXT NOT NULL, documentType TEXT NOT NULL,
                        financialYear TEXT NOT NULL, prefix TEXT NOT NULL, nextNumber INTEGER NOT NULL,
                        updatedEpochMs INTEGER NOT NULL,
                        PRIMARY KEY(businessId, branchId, documentType, financialYear)
                    )
                """.trimIndent())
            }
        }

        /** Adds covering indices for the hottest tenant/status lookups; purely additive and idempotent. */
        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_cached_products_businessId_isActive ON cached_products (businessId, isActive)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_cached_customers_businessId ON cached_customers (businessId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_offline_sale_queue_businessId_syncStatus ON offline_sale_queue (businessId, syncStatus)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_offline_sale_queue_businessId_idempotencyKey ON offline_sale_queue (businessId, idempotencyKey)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_offline_expense_queue_businessId_syncStatus ON offline_expense_queue (businessId, syncStatus)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_parked_carts_businessId_createdEpochMs ON parked_carts (businessId, createdEpochMs)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_outbox_events_businessId_status_createdEpochMs ON outbox_events (businessId, status, createdEpochMs)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_outbox_events_businessId_correlationId ON outbox_events (businessId, correlationId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_outbox_events_status_createdEpochMs ON outbox_events (status, createdEpochMs)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_simulation_scenarios_businessId_createdEpochMs ON simulation_scenarios (businessId, createdEpochMs)")
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val hasColumn = db.query("PRAGMA table_info(outbox_events)").use { cursor ->
                    var found = false
                    while (cursor.moveToNext()) {
                        if (cursor.getString(1) == "nextAttemptEpochMs") found = true
                    }
                    found
                }
                if (!hasColumn) {
                    db.execSQL("ALTER TABLE outbox_events ADD COLUMN nextAttemptEpochMs INTEGER NOT NULL DEFAULT 0")
                }
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE offline_sale_queue ADD COLUMN promoCode TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE offline_sale_queue ADD COLUMN discountSource TEXT NOT NULL DEFAULT 'NONE'")
            }
        }

        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE offline_sale_queue ADD COLUMN customerPhone TEXT NOT NULL DEFAULT ''")
            }
        }

        /** Ordered, contiguous chain of migrations; add new ones here when bumping [APP_DATABASE_VERSION]. */
        val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6,
            MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10,
            MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14,
            MIGRATION_14_15, MIGRATION_15_16
        )

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "universal_pos_offline.db"
                ).addMigrations(*ALL_MIGRATIONS).build().also { INSTANCE = it }
            }
        }
    }
}
