package space.altavox.data.local

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import space.altavox.data.backup.DeviceBackupRestoreManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppDatabaseMigrationTest {

    @Test
    fun migrationChainIsContiguousAndEndsAtCurrentVersion() {
        val migrations = AppDatabase.ALL_MIGRATIONS.toList()
        migrations.zipWithNext().forEach { (previous, next) ->
            assertEquals("Gap after ${previous.startVersion}->${previous.endVersion}", previous.endVersion, next.startVersion)
        }
        migrations.forEach { assertEquals(it.startVersion + 1, it.endVersion) }
        assertEquals(APP_DATABASE_VERSION, migrations.last().endVersion)
    }

    @Test
    fun backupValidationTracksDatabaseVersion() {
        assertEquals(APP_DATABASE_VERSION, DeviceBackupRestoreManager.EXPECTED_SCHEMA_VERSION)
    }

    @Test
    fun migration11To12CreatesDocumentSequencesAndIsIdempotent() {
        withRawDatabase { db ->
            AppDatabase.MIGRATION_11_12.migrate(db)
            AppDatabase.MIGRATION_11_12.migrate(db)

            db.execSQL(
                "INSERT INTO document_sequences VALUES ('biz','br','SALE','2026-27','INV',1,0)"
            )
            val columns = db.query("PRAGMA table_info(document_sequences)").use { cursor ->
                buildList { while (cursor.moveToNext()) add(cursor.getString(1)) }
            }
            assertEquals(
                listOf("businessId", "branchId", "documentType", "financialYear", "prefix", "nextNumber", "updatedEpochMs"),
                columns
            )

            val duplicateRejected = runCatching {
                db.execSQL("INSERT INTO document_sequences VALUES ('biz','br','SALE','2026-27','INV',2,0)")
            }.isFailure
            assertTrue("Composite primary key must reject duplicate sequences", duplicateRejected)
        }
    }

    @Test
    fun migration12To13CreatesHotPathIndicesAndIsIdempotent() {
        withRawDatabase { db ->
            listOf(
                "cached_products (id TEXT PRIMARY KEY, businessId TEXT, isActive INTEGER)",
                "cached_customers (id TEXT PRIMARY KEY, businessId TEXT)",
                "offline_sale_queue (localId TEXT PRIMARY KEY, businessId TEXT, syncStatus TEXT, idempotencyKey TEXT)",
                "offline_expense_queue (localId TEXT PRIMARY KEY, businessId TEXT, syncStatus TEXT)",
                "parked_carts (localId TEXT PRIMARY KEY, businessId TEXT, createdEpochMs INTEGER)",
                "outbox_events (id TEXT PRIMARY KEY, businessId TEXT, status TEXT, correlationId TEXT, createdEpochMs INTEGER)",
                "simulation_scenarios (id TEXT PRIMARY KEY, businessId TEXT, createdEpochMs INTEGER)"
            ).forEach { db.execSQL("CREATE TABLE $it") }

            AppDatabase.MIGRATION_12_13.migrate(db)
            AppDatabase.MIGRATION_12_13.migrate(db)

            val indices = db.query("SELECT name FROM sqlite_master WHERE type='index' AND name LIKE 'index_%'").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            assertTrue(indices.contains("index_outbox_events_businessId_status_createdEpochMs"))
            assertTrue(indices.contains("index_offline_sale_queue_businessId_syncStatus"))
            assertEquals(10, indices.size)
        }
    }

    @Test
    fun migration13To14AddsNextAttemptColumnKeepingExistingRowsAndIsIdempotent() {
        withRawDatabase { db ->
            db.execSQL("CREATE TABLE outbox_events (id TEXT PRIMARY KEY, businessId TEXT, status TEXT)")
            db.execSQL("INSERT INTO outbox_events VALUES ('e1','biz','QUEUED')")

            AppDatabase.MIGRATION_13_14.migrate(db)
            AppDatabase.MIGRATION_13_14.migrate(db)

            val nextAttempt = db.query("SELECT nextAttemptEpochMs FROM outbox_events WHERE id='e1'").use { cursor ->
                cursor.moveToFirst()
                cursor.getLong(0)
            }
            assertEquals("Existing events must be immediately due", 0L, nextAttempt)
        }
    }

    @Test
    fun backupsFromPreviousSchemaVersionRemainRestorable() {
        assertTrue(DeviceBackupRestoreManager.MIN_RESTORABLE_SCHEMA_VERSION <= 12)
    }

    @Test
    fun migration15To16AddsCustomerPhoneToQueuedSales() {
        withRawDatabase { db ->
            db.execSQL("CREATE TABLE offline_sale_queue (localId TEXT PRIMARY KEY NOT NULL, customerName TEXT NOT NULL)")
            db.execSQL("INSERT INTO offline_sale_queue (localId, customerName) VALUES ('q1', 'Walk-in')")

            AppDatabase.MIGRATION_15_16.migrate(db)

            val migratedPhone = db.query("SELECT customerPhone FROM offline_sale_queue WHERE localId='q1'").use { cursor ->
                cursor.moveToFirst()
                cursor.getString(0)
            }
            assertEquals("", migratedPhone)
        }
    }

    @Test
    fun migration10To11CreatesServiceOrdersWithIndex() {
        withRawDatabase { db ->
            AppDatabase.MIGRATION_10_11.migrate(db)
            val indexExists = db.query(
                "SELECT name FROM sqlite_master WHERE type='index' AND name='index_service_orders_businessId_createdEpochMs'"
            ).use { it.moveToFirst() }
            assertTrue(indexExists)
        }
    }

    @Test
    fun migration16To17CreatesProcessedPaymentCallbacksAndQueueIndices() {
        withRawDatabase { db ->
            db.execSQL("CREATE TABLE offline_sale_queue (localId TEXT PRIMARY KEY NOT NULL, businessId TEXT NOT NULL, createdEpochMs INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE offline_expense_queue (localId TEXT PRIMARY KEY NOT NULL, businessId TEXT NOT NULL, createdEpochMs INTEGER NOT NULL)")

            AppDatabase.MIGRATION_16_17.migrate(db)
            AppDatabase.MIGRATION_16_17.migrate(db)

            db.execSQL(
                "INSERT INTO processed_payment_callbacks VALUES ('orgA:MPESA:tx1:ik1','orgA','MPESA','tx1','ik1','pay1','CONFIRMED',1000)"
            )
            val duplicateBlocked = runCatching {
                db.execSQL(
                    "INSERT INTO processed_payment_callbacks VALUES ('orgA:MPESA:tx1:ik1-dup','orgA','MPESA','tx1','ik1','pay1','CONFIRMED',2000)"
                )
            }.isFailure
            assertTrue("Unique index must enforce callback idempotency", duplicateBlocked)

            val indices = db.query("SELECT name FROM sqlite_master WHERE type='index'").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            assertTrue(indices.contains("index_processed_payment_callbacks_org_provider_tx_idem"))
            assertTrue(indices.contains("index_offline_sale_queue_businessId_createdEpochMs"))
            assertTrue(indices.contains("index_offline_expense_queue_businessId_createdEpochMs"))
        }
    }

    @Test
    fun migration17To18CreatesPaperTablesAndIndices() {
        withRawDatabase { db ->
            AppDatabase.MIGRATION_17_18.migrate(db)
            AppDatabase.MIGRATION_17_18.migrate(db)

            val tables = db.query("SELECT name FROM sqlite_master WHERE type='table'").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            listOf(
                "paper_products",
                "paper_lots",
                "paper_movements",
                "paper_consumptions",
                "paper_allocations",
                "office_paper_usage",
                "paper_audit_logs",
                "paper_settings"
            ).forEach { expected ->
                assertTrue("Missing table $expected", tables.contains(expected))
            }

            val indices = db.query("SELECT name FROM sqlite_master WHERE type='index'").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            assertTrue(indices.contains("index_paper_consumptions_businessId_idempotencyKey"))
            assertTrue(indices.contains("index_paper_movements_businessId_lotId_idempotencyKey"))
            assertTrue(indices.contains("index_paper_lots_businessId_productId_status"))
        }
    }

    private fun withRawDatabase(block: (SupportSQLiteDatabase) -> Unit) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-test-${System.nanoTime()}.db"
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(name)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        try {
            block(helper.writableDatabase)
        } finally {
            helper.close()
            context.deleteDatabase(name)
        }
    }
}
