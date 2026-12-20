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
    fun migration25To26CreatesV2TablesAndPreservesOfflineSales() {
        withRawDatabase { db ->
            db.execSQL(
                "CREATE TABLE offline_sale_queue (" +
                    "localId TEXT PRIMARY KEY NOT NULL, " +
                    "businessId TEXT NOT NULL, " +
                    "receiptNumber TEXT NOT NULL)"
            )
            db.execSQL("INSERT INTO offline_sale_queue VALUES ('loc_25', 'biz1', 'OFF-000025')")

            AppDatabase.MIGRATION_25_26.migrate(db)
            AppDatabase.MIGRATION_25_26.migrate(db)

            val saleCols = db.query("PRAGMA table_info(offline_sale_queue)").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(1)) }
            }
            assertTrue("nextAttemptEpochMs" in saleCols)

            val tables = db.query("SELECT name FROM sqlite_master WHERE type='table'").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            assertTrue("security_events" in tables)
            assertTrue("automation_rules" in tables)
            assertTrue("automation_run_history" in tables)

            db.query("SELECT nextAttemptEpochMs FROM offline_sale_queue WHERE localId='loc_25'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(0L, c.getLong(0))
            }
        }
    }

    @Test
    fun migration26To27CreatesSmsTablesAndUniqueIndices() {
        withRawDatabase { db ->
            AppDatabase.MIGRATION_26_27.migrate(db)
            AppDatabase.MIGRATION_26_27.migrate(db)

            val tables = db.query("SELECT name FROM sqlite_master WHERE type='table'").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            listOf(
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
            assertTrue("index_sms_records_businessId_reference" in indices)
            assertTrue("index_sms_templates_businessId_code" in indices)
            assertTrue("index_sms_automation_rules_businessId_ruleKey" in indices)

            val cols = "(localId, businessId, branchId, reference, providerMessageId, providerBulkId, recipientPhone, customerId, customerName, senderId, category, templateCode, messageBody, encoding, partsCount, creditsUsed, estimatedCostMinor, status, providerStatusRaw, failureReason, errorCode, httpStatus, sourceEntityType, sourceEntityId, retryCount, maxRetries, nextAttemptEpochMs, queuedByUid, queuedByName, createdEpochMs, updatedEpochMs, sentEpochMs, deliveredEpochMs)"
            db.execSQL(
                "INSERT INTO sms_records $cols VALUES " +
                    "('s1','biz1','','ref-001','','','255712345678','','','','CUSTOM','','Hello','GSM7',1,0,0,'LOCALLY_QUEUED','','','',0,'','',0,4,0,'','',1000,1000,0,0)"
            )
            val duplicateRejected = runCatching {
                db.execSQL(
                    "INSERT INTO sms_records $cols VALUES " +
                        "('s2','biz1','','ref-001','','','255712345678','','','','CUSTOM','','Dup','GSM7',1,0,0,'LOCALLY_QUEUED','','','',0,'','',0,4,0,'','',1000,1000,0,0)"
                )
            }.isFailure
            assertTrue("Unique (businessId, reference) index must reject duplicate reference", duplicateRejected)
        }
    }

    @Test
    fun migration27To28CreatesActionEngineTablesAndIsIdempotent() {
        withRawDatabase { db ->
            AppDatabase.MIGRATION_27_28.migrate(db)
            AppDatabase.MIGRATION_27_28.migrate(db)

            val tables = db.query("SELECT name FROM sqlite_master WHERE type='table'").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            listOf(
                "record_versions",
                "record_notes",
                "record_locks",
                "record_activity_logs",
                "custom_action_definitions"
            ).forEach { expected ->
                assertTrue("Missing table $expected", expected in tables)
            }

            val indices = db.query("SELECT name FROM sqlite_master WHERE type='index'").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            listOf(
                "index_record_versions_businessId_entityType_entityId_versionNumber",
                "index_record_versions_businessId_createdEpochMs",
                "index_record_notes_businessId_entityType_entityId_createdEpochMs",
                "index_record_locks_businessId_entityType_isLocked",
                "index_record_activity_logs_businessId_entityType_entityId_createdEpochMs",
                "index_record_activity_logs_businessId_createdEpochMs",
                "index_custom_action_definitions_businessId_entityType_enabled"
            ).forEach { expected ->
                assertTrue("Missing index $expected", expected in indices)
            }

            db.execSQL(
                "INSERT INTO record_locks VALUES ('biz1|PRODUCT|p1','biz1','PRODUCT','p1',1,'Audit','u1','Owner',1000,'',0)"
            )
            val duplicateLockRejected = runCatching {
                db.execSQL(
                    "INSERT INTO record_locks VALUES ('biz1|PRODUCT|p1','biz1','PRODUCT','p1',0,'Dup','u2','Cashier',2000,'',0)"
                )
            }.isFailure
            assertTrue("Primary key must reject duplicate record_locks key", duplicateLockRejected)
        }
    }

    @Test
    fun migration28To29CreatesEnterpriseV3TablesAndIsIdempotent() {
        withRawDatabase { db ->
            AppDatabase.MIGRATION_28_29.migrate(db)
            AppDatabase.MIGRATION_28_29.migrate(db)

            val tables = db.query("SELECT name FROM sqlite_master WHERE type='table'").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            listOf(
                "loyalty_accounts",
                "loyalty_transactions",
                "loyalty_coupons",
                "subscription_plans",
                "customer_subscriptions",
                "risk_investigation_cases",
                "cash_denomination_counts"
            ).forEach { expected ->
                assertTrue("Missing table $expected", expected in tables)
            }

            val indices = db.query("SELECT name FROM sqlite_master WHERE type='index'").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            listOf(
                "index_loyalty_accounts_businessId_customerId",
                "index_loyalty_transactions_businessId_referenceId",
                "index_loyalty_coupons_businessId_code",
                "index_subscription_plans_businessId_isActive",
                "index_customer_subscriptions_businessId_status_nextBillingEpochMs",
                "index_risk_investigation_cases_businessId_status_createdEpochMs",
                "index_cash_denomination_counts_businessId_drawerName_createdEpochMs"
            ).forEach { expected ->
                assertTrue("Missing index $expected", expected in indices)
            }

            db.execSQL("INSERT INTO loyalty_transactions VALUES ('t1','biz1','c1','EARN',10,100,'REF-1','Sale','u1','Owner',1000)")
            val duplicateRefRejected = runCatching {
                db.execSQL("INSERT INTO loyalty_transactions VALUES ('t2','biz1','c1','EARN',10,100,'REF-1','Dup','u1','Owner',2000)")
            }.isFailure
            assertTrue("Unique (businessId, referenceId) must block duplicate loyalty points", duplicateRefRejected)
        }
    }

    @Test
    fun migration29To30CreatesEnterpriseV4TablesAndIsIdempotent() {
        withRawDatabase { db ->
            AppDatabase.MIGRATION_29_30.migrate(db)
            AppDatabase.MIGRATION_29_30.migrate(db)

            val tables = db.query("SELECT name FROM sqlite_master WHERE type='table'").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            listOf(
                "business_rules",
                "rule_execution_logs",
                "financial_periods",
                "reconciliation_runs",
                "operational_exceptions",
                "approval_requests"
            ).forEach { expected ->
                assertTrue("Missing table $expected", expected in tables)
            }

            val indices = db.query("SELECT name FROM sqlite_master WHERE type='index'").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            listOf(
                "index_business_rules_businessId_enabled_priority",
                "index_rule_execution_logs_businessId_ruleId_executedEpochMs",
                "index_financial_periods_businessId_periodKey",
                "index_reconciliation_runs_businessId_periodId_createdEpochMs",
                "index_operational_exceptions_businessId_status_severity_createdEpochMs",
                "index_approval_requests_businessId_status_createdEpochMs"
            ).forEach { expected ->
                assertTrue("Missing index $expected", expected in indices)
            }

            db.execSQL("INSERT INTO financial_periods VALUES ('fp1','biz1','2026-12','MONTHLY',1000,2000,'OPEN','','',0,'','','',0,'{}',1000)")
            val duplicatePeriodRejected = runCatching {
                db.execSQL("INSERT INTO financial_periods VALUES ('fp2','biz1','2026-12','MONTHLY',1000,2000,'OPEN','','',0,'','','',0,'{}',1000)")
            }.isFailure
            assertTrue("Unique (businessId, periodKey) must block duplicate financial period", duplicatePeriodRejected)
        }
    }

    @Test
    fun migration30To31CreatesEnterpriseV4P1TablesAndIsIdempotent() {
        withRawDatabase { db ->
            AppDatabase.MIGRATION_30_31.migrate(db)
            AppDatabase.MIGRATION_30_31.migrate(db)

            val tables = db.query("SELECT name FROM sqlite_master WHERE type='table'").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            listOf(
                "bulk_operation_batches",
                "import_migration_jobs",
                "installed_plugins",
                "compliance_records"
            ).forEach { expected ->
                assertTrue("Missing table $expected", expected in tables)
            }

            val indices = db.query("SELECT name FROM sqlite_master WHERE type='index'").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            listOf(
                "index_bulk_operation_batches_businessId_createdEpochMs",
                "index_import_migration_jobs_businessId_createdEpochMs",
                "index_installed_plugins_businessId_pluginId",
                "index_compliance_records_businessId_controlCode"
            ).forEach { expected ->
                assertTrue("Missing index $expected", expected in indices)
            }

            db.execSQL("INSERT INTO compliance_records VALUES ('c1','biz1','TRA_FISCAL','TRA-01','TIN Check','NEEDS_EVIDENCE','','','','','','',1000)")
            val dupRejected = runCatching {
                db.execSQL("INSERT INTO compliance_records VALUES ('c2','biz1','TRA_FISCAL','TRA-01','TIN Dup','NEEDS_EVIDENCE','','','','','','',2000)")
            }.isFailure
            assertTrue("Unique (businessId, controlCode) must block duplicate compliance control", dupRejected)
        }
    }

    @Test
    fun migration31To32CreatesEnterpriseV4P2TablesAndIsIdempotent() {
        withRawDatabase { db ->
            AppDatabase.MIGRATION_31_32.migrate(db)
            AppDatabase.MIGRATION_31_32.migrate(db)

            val tables = db.query("SELECT name FROM sqlite_master WHERE type='table'").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            listOf(
                "bulk_operation_templates",
                "import_checkpoints",
                "command_custom_actions",
                "pdpc_data_requests",
                "plugin_audit_events"
            ).forEach { expected ->
                assertTrue("Missing table $expected", expected in tables)
            }

            val indices = db.query("SELECT name FROM sqlite_master WHERE type='index'").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            listOf(
                "index_bulk_operation_templates_businessId_targetEntity",
                "index_import_checkpoints_businessId_jobId",
                "index_command_custom_actions_businessId_slash",
                "index_pdpc_data_requests_businessId_status",
                "index_plugin_audit_events_businessId_createdEpochMs"
            ).forEach { expected ->
                assertTrue("Missing index $expected", expected in indices)
            }

            db.execSQL("INSERT INTO command_custom_actions VALUES ('a1','biz1','/tax','Tax Reports','Open reports','REPORTS',NULL,0,0,0)")
            val dupCmdRejected = runCatching {
                db.execSQL("INSERT INTO command_custom_actions VALUES ('a2','biz1','/tax','Tax Dup','Dup','REPORTS',NULL,0,0,0)")
            }.isFailure
            assertTrue("Unique (businessId, slash) must block duplicate command shortcut", dupCmdRejected)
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
