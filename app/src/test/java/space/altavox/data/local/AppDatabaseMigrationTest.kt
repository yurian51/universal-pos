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

    @Test
    fun migration19To20PreservesCachedProductsAndCreatesCatalogImageJobs() {
        withRawDatabase { db ->
            db.execSQL(
                "CREATE TABLE cached_products (" +
                    "id TEXT PRIMARY KEY NOT NULL, " +
                    "businessId TEXT NOT NULL, " +
                    "name TEXT NOT NULL, " +
                    "isActive INTEGER NOT NULL DEFAULT 1)"
            )
            db.execSQL("INSERT INTO cached_products (id, businessId, name, isActive) VALUES ('p1', 'biz1', 'A4 Ream', 1)")

            AppDatabase.MIGRATION_19_20.migrate(db)
            AppDatabase.MIGRATION_19_20.migrate(db)

            val cols = db.query("PRAGMA table_info(cached_products)").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(1)) }
            }
            assertTrue("imageUrl" in cols)
            assertTrue("imageStoragePath" in cols)
            assertTrue("imageStatus" in cols)
            assertTrue("imageUpdatedEpochMs" in cols)
            assertTrue("localStagedImagePath" in cols)

            val rowPreserved = db.query("SELECT name, imageStatus, imageUpdatedEpochMs FROM cached_products WHERE id='p1'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("A4 Ream", c.getString(0))
                assertEquals("", c.getString(1))
                assertEquals(0L, c.getLong(2))
                true
            }
            assertTrue(rowPreserved)

            val tables = db.query("SELECT name FROM sqlite_master WHERE type='table'").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            assertTrue("catalog_image_jobs" in tables)

            val indices = db.query("SELECT name FROM sqlite_master WHERE type='index'").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            assertTrue("index_catalog_image_jobs_businessId_status_nextAttemptEpochMs" in indices)
            assertTrue("index_catalog_image_jobs_businessId_productId_jobType" in indices)
        }
    }

    @Test
    fun migration20To21CreatesCachedStockTransfersTableAndIndex() {
        withRawDatabase { db ->
            AppDatabase.MIGRATION_20_21.migrate(db)
            AppDatabase.MIGRATION_20_21.migrate(db)

            val cols = db.query("PRAGMA table_info(cached_stock_transfers)").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(1)) }
            }
            listOf(
                "id",
                "businessId",
                "ownerId",
                "transferNumber",
                "sourceBranchId",
                "targetBranchId",
                "status",
                "itemsJson",
                "totalRequestedQty",
                "totalDispatchedQty",
                "totalReceivedQty",
                "syncStatus",
                "updatedEpochMs"
            ).forEach { expectedCol ->
                assertTrue("Missing column $expectedCol in cached_stock_transfers", expectedCol in cols)
            }

            db.execSQL(
                """
                INSERT INTO cached_stock_transfers VALUES (
                    'tr_1','biz1','owner1','TRF-2026-0001-123','br1','Main Branch','',
                    'br2','West Branch','','REQUESTED','[]',10,0,0,'Restock','','',
                    'u1','Alice','','','','','','','','',1000,0,0,'QUEUED',1000
                )
                """.trimIndent()
            )

            val duplicatePkRejected = runCatching {
                db.execSQL(
                    """
                    INSERT INTO cached_stock_transfers VALUES (
                        'tr_1','biz1','owner1','TRF-2026-0002-123','br1','Main Branch','',
                        'br2','West Branch','','REQUESTED','[]',5,0,0,'Dup','','',
                        'u1','Alice','','','','','','','','',2000,0,0,'QUEUED',2000
                    )
                    """.trimIndent()
                )
            }.isFailure
            assertTrue("Primary key must reject duplicate transfer ID", duplicatePkRejected)

            val indexExists = db.query(
                "SELECT name FROM sqlite_master WHERE type='index' AND name='index_cached_stock_transfers_businessId_status_requestedEpochMs'"
            ).use { it.moveToFirst() }
            assertTrue("Missing index_cached_stock_transfers_businessId_status_requestedEpochMs", indexExists)
        }
    }

    @Test
    fun migration21To22AddsCustomerCreditColumnsAndDebtTables() {
        withRawDatabase { db ->
            db.execSQL(
                "CREATE TABLE cached_customers (" +
                    "id TEXT PRIMARY KEY NOT NULL, " +
                    "businessId TEXT NOT NULL, " +
                    "name TEXT NOT NULL, " +
                    "phone TEXT NOT NULL)"
            )
            db.execSQL("INSERT INTO cached_customers VALUES ('c1', 'biz1', 'John Mwangi', '0712345678')")

            AppDatabase.MIGRATION_21_22.migrate(db)
            AppDatabase.MIGRATION_21_22.migrate(db)

            val cols = db.query("PRAGMA table_info(cached_customers)").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(1)) }
            }
            listOf(
                "normalizedPhone", "secondaryPhone", "customerType", "creditEligible",
                "totalPaymentsMinor", "lastPaymentEpochMs", "lastPurchaseEpochMs",
                "preferredContactMethod", "status", "recoveryStage"
            ).forEach { expected ->
                assertTrue("Missing column $expected in cached_customers", expected in cols)
            }

            val rowCheck = db.query(
                "SELECT name, customerType, creditEligible, status, recoveryStage FROM cached_customers WHERE id='c1'"
            ).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("John Mwangi", c.getString(0))
                assertEquals("RETAIL", c.getString(1))
                assertEquals(1, c.getInt(2))
                assertEquals("ACTIVE", c.getString(3))
                assertEquals("ON_TIME", c.getString(4))
                true
            }
            assertTrue(rowCheck)

            val tables = db.query("SELECT name FROM sqlite_master WHERE type='table'").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            listOf(
                "debt_reminders",
                "promises_to_pay",
                "debt_follow_ups",
                "offline_debt_payment_queue"
            ).forEach { expected ->
                assertTrue("Missing table $expected", expected in tables)
            }
        }
    }

    @Test
    fun migration22To23AddsCashSessionIdAndIsIdempotent() {
        withRawDatabase { db ->
            db.execSQL(
                "CREATE TABLE offline_sale_queue (" +
                    "localId TEXT PRIMARY KEY NOT NULL, " +
                    "businessId TEXT NOT NULL, " +
                    "receiptNumber TEXT NOT NULL)"
            )
            db.execSQL("INSERT INTO offline_sale_queue VALUES ('loc_1', 'biz1', 'OFF-000001')")

            AppDatabase.MIGRATION_22_23.migrate(db)
            AppDatabase.MIGRATION_22_23.migrate(db)

            val cols = db.query("PRAGMA table_info(offline_sale_queue)").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(1)) }
            }
            assertTrue("Missing cashSessionId column in offline_sale_queue", "cashSessionId" in cols)

            db.query("SELECT receiptNumber, cashSessionId FROM offline_sale_queue WHERE localId='loc_1'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("OFF-000001", c.getString(0))
                assertEquals("", c.getString(1))
            }
        }
    }

    @Test
    fun migration23To24CreatesTrustTablesAndIsIdempotent() {
        withRawDatabase { db ->
            AppDatabase.MIGRATION_23_24.migrate(db)
            AppDatabase.MIGRATION_23_24.migrate(db)

            val tables = db.query("SELECT name FROM sqlite_master WHERE type='table'").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            listOf(
                "trust_individual_profiles",
                "trust_business_profiles",
                "trust_kyc_cases",
                "trust_kyb_cases",
                "trust_identity_documents",
                "trust_business_documents",
                "trust_audit_events",
                "trust_retention_policies"
            ).forEach { expected ->
                assertTrue("Missing table $expected", expected in tables)
            }
        }
    }

    @Test
    fun migration24To25AddsPaperMovementsProductIdIndexAndIsIdempotent() {
        withRawDatabase { db ->
            AppDatabase.MIGRATION_17_18.migrate(db)
            AppDatabase.MIGRATION_24_25.migrate(db)
            AppDatabase.MIGRATION_24_25.migrate(db)

            val indexExists = db.query(
                "SELECT name FROM sqlite_master WHERE type='index' AND name='index_paper_movements_productId'"
            ).use { it.moveToFirst() }
            assertTrue("Missing index_paper_movements_productId", indexExists)
        }
    }

    @Test
    fun migration25To27CreatesSecurityAutomationAndSmsTablesIdempotently() {
        withRawDatabase { db ->
            AppDatabase.MIGRATION_25_26.migrate(db)
            AppDatabase.MIGRATION_25_26.migrate(db)
            AppDatabase.MIGRATION_26_27.migrate(db)
            AppDatabase.MIGRATION_26_27.migrate(db)

            val tables = db.query("SELECT name FROM sqlite_master WHERE type='table'").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            listOf(
                "security_events",
                "automation_rules",
                "automation_run_history",
                "sms_records",
                "sms_templates",
                "sms_automation_rules",
                "sms_business_configs"
            ).forEach { expected ->
                assertTrue("Missing table $expected", expected in tables)
            }

            val indices = db.query("SELECT name FROM sqlite_master WHERE type='index'").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            listOf(
                "index_security_events_businessId_createdEpochMs",
                "index_security_events_businessId_eventType_createdEpochMs",
                "index_automation_rules_businessId_enabled",
                "index_automation_rules_businessId_ruleType",
                "index_automation_run_history_businessId_executedEpochMs",
                "index_automation_run_history_businessId_ruleId_executedEpochMs",
                "index_sms_records_businessId_createdEpochMs",
                "index_sms_records_businessId_status",
                "index_sms_records_businessId_category",
                "index_sms_records_businessId_reference",
                "index_sms_templates_businessId_code",
                "index_sms_automation_rules_businessId_ruleKey"
            ).forEach { expected ->
                assertTrue("Missing index $expected", expected in indices)
            }
        }
    }

    @Test
    fun migration27To28CreatesOmniaTablesAndIndicesIdempotently() {
        withRawDatabase { db ->
            AppDatabase.MIGRATION_27_28.migrate(db)
            AppDatabase.MIGRATION_27_28.migrate(db)

            val tables = db.query("SELECT name FROM sqlite_master WHERE type='table'").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            listOf(
                "omnia_action_executions",
                "omnia_record_versions",
                "omnia_approval_requests",
                "omnia_action_policies",
                "omnia_record_annotations"
            ).forEach { expected ->
                assertTrue("Missing table $expected", expected in tables)
            }

            val indices = db.query("SELECT name FROM sqlite_master WHERE type='index'").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            listOf(
                "index_omnia_action_executions_businessId_idempotencyKey",
                "index_omnia_action_executions_businessId_createdEpochMs",
                "index_omnia_action_executions_businessId_entityType_entityId",
                "index_omnia_action_executions_businessId_state",
                "index_omnia_record_versions_businessId_entityType_entityId_versionNumber",
                "index_omnia_record_versions_businessId_createdEpochMs",
                "index_omnia_approval_requests_businessId_status_createdEpochMs",
                "index_omnia_approval_requests_businessId_entityType_entityId",
                "index_omnia_record_annotations_businessId_updatedEpochMs"
            ).forEach { expected ->
                assertTrue("Missing index $expected", expected in indices)
            }

            db.execSQL(
                """
                INSERT INTO omnia_action_executions VALUES (
                    'e1','biz1','br1','product.archive','PRODUCT','p1','Ream','COMPLETED','HIGH',
                    'idem-1','corr-1','u1','Owner','BUSINESS_OWNER','','{}','{}','{}','ok','',
                    1,0,5,0,'genesis','hash1',1000,1000,1000
                )
                """.trimIndent()
            )
            val dupExecBlocked = runCatching {
                db.execSQL(
                    """
                    INSERT INTO omnia_action_executions VALUES (
                        'e2','biz1','br1','product.archive','PRODUCT','p1','Ream','COMPLETED','HIGH',
                        'idem-1','corr-2','u1','Owner','BUSINESS_OWNER','','{}','{}','{}','ok','',
                        1,0,5,0,'hash1','hash2',2000,2000,2000
                    )
                    """.trimIndent()
                )
            }.isFailure
            assertTrue("Unique index must block duplicate (businessId, idempotencyKey)", dupExecBlocked)

            db.execSQL(
                "INSERT INTO omnia_record_versions VALUES ('v1','biz1','PRODUCT','p1',1,'{}','','u1','Owner','','e1',1000)"
            )
            val dupVersionBlocked = runCatching {
                db.execSQL(
                    "INSERT INTO omnia_record_versions VALUES ('v2','biz1','PRODUCT','p1',1,'{}','','u1','Owner','','e1',2000)"
                )
            }.isFailure
            assertTrue("Unique index must block duplicate record versionNumber", dupVersionBlocked)
        }
    }

    @Test
    fun migration28To29CreatesFimiPayTablesAndIsIdempotent() {
        withRawDatabase { db ->
            AppDatabase.MIGRATION_28_29.migrate(db)
            AppDatabase.MIGRATION_28_29.migrate(db)

            val tables = db.query("SELECT name FROM sqlite_master WHERE type='table' AND name LIKE 'fimipay_%'").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            assertEquals(
                setOf(
                    "fimipay_configs",
                    "fimipay_transactions",
                    "fimipay_attempts",
                    "fimipay_webhook_events",
                    "fimipay_refunds",
                    "fimipay_settlements",
                    "fimipay_audit_logs"
                ),
                tables
            )

            db.execSQL(
                """
                INSERT INTO fimipay_transactions VALUES (
                    'tx1','biz1','br1','idem1','REF-1','','SALE_PAYMENT','','','','MPESA',
                    50000,0,0,'TZS','255754123456','Asha','Sale','','PENDING_INITIATION','','sandbox',
                    0,'',0,0,0,0,'u1','c1',1000,1000
                )
                """.trimIndent()
            )
            val dupIdemBlocked = runCatching {
                db.execSQL(
                    """
                    INSERT INTO fimipay_transactions VALUES (
                        'tx2','biz1','br1','idem1','REF-2','','SALE_PAYMENT','','','','MPESA',
                        50000,0,0,'TZS','255754123456','Asha','Sale','','PENDING_INITIATION','','sandbox',
                        0,'',0,0,0,0,'u1','c2',2000,2000
                    )
                    """.trimIndent()
                )
            }.isFailure
            assertTrue("Unique index must block duplicate idempotencyKey per business", dupIdemBlocked)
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
