package space.altavox.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Single source of truth for the Room schema version; backups validate against it. */
const val APP_DATABASE_VERSION = 29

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
        DocumentSequenceEntity::class,
        ProcessedPaymentCallbackEntity::class,
        CatalogImageJobEntity::class,
        CachedStockTransferEntity::class,
        DebtReminderEntity::class,
        PromiseToPayEntity::class,
        DebtFollowUpEntity::class,
        OfflineDebtPaymentQueueEntity::class,
        PaperProductEntity::class,
        PaperLotEntity::class,
        PaperMovementEntity::class,
        PaperConsumptionEntity::class,
        PaperAllocationEntity::class,
        OfficeUsageEntity::class,
        PaperAuditEntity::class,
        PaperSettingsEntity::class,
        TrustIndividualProfileEntity::class,
        TrustBusinessProfileEntity::class,
        TrustKycCaseEntity::class,
        TrustKybCaseEntity::class,
        TrustIdentityDocumentEntity::class,
        TrustBusinessDocumentEntity::class,
        TrustBusinessOwnerEntity::class,
        TrustBeneficialOwnerEntity::class,
        TrustDirectorEntity::class,
        TrustAuthorizedRepresentativeEntity::class,
        TrustVerificationCheckEntity::class,
        TrustVerificationEvidenceEntity::class,
        TrustRiskAssessmentEntity::class,
        TrustReviewAssignmentEntity::class,
        TrustComplianceEventEntity::class,
        TrustAuditEventEntity::class,
        TrustProviderIntegrationEntity::class,
        TrustRetentionPolicyEntity::class,
        SecurityEventEntity::class,
        AutomationRuleEntity::class,
        AutomationRunHistoryEntity::class,
        SmsRecordEntity::class,
        SmsTemplateEntity::class,
        SmsAutomationRuleEntity::class,
        SmsBusinessConfigEntity::class,
        OmniaActionExecutionEntity::class,
        OmniaRecordVersionEntity::class,
        OmniaApprovalRequestEntity::class,
        OmniaActionPolicyEntity::class,
        OmniaRecordAnnotationEntity::class,
        FimiPayConfigEntity::class,
        FimiPayTransactionEntity::class,
        FimiPayAttemptEntity::class,
        FimiPayWebhookEventEntity::class,
        FimiPayRefundEntity::class,
        FimiPaySettlementEntity::class,
        FimiPayAuditLogEntity::class
    ],
    version = APP_DATABASE_VERSION,
    exportSchema = true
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
    abstract fun processedPaymentCallbackDao(): ProcessedPaymentCallbackDao
    abstract fun catalogImageJobDao(): CatalogImageJobDao
    abstract fun stockTransferCacheDao(): StockTransferCacheDao
    abstract fun debtReminderDao(): DebtReminderDao
    abstract fun promiseToPayDao(): PromiseToPayDao
    abstract fun debtFollowUpDao(): DebtFollowUpDao
    abstract fun offlineDebtPaymentQueueDao(): OfflineDebtPaymentQueueDao
    abstract fun paperDao(): PaperDao
    abstract fun universalTrustDao(): UniversalTrustDao
    abstract fun securityEventDao(): SecurityEventDao
    abstract fun automationDao(): AutomationDao
    abstract fun smsDao(): SmsDao
    abstract fun omniaDao(): OmniaDao
    abstract fun fimiPayDao(): FimiPayDao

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

        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS processed_payment_callbacks (
                        dedupKey TEXT NOT NULL PRIMARY KEY,
                        organizationId TEXT NOT NULL,
                        provider TEXT NOT NULL,
                        providerTxId TEXT NOT NULL,
                        idempotencyKey TEXT NOT NULL,
                        paymentId TEXT NOT NULL,
                        outcome TEXT NOT NULL,
                        processedEpochMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_processed_payment_callbacks_org_provider_tx_idem " +
                        "ON processed_payment_callbacks (organizationId, provider, providerTxId, idempotencyKey)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_processed_payment_callbacks_processedEpochMs " +
                        "ON processed_payment_callbacks (processedEpochMs)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_offline_sale_queue_businessId_createdEpochMs " +
                        "ON offline_sale_queue (businessId, createdEpochMs)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_offline_expense_queue_businessId_createdEpochMs " +
                        "ON offline_expense_queue (businessId, createdEpochMs)"
                )
            }
        }

        val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `paper_products` (
                        `id` TEXT NOT NULL,
                        `businessId` TEXT NOT NULL,
                        `branchId` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `paperSize` TEXT NOT NULL,
                        `gsmWeight` INTEGER NOT NULL,
                        `paperType` TEXT NOT NULL,
                        `brand` TEXT NOT NULL,
                        `color` TEXT NOT NULL,
                        `sku` TEXT NOT NULL,
                        `barcode` TEXT NOT NULL,
                        `sheetsPerReam` INTEGER NOT NULL,
                        `sheetsPerBox` INTEGER NOT NULL,
                        `defaultUnit` TEXT NOT NULL,
                        `reorderThresholdSheets` INTEGER NOT NULL,
                        `criticalThresholdSheets` INTEGER NOT NULL,
                        `defaultLotId` TEXT NOT NULL,
                        `isActive` INTEGER NOT NULL,
                        `createdEpochMs` INTEGER NOT NULL,
                        `updatedEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_paper_products_businessId_isActive` ON `paper_products` (`businessId`, `isActive`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_paper_products_businessId_sku` ON `paper_products` (`businessId`, `sku`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `paper_lots` (
                        `id` TEXT NOT NULL,
                        `businessId` TEXT NOT NULL,
                        `branchId` TEXT NOT NULL,
                        `productId` TEXT NOT NULL,
                        `lotNumber` TEXT NOT NULL,
                        `supplierId` TEXT NOT NULL,
                        `supplierName` TEXT NOT NULL,
                        `purchaseOrderRef` TEXT NOT NULL,
                        `invoiceNumber` TEXT NOT NULL,
                        `purchasedReams` INTEGER NOT NULL,
                        `purchasedSheets` INTEGER NOT NULL,
                        `remainingSheets` INTEGER NOT NULL,
                        `consumedSheets` INTEGER NOT NULL,
                        `wastedSheets` INTEGER NOT NULL,
                        `totalCostMinor` INTEGER NOT NULL,
                        `purchaseDateEpochMs` INTEGER NOT NULL,
                        `expiryOrReviewEpochMs` INTEGER,
                        `status` TEXT NOT NULL,
                        `exhaustedEpochMs` INTEGER,
                        `storageLocation` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `createdEpochMs` INTEGER NOT NULL,
                        `updatedEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`productId`) REFERENCES `paper_products`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_paper_lots_businessId_productId_status` ON `paper_lots` (`businessId`, `productId`, `status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_paper_lots_businessId_status_purchaseDateEpochMs` ON `paper_lots` (`businessId`, `status`, `purchaseDateEpochMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_paper_lots_productId` ON `paper_lots` (`productId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `paper_movements` (
                        `id` TEXT NOT NULL,
                        `businessId` TEXT NOT NULL,
                        `branchId` TEXT NOT NULL,
                        `productId` TEXT NOT NULL,
                        `lotId` TEXT NOT NULL,
                        `movementType` TEXT NOT NULL,
                        `sheetDelta` INTEGER NOT NULL,
                        `balanceBeforeSheets` INTEGER NOT NULL,
                        `balanceAfterSheets` INTEGER NOT NULL,
                        `unitCostMinor` INTEGER NOT NULL,
                        `totalCostMinor` INTEGER NOT NULL,
                        `referenceType` TEXT NOT NULL,
                        `referenceId` TEXT NOT NULL,
                        `idempotencyKey` TEXT NOT NULL,
                        `performerUid` TEXT NOT NULL,
                        `performerName` TEXT NOT NULL,
                        `approverUid` TEXT NOT NULL,
                        `approverName` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `createdEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`productId`) REFERENCES `paper_products`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`lotId`) REFERENCES `paper_lots`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_paper_movements_businessId_lotId_idempotencyKey` ON `paper_movements` (`businessId`, `lotId`, `idempotencyKey`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_paper_movements_businessId_createdEpochMs` ON `paper_movements` (`businessId`, `createdEpochMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_paper_movements_businessId_productId_createdEpochMs` ON `paper_movements` (`businessId`, `productId`, `createdEpochMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_paper_movements_businessId_movementType_createdEpochMs` ON `paper_movements` (`businessId`, `movementType`, `createdEpochMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_paper_movements_lotId` ON `paper_movements` (`lotId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `paper_consumptions` (
                        `id` TEXT NOT NULL,
                        `businessId` TEXT NOT NULL,
                        `branchId` TEXT NOT NULL,
                        `productId` TEXT NOT NULL,
                        `consumptionType` TEXT NOT NULL,
                        `jobNumber` TEXT NOT NULL,
                        `serviceOrderId` TEXT NOT NULL,
                        `originalPages` INTEGER NOT NULL,
                        `copyCount` INTEGER NOT NULL,
                        `printSides` TEXT NOT NULL,
                        `pagesPerSheet` INTEGER NOT NULL,
                        `theoreticalSheets` INTEGER NOT NULL,
                        `wastedSheets` INTEGER NOT NULL,
                        `actualSheetsConsumed` INTEGER NOT NULL,
                        `operatorConfirmedActual` INTEGER NOT NULL,
                        `revenueMinor` INTEGER NOT NULL,
                        `paperCostMinor` INTEGER NOT NULL,
                        `grossMarginMinor` INTEGER NOT NULL,
                        `allocationStrategy` TEXT NOT NULL,
                        `costingPolicy` TEXT NOT NULL,
                        `idempotencyKey` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `reversedByConsumptionId` TEXT NOT NULL,
                        `operatorUid` TEXT NOT NULL,
                        `operatorName` TEXT NOT NULL,
                        `customerName` TEXT NOT NULL,
                        `department` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `createdEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`productId`) REFERENCES `paper_products`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_paper_consumptions_businessId_idempotencyKey` ON `paper_consumptions` (`businessId`, `idempotencyKey`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_paper_consumptions_businessId_consumptionType_createdEpochMs` ON `paper_consumptions` (`businessId`, `consumptionType`, `createdEpochMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_paper_consumptions_businessId_productId_createdEpochMs` ON `paper_consumptions` (`businessId`, `productId`, `createdEpochMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_paper_consumptions_productId` ON `paper_consumptions` (`productId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `paper_allocations` (
                        `id` TEXT NOT NULL,
                        `businessId` TEXT NOT NULL,
                        `consumptionId` TEXT NOT NULL,
                        `productId` TEXT NOT NULL,
                        `lotId` TEXT NOT NULL,
                        `lotNumber` TEXT NOT NULL,
                        `sheetsAllocated` INTEGER NOT NULL,
                        `lotRemainingAfterSheets` INTEGER NOT NULL,
                        `allocatedCostMinor` INTEGER NOT NULL,
                        `createdEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`consumptionId`) REFERENCES `paper_consumptions`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`lotId`) REFERENCES `paper_lots`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`productId`) REFERENCES `paper_products`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_paper_allocations_consumptionId` ON `paper_allocations` (`consumptionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_paper_allocations_lotId` ON `paper_allocations` (`lotId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_paper_allocations_productId` ON `paper_allocations` (`productId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_paper_allocations_businessId_createdEpochMs` ON `paper_allocations` (`businessId`, `createdEpochMs`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `office_paper_usage` (
                        `id` TEXT NOT NULL,
                        `businessId` TEXT NOT NULL,
                        `branchId` TEXT NOT NULL,
                        `productId` TEXT NOT NULL,
                        `consumptionId` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `department` TEXT NOT NULL,
                        `employeeUid` TEXT NOT NULL,
                        `employeeName` TEXT NOT NULL,
                        `sheetsUsed` INTEGER NOT NULL,
                        `costMinor` INTEGER NOT NULL,
                        `reason` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `approvalStatus` TEXT NOT NULL,
                        `approvedByUid` TEXT NOT NULL,
                        `approvedByName` TEXT NOT NULL,
                        `expenseQueueLocalId` TEXT NOT NULL,
                        `usageEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`productId`) REFERENCES `paper_products`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(`consumptionId`) REFERENCES `paper_consumptions`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_office_paper_usage_businessId_usageEpochMs` ON `office_paper_usage` (`businessId`, `usageEpochMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_office_paper_usage_businessId_category_usageEpochMs` ON `office_paper_usage` (`businessId`, `category`, `usageEpochMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_office_paper_usage_consumptionId` ON `office_paper_usage` (`consumptionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_office_paper_usage_productId` ON `office_paper_usage` (`productId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `paper_audit_logs` (
                        `id` TEXT NOT NULL,
                        `businessId` TEXT NOT NULL,
                        `branchId` TEXT NOT NULL,
                        `action` TEXT NOT NULL,
                        `entityType` TEXT NOT NULL,
                        `entityId` TEXT NOT NULL,
                        `actorUid` TEXT NOT NULL,
                        `actorName` TEXT NOT NULL,
                        `beforeSummary` TEXT NOT NULL,
                        `afterSummary` TEXT NOT NULL,
                        `reason` TEXT NOT NULL,
                        `createdEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_paper_audit_logs_businessId_createdEpochMs` ON `paper_audit_logs` (`businessId`, `createdEpochMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_paper_audit_logs_businessId_entityType_entityId` ON `paper_audit_logs` (`businessId`, `entityType`, `entityId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `paper_settings` (
                        `businessId` TEXT NOT NULL,
                        `defaultSheetsPerReam` INTEGER NOT NULL,
                        `defaultAllocationStrategy` TEXT NOT NULL,
                        `defaultCostingPolicy` TEXT NOT NULL,
                        `autoDeductPhotocopy` INTEGER NOT NULL,
                        `autoDeductPrinting` INTEGER NOT NULL,
                        `preventNegativeStock` INTEGER NOT NULL,
                        `requireApprovalForManualAdjustment` INTEGER NOT NULL,
                        `requireApprovalForOfficeUsageOverSheets` INTEGER NOT NULL,
                        `lowStockAlertThresholdReams` INTEGER NOT NULL,
                        `highWastageThresholdPct` INTEGER NOT NULL,
                        `unexpectedConsumptionMultiplierPct` INTEGER NOT NULL,
                        `updatedByUid` TEXT NOT NULL,
                        `updatedEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`businessId`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE paper_lots ADD COLUMN stockPurpose TEXT NOT NULL DEFAULT 'LEGACY_UNCLASSIFIED'")
            }
        }

        val MIGRATION_19_20 = object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val existingCols = db.query("PRAGMA table_info(cached_products)").use { cursor ->
                    buildSet {
                        while (cursor.moveToNext()) add(cursor.getString(1))
                    }
                }
                if ("imageUrl" !in existingCols) {
                    db.execSQL("ALTER TABLE cached_products ADD COLUMN imageUrl TEXT NOT NULL DEFAULT ''")
                }
                if ("imageStoragePath" !in existingCols) {
                    db.execSQL("ALTER TABLE cached_products ADD COLUMN imageStoragePath TEXT NOT NULL DEFAULT ''")
                }
                if ("imageStatus" !in existingCols) {
                    db.execSQL("ALTER TABLE cached_products ADD COLUMN imageStatus TEXT NOT NULL DEFAULT ''")
                }
                if ("imageUpdatedEpochMs" !in existingCols) {
                    db.execSQL("ALTER TABLE cached_products ADD COLUMN imageUpdatedEpochMs INTEGER NOT NULL DEFAULT 0")
                }
                if ("localStagedImagePath" !in existingCols) {
                    db.execSQL("ALTER TABLE cached_products ADD COLUMN localStagedImagePath TEXT NOT NULL DEFAULT ''")
                }

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `catalog_image_jobs` (
                        `id` TEXT NOT NULL,
                        `businessId` TEXT NOT NULL,
                        `productId` TEXT NOT NULL,
                        `jobType` TEXT NOT NULL,
                        `ownerUid` TEXT NOT NULL,
                        `imageId` TEXT NOT NULL,
                        `stagedFilePath` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `extension` TEXT NOT NULL,
                        `targetStoragePath` TEXT NOT NULL,
                        `previousStoragePath` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `retryCount` INTEGER NOT NULL,
                        `nextAttemptEpochMs` INTEGER NOT NULL,
                        `lastErrorCode` TEXT NOT NULL,
                        `lastErrorMessage` TEXT NOT NULL,
                        `createdEpochMs` INTEGER NOT NULL,
                        `updatedEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_catalog_image_jobs_businessId_status_nextAttemptEpochMs` " +
                        "ON `catalog_image_jobs` (`businessId`, `status`, `nextAttemptEpochMs`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_catalog_image_jobs_businessId_productId_jobType` " +
                        "ON `catalog_image_jobs` (`businessId`, `productId`, `jobType`)"
                )
            }
        }

        val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_stock_transfers` (
                        `id` TEXT NOT NULL,
                        `businessId` TEXT NOT NULL,
                        `ownerId` TEXT NOT NULL,
                        `transferNumber` TEXT NOT NULL,
                        `sourceBranchId` TEXT NOT NULL,
                        `sourceBranchName` TEXT NOT NULL,
                        `sourceWarehouseId` TEXT NOT NULL,
                        `targetBranchId` TEXT NOT NULL,
                        `targetBranchName` TEXT NOT NULL,
                        `targetWarehouseId` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `itemsJson` TEXT NOT NULL,
                        `totalRequestedQty` INTEGER NOT NULL,
                        `totalDispatchedQty` INTEGER NOT NULL,
                        `totalReceivedQty` INTEGER NOT NULL,
                        `reason` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `discrepancyNote` TEXT NOT NULL,
                        `requestedByUid` TEXT NOT NULL,
                        `requestedByName` TEXT NOT NULL,
                        `approvedByUid` TEXT NOT NULL,
                        `approvedByName` TEXT NOT NULL,
                        `dispatchedByUid` TEXT NOT NULL,
                        `dispatchedByName` TEXT NOT NULL,
                        `receivedByUid` TEXT NOT NULL,
                        `receivedByName` TEXT NOT NULL,
                        `cancelledOrRejectedByUid` TEXT NOT NULL,
                        `cancelledOrRejectedByName` TEXT NOT NULL,
                        `requestedEpochMs` INTEGER NOT NULL,
                        `dispatchedEpochMs` INTEGER NOT NULL,
                        `receivedEpochMs` INTEGER NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        `updatedEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_cached_stock_transfers_businessId_status_requestedEpochMs` " +
                        "ON `cached_stock_transfers` (`businessId`, `status`, `requestedEpochMs`)"
                )
            }
        }

        val MIGRATION_21_22 = object : Migration(21, 22) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val existingCols = db.query("PRAGMA table_info(cached_customers)").use { cursor ->
                    buildSet {
                        while (cursor.moveToNext()) add(cursor.getString(1))
                    }
                }
                if ("normalizedPhone" !in existingCols) db.execSQL("ALTER TABLE cached_customers ADD COLUMN normalizedPhone TEXT NOT NULL DEFAULT ''")
                if ("secondaryPhone" !in existingCols) db.execSQL("ALTER TABLE cached_customers ADD COLUMN secondaryPhone TEXT NOT NULL DEFAULT ''")
                if ("customerType" !in existingCols) db.execSQL("ALTER TABLE cached_customers ADD COLUMN customerType TEXT NOT NULL DEFAULT 'RETAIL'")
                if ("creditEligible" !in existingCols) db.execSQL("ALTER TABLE cached_customers ADD COLUMN creditEligible INTEGER NOT NULL DEFAULT 1")
                if ("totalPaymentsMinor" !in existingCols) db.execSQL("ALTER TABLE cached_customers ADD COLUMN totalPaymentsMinor INTEGER NOT NULL DEFAULT 0")
                if ("lastPaymentEpochMs" !in existingCols) db.execSQL("ALTER TABLE cached_customers ADD COLUMN lastPaymentEpochMs INTEGER NOT NULL DEFAULT 0")
                if ("lastPurchaseEpochMs" !in existingCols) db.execSQL("ALTER TABLE cached_customers ADD COLUMN lastPurchaseEpochMs INTEGER NOT NULL DEFAULT 0")
                if ("preferredContactMethod" !in existingCols) db.execSQL("ALTER TABLE cached_customers ADD COLUMN preferredContactMethod TEXT NOT NULL DEFAULT 'WHATSAPP'")
                if ("status" !in existingCols) db.execSQL("ALTER TABLE cached_customers ADD COLUMN status TEXT NOT NULL DEFAULT 'ACTIVE'")
                if ("recoveryStage" !in existingCols) db.execSQL("ALTER TABLE cached_customers ADD COLUMN recoveryStage TEXT NOT NULL DEFAULT 'ON_TIME'")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `debt_reminders` (
                        `id` TEXT NOT NULL,
                        `businessId` TEXT NOT NULL,
                        `customerId` TEXT NOT NULL,
                        `customerName` TEXT NOT NULL,
                        `customerPhone` TEXT NOT NULL,
                        `saleId` TEXT NOT NULL,
                        `receiptNumber` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `message` TEXT NOT NULL,
                        `channel` TEXT NOT NULL,
                        `scheduledEpochMs` INTEGER NOT NULL,
                        `dueDateIso` TEXT NOT NULL,
                        `amountDueMinor` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `snoozedUntilEpochMs` INTEGER NOT NULL,
                        `updatedEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_debt_reminders_businessId_status_scheduledEpochMs` ON `debt_reminders` (`businessId`, `status`, `scheduledEpochMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_debt_reminders_businessId_customerId` ON `debt_reminders` (`businessId`, `customerId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `promises_to_pay` (
                        `id` TEXT NOT NULL,
                        `businessId` TEXT NOT NULL,
                        `customerId` TEXT NOT NULL,
                        `customerName` TEXT NOT NULL,
                        `saleId` TEXT NOT NULL,
                        `receiptNumber` TEXT NOT NULL,
                        `promisedAmountMinor` INTEGER NOT NULL,
                        `fulfilledAmountMinor` INTEGER NOT NULL,
                        `promisedDateIso` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `note` TEXT NOT NULL,
                        `updatedEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_promises_to_pay_businessId_customerId_status` ON `promises_to_pay` (`businessId`, `customerId`, `status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_promises_to_pay_businessId_promisedDateIso` ON `promises_to_pay` (`businessId`, `promisedDateIso`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `debt_follow_ups` (
                        `id` TEXT NOT NULL,
                        `businessId` TEXT NOT NULL,
                        `customerId` TEXT NOT NULL,
                        `customerName` TEXT NOT NULL,
                        `saleId` TEXT NOT NULL,
                        `channel` TEXT NOT NULL,
                        `outcome` TEXT NOT NULL,
                        `recoveryStage` TEXT NOT NULL,
                        `messagePreview` TEXT NOT NULL,
                        `note` TEXT NOT NULL,
                        `performedByUid` TEXT NOT NULL,
                        `performedByName` TEXT NOT NULL,
                        `actionEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_debt_follow_ups_businessId_customerId_actionEpochMs` ON `debt_follow_ups` (`businessId`, `customerId`, `actionEpochMs`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `offline_debt_payment_queue` (
                        `localId` TEXT NOT NULL,
                        `businessId` TEXT NOT NULL,
                        `branchId` TEXT NOT NULL,
                        `idempotencyKey` TEXT NOT NULL,
                        `partyId` TEXT NOT NULL,
                        `partyName` TEXT NOT NULL,
                        `amountMinor` INTEGER NOT NULL,
                        `method` TEXT NOT NULL,
                        `bankAccountId` TEXT NOT NULL,
                        `referenceNo` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `invoiceAllocationsJson` TEXT NOT NULL,
                        `recordedByUid` TEXT NOT NULL,
                        `recordedByName` TEXT NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        `retryCount` INTEGER NOT NULL,
                        `lastError` TEXT NOT NULL,
                        `createdEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`localId`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_offline_debt_payment_queue_businessId_syncStatus_createdEpochMs` ON `offline_debt_payment_queue` (`businessId`, `syncStatus`, `createdEpochMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_offline_debt_payment_queue_businessId_idempotencyKey` ON `offline_debt_payment_queue` (`businessId`, `idempotencyKey`)")
            }
        }

        val MIGRATION_22_23 = object : Migration(22, 23) {
            override fun migrate(db: SupportSQLiteDatabase) {
                var hasCashSessionId = false
                db.query("PRAGMA table_info(`offline_sale_queue`)").use { cursor ->
                    val nameIndex = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) {
                        if (nameIndex >= 0 && cursor.getString(nameIndex) == "cashSessionId") {
                            hasCashSessionId = true
                            break
                        }
                    }
                }
                if (!hasCashSessionId) {
                    db.execSQL("ALTER TABLE `offline_sale_queue` ADD COLUMN `cashSessionId` TEXT NOT NULL DEFAULT ''")
                }
            }
        }

        val MIGRATION_23_24 = object : Migration(23, 24) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `trust_individual_profiles` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `linkedSubjectScope` TEXT NOT NULL,
                        `linkedPartyId` TEXT NOT NULL, `fullName` TEXT NOT NULL, `dateOfBirthIso` TEXT NOT NULL,
                        `nationality` TEXT NOT NULL, `nationalIdMasked` TEXT NOT NULL, `nationalIdEncryptedRef` TEXT NOT NULL,
                        `nationalIdHash` TEXT NOT NULL, `phoneNumber` TEXT NOT NULL, `email` TEXT NOT NULL,
                        `residentialAddress` TEXT NOT NULL, `occupationOrRole` TEXT NOT NULL,
                        `consentPdpaGranted` INTEGER NOT NULL, `consentBiometricGranted` INTEGER NOT NULL,
                        `consentTimestampEpochMs` INTEGER NOT NULL, `kycStatus` TEXT NOT NULL, `riskLevel` TEXT NOT NULL,
                        `syncState` TEXT NOT NULL, `submittedByUid` TEXT NOT NULL, `isDeleted` INTEGER NOT NULL,
                        `createdEpochMs` INTEGER NOT NULL, `updatedEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_individual_profiles_businessId_updatedEpochMs` ON `trust_individual_profiles` (`businessId`, `updatedEpochMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_individual_profiles_businessId_nationalIdMasked` ON `trust_individual_profiles` (`businessId`, `nationalIdMasked`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_individual_profiles_businessId_linkedPartyId` ON `trust_individual_profiles` (`businessId`, `linkedPartyId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `trust_business_profiles` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `legalName` TEXT NOT NULL, `tradingName` TEXT NOT NULL,
                        `entityStructure` TEXT NOT NULL, `registrationNumber` TEXT NOT NULL, `tinNumber` TEXT NOT NULL,
                        `businessLicenceNumber` TEXT NOT NULL, `registrationAuthority` TEXT NOT NULL, `countryCode` TEXT NOT NULL,
                        `registeredAddress` TEXT NOT NULL, `operatingAddress` TEXT NOT NULL, `industrySector` TEXT NOT NULL,
                        `incorporationDateIso` TEXT NOT NULL, `kybStatus` TEXT NOT NULL, `riskLevel` TEXT NOT NULL,
                        `syncState` TEXT NOT NULL, `submittedByUid` TEXT NOT NULL, `isDeleted` INTEGER NOT NULL,
                        `createdEpochMs` INTEGER NOT NULL, `updatedEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_business_profiles_businessId_updatedEpochMs` ON `trust_business_profiles` (`businessId`, `updatedEpochMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_business_profiles_businessId_registrationNumber` ON `trust_business_profiles` (`businessId`, `registrationNumber`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_business_profiles_businessId_tinNumber` ON `trust_business_profiles` (`businessId`, `tinNumber`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `trust_kyc_cases` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `individualProfileId` TEXT NOT NULL,
                        `subjectDisplayName` TEXT NOT NULL, `subjectScope` TEXT NOT NULL, `status` TEXT NOT NULL,
                        `verificationMethod` TEXT NOT NULL, `riskScore` INTEGER NOT NULL, `riskLevel` TEXT NOT NULL,
                        `submittedByUid` TEXT NOT NULL, `assignedReviewerUid` TEXT NOT NULL, `decidedByUid` TEXT NOT NULL,
                        `decisionReason` TEXT NOT NULL, `expiryEpochMs` INTEGER NOT NULL, `syncState` TEXT NOT NULL,
                        `serverAuthoritativeEpochMs` INTEGER NOT NULL, `idempotencyKey` TEXT NOT NULL,
                        `createdEpochMs` INTEGER NOT NULL, `updatedEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_kyc_cases_businessId_status_updatedEpochMs` ON `trust_kyc_cases` (`businessId`, `status`, `updatedEpochMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_kyc_cases_businessId_individualProfileId` ON `trust_kyc_cases` (`businessId`, `individualProfileId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_kyc_cases_businessId_syncState` ON `trust_kyc_cases` (`businessId`, `syncState`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `trust_kyb_cases` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `businessProfileId` TEXT NOT NULL,
                        `businessDisplayName` TEXT NOT NULL, `entityStructure` TEXT NOT NULL, `status` TEXT NOT NULL,
                        `verificationMethod` TEXT NOT NULL, `riskScore` INTEGER NOT NULL, `riskLevel` TEXT NOT NULL,
                        `submittedByUid` TEXT NOT NULL, `assignedReviewerUid` TEXT NOT NULL, `decidedByUid` TEXT NOT NULL,
                        `decisionReason` TEXT NOT NULL, `expiryEpochMs` INTEGER NOT NULL, `syncState` TEXT NOT NULL,
                        `serverAuthoritativeEpochMs` INTEGER NOT NULL, `idempotencyKey` TEXT NOT NULL,
                        `createdEpochMs` INTEGER NOT NULL, `updatedEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_kyb_cases_businessId_status_updatedEpochMs` ON `trust_kyb_cases` (`businessId`, `status`, `updatedEpochMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_kyb_cases_businessId_businessProfileId` ON `trust_kyb_cases` (`businessId`, `businessProfileId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_kyb_cases_businessId_syncState` ON `trust_kyb_cases` (`businessId`, `syncState`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `trust_identity_documents` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `kycCaseId` TEXT NOT NULL,
                        `individualProfileId` TEXT NOT NULL, `documentType` TEXT NOT NULL, `documentNumberMasked` TEXT NOT NULL,
                        `documentNumberHash` TEXT NOT NULL, `issuingCountry` TEXT NOT NULL, `issuedDateIso` TEXT NOT NULL,
                        `expiryDateIso` TEXT NOT NULL, `expiryEpochMs` INTEGER NOT NULL, `encryptedFilePath` TEXT NOT NULL,
                        `storageObjectPath` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `fileSizeBytes` INTEGER NOT NULL,
                        `fileSha256` TEXT NOT NULL, `ocrPreviewJson` TEXT NOT NULL, `ocrMismatchCount` INTEGER NOT NULL,
                        `status` TEXT NOT NULL, `syncState` TEXT NOT NULL, `uploadedByUid` TEXT NOT NULL,
                        `isDeleted` INTEGER NOT NULL, `createdEpochMs` INTEGER NOT NULL, `updatedEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_identity_documents_businessId_kycCaseId` ON `trust_identity_documents` (`businessId`, `kycCaseId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_identity_documents_businessId_fileSha256` ON `trust_identity_documents` (`businessId`, `fileSha256`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_identity_documents_businessId_documentNumberHash` ON `trust_identity_documents` (`businessId`, `documentNumberHash`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_identity_documents_businessId_expiryEpochMs` ON `trust_identity_documents` (`businessId`, `expiryEpochMs`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `trust_business_documents` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `kybCaseId` TEXT NOT NULL,
                        `businessProfileId` TEXT NOT NULL, `documentType` TEXT NOT NULL, `documentNumberMasked` TEXT NOT NULL,
                        `documentNumberHash` TEXT NOT NULL, `issuingAuthority` TEXT NOT NULL, `issuedDateIso` TEXT NOT NULL,
                        `expiryDateIso` TEXT NOT NULL, `expiryEpochMs` INTEGER NOT NULL, `encryptedFilePath` TEXT NOT NULL,
                        `storageObjectPath` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `fileSizeBytes` INTEGER NOT NULL,
                        `fileSha256` TEXT NOT NULL, `ocrPreviewJson` TEXT NOT NULL, `ocrMismatchCount` INTEGER NOT NULL,
                        `status` TEXT NOT NULL, `syncState` TEXT NOT NULL, `uploadedByUid` TEXT NOT NULL,
                        `isDeleted` INTEGER NOT NULL, `createdEpochMs` INTEGER NOT NULL, `updatedEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_business_documents_businessId_kybCaseId` ON `trust_business_documents` (`businessId`, `kybCaseId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_business_documents_businessId_fileSha256` ON `trust_business_documents` (`businessId`, `fileSha256`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_business_documents_businessId_documentNumberHash` ON `trust_business_documents` (`businessId`, `documentNumberHash`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_business_documents_businessId_expiryEpochMs` ON `trust_business_documents` (`businessId`, `expiryEpochMs`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `trust_business_owners` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `businessProfileId` TEXT NOT NULL,
                        `fullName` TEXT NOT NULL, `nationality` TEXT NOT NULL, `nationalIdMasked` TEXT NOT NULL,
                        `ownershipPercent` REAL NOT NULL, `role` TEXT NOT NULL, `kycCaseId` TEXT NOT NULL,
                        `verificationStatus` TEXT NOT NULL, `isDeleted` INTEGER NOT NULL,
                        `createdEpochMs` INTEGER NOT NULL, `updatedEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_business_owners_businessId_businessProfileId` ON `trust_business_owners` (`businessId`, `businessProfileId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `trust_beneficial_owners` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `businessProfileId` TEXT NOT NULL,
                        `fullName` TEXT NOT NULL, `ownershipPercent` REAL NOT NULL, `isIndirectOwnership` INTEGER NOT NULL,
                        `controlMechanism` TEXT NOT NULL, `nationality` TEXT NOT NULL, `idDocumentMasked` TEXT NOT NULL,
                        `linkedKycCaseId` TEXT NOT NULL, `verificationStatus` TEXT NOT NULL, `isDeleted` INTEGER NOT NULL,
                        `createdEpochMs` INTEGER NOT NULL, `updatedEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_beneficial_owners_businessId_businessProfileId` ON `trust_beneficial_owners` (`businessId`, `businessProfileId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `trust_directors` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `businessProfileId` TEXT NOT NULL,
                        `fullName` TEXT NOT NULL, `title` TEXT NOT NULL, `nationality` TEXT NOT NULL,
                        `idDocumentMasked` TEXT NOT NULL, `appointedDateIso` TEXT NOT NULL, `linkedKycCaseId` TEXT NOT NULL,
                        `verificationStatus` TEXT NOT NULL, `isDeleted` INTEGER NOT NULL,
                        `createdEpochMs` INTEGER NOT NULL, `updatedEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_directors_businessId_businessProfileId` ON `trust_directors` (`businessId`, `businessProfileId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `trust_authorized_representatives` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `businessProfileId` TEXT NOT NULL,
                        `fullName` TEXT NOT NULL, `designation` TEXT NOT NULL, `phoneNumber` TEXT NOT NULL,
                        `email` TEXT NOT NULL, `mandateReference` TEXT NOT NULL, `linkedKycCaseId` TEXT NOT NULL,
                        `verificationStatus` TEXT NOT NULL, `isDeleted` INTEGER NOT NULL,
                        `createdEpochMs` INTEGER NOT NULL, `updatedEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_authorized_representatives_businessId_businessProfileId` ON `trust_authorized_representatives` (`businessId`, `businessProfileId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `trust_verification_checks` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `caseId` TEXT NOT NULL,
                        `caseType` TEXT NOT NULL, `providerKind` TEXT NOT NULL, `providerMode` TEXT NOT NULL,
                        `outcome` TEXT NOT NULL, `referenceId` TEXT NOT NULL, `summary` TEXT NOT NULL,
                        `grantsOfficialVerification` INTEGER NOT NULL, `executedByUid` TEXT NOT NULL,
                        `idempotencyKey` TEXT NOT NULL, `executedEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_verification_checks_businessId_caseId_executedEpochMs` ON `trust_verification_checks` (`businessId`, `caseId`, `executedEpochMs`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `trust_verification_evidence` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `caseId` TEXT NOT NULL,
                        `caseType` TEXT NOT NULL, `evidenceKind` TEXT NOT NULL, `summary` TEXT NOT NULL,
                        `payloadJson` TEXT NOT NULL, `createdByUid` TEXT NOT NULL, `createdEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_verification_evidence_businessId_caseId_createdEpochMs` ON `trust_verification_evidence` (`businessId`, `caseId`, `createdEpochMs`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `trust_risk_assessments` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `caseId` TEXT NOT NULL,
                        `caseType` TEXT NOT NULL, `riskScore` INTEGER NOT NULL, `riskLevel` TEXT NOT NULL,
                        `requiresHumanReview` INTEGER NOT NULL, `signalsJson` TEXT NOT NULL, `summary` TEXT NOT NULL,
                        `assessedByUid` TEXT NOT NULL, `overrideNote` TEXT NOT NULL, `assessedEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_risk_assessments_businessId_caseId_assessedEpochMs` ON `trust_risk_assessments` (`businessId`, `caseId`, `assessedEpochMs`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `trust_review_assignments` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `caseId` TEXT NOT NULL,
                        `caseType` TEXT NOT NULL, `assignedReviewerUid` TEXT NOT NULL, `assignedReviewerName` TEXT NOT NULL,
                        `assignedByUid` TEXT NOT NULL, `status` TEXT NOT NULL, `priority` TEXT NOT NULL,
                        `notes` TEXT NOT NULL, `createdEpochMs` INTEGER NOT NULL, `updatedEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_review_assignments_businessId_caseId_status` ON `trust_review_assignments` (`businessId`, `caseId`, `status`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `trust_compliance_events` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `caseId` TEXT NOT NULL,
                        `eventType` TEXT NOT NULL, `subjectName` TEXT NOT NULL, `status` TEXT NOT NULL,
                        `legalBasis` TEXT NOT NULL, `detail` TEXT NOT NULL, `actorUid` TEXT NOT NULL,
                        `createdEpochMs` INTEGER NOT NULL, `updatedEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_compliance_events_businessId_eventType_createdEpochMs` ON `trust_compliance_events` (`businessId`, `eventType`, `createdEpochMs`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `trust_audit_events` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `targetCaseId` TEXT NOT NULL,
                        `entityType` TEXT NOT NULL, `action` TEXT NOT NULL, `actorUid` TEXT NOT NULL,
                        `actorName` TEXT NOT NULL, `previousState` TEXT NOT NULL, `newState` TEXT NOT NULL,
                        `detail` TEXT NOT NULL, `syncState` TEXT NOT NULL, `createdEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_audit_events_businessId_createdEpochMs` ON `trust_audit_events` (`businessId`, `createdEpochMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_trust_audit_events_businessId_targetCaseId` ON `trust_audit_events` (`businessId`, `targetCaseId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `trust_provider_integrations` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `providerKind` TEXT NOT NULL,
                        `mode` TEXT NOT NULL, `endpointUrl` TEXT NOT NULL, `credentialReference` TEXT NOT NULL,
                        `timeoutSeconds` INTEGER NOT NULL, `maxRetries` INTEGER NOT NULL, `isEnabled` INTEGER NOT NULL,
                        `circuitHealthy` INTEGER NOT NULL, `lastHealthStatus` TEXT NOT NULL, `updatedByUid` TEXT NOT NULL,
                        `updatedEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_trust_provider_integrations_businessId_providerKind` ON `trust_provider_integrations` (`businessId`, `providerKind`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `trust_retention_policies` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `documentCategory` TEXT NOT NULL,
                        `legalBasis` TEXT NOT NULL, `retentionDays` INTEGER NOT NULL,
                        `autoAnonymizeExpiredDrafts` INTEGER NOT NULL, `requireMakerChecker` INTEGER NOT NULL,
                        `gateCustomerCreditAboveMinor` INTEGER NOT NULL, `expiryWarningDays` INTEGER NOT NULL,
                        `updatedByUid` TEXT NOT NULL, `updatedEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_trust_retention_policies_businessId_documentCategory` ON `trust_retention_policies` (`businessId`, `documentCategory`)")
            }
        }

        val MIGRATION_24_25 = object : Migration(24, 25) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_paper_movements_productId` ON `paper_movements` (`productId`)")
            }
        }

        val MIGRATION_25_26 = object : Migration(25, 26) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `security_events` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `branchId` TEXT NOT NULL,
                        `eventType` TEXT NOT NULL, `severity` TEXT NOT NULL, `actorUid` TEXT NOT NULL,
                        `actorName` TEXT NOT NULL, `entityType` TEXT NOT NULL, `entityId` TEXT NOT NULL,
                        `summary` TEXT NOT NULL, `prevHash` TEXT NOT NULL, `entryHash` TEXT NOT NULL,
                        `createdEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_security_events_businessId_createdEpochMs` ON `security_events` (`businessId`, `createdEpochMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_security_events_businessId_eventType_createdEpochMs` ON `security_events` (`businessId`, `eventType`, `createdEpochMs`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `automation_rules` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `ruleType` TEXT NOT NULL,
                        `title` TEXT NOT NULL, `description` TEXT NOT NULL, `enabled` INTEGER NOT NULL,
                        `thresholdValue` INTEGER NOT NULL, `cooldownMinutes` INTEGER NOT NULL,
                        `requiresApproval` INTEGER NOT NULL, `lastEvaluatedEpochMs` INTEGER NOT NULL,
                        `lastTriggeredEpochMs` INTEGER NOT NULL, `lastStatus` TEXT NOT NULL,
                        `lastResultSummary` TEXT NOT NULL, `updatedByUid` TEXT NOT NULL,
                        `updatedEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_automation_rules_businessId_enabled` ON `automation_rules` (`businessId`, `enabled`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_automation_rules_businessId_ruleType` ON `automation_rules` (`businessId`, `ruleType`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `automation_run_history` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `ruleId` TEXT NOT NULL,
                        `ruleType` TEXT NOT NULL, `status` TEXT NOT NULL, `matchedCount` INTEGER NOT NULL,
                        `actionSummary` TEXT NOT NULL, `errorMessage` TEXT NOT NULL, `retryCount` INTEGER NOT NULL,
                        `executedByUid` TEXT NOT NULL, `executedEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_automation_run_history_businessId_executedEpochMs` ON `automation_run_history` (`businessId`, `executedEpochMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_automation_run_history_businessId_ruleId_executedEpochMs` ON `automation_run_history` (`businessId`, `ruleId`, `executedEpochMs`)")
            }
        }

        val MIGRATION_26_27 = object : Migration(26, 27) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sms_records` (
                        `localId` TEXT NOT NULL, `businessId` TEXT NOT NULL, `branchId` TEXT NOT NULL,
                        `reference` TEXT NOT NULL, `providerMessageId` TEXT NOT NULL, `providerBulkId` TEXT NOT NULL,
                        `recipientPhone` TEXT NOT NULL, `customerId` TEXT NOT NULL, `customerName` TEXT NOT NULL,
                        `senderId` TEXT NOT NULL, `category` TEXT NOT NULL, `templateCode` TEXT NOT NULL,
                        `messageBody` TEXT NOT NULL, `encoding` TEXT NOT NULL, `partsCount` INTEGER NOT NULL,
                        `creditsUsed` INTEGER NOT NULL, `estimatedCostMinor` INTEGER NOT NULL,
                        `status` TEXT NOT NULL, `providerStatusRaw` TEXT NOT NULL, `failureReason` TEXT NOT NULL,
                        `errorCode` TEXT NOT NULL, `httpStatus` INTEGER NOT NULL, `sourceEntityType` TEXT NOT NULL,
                        `sourceEntityId` TEXT NOT NULL, `retryCount` INTEGER NOT NULL, `maxRetries` INTEGER NOT NULL,
                        `nextAttemptEpochMs` INTEGER NOT NULL, `queuedByUid` TEXT NOT NULL,
                        `queuedByName` TEXT NOT NULL, `createdEpochMs` INTEGER NOT NULL,
                        `updatedEpochMs` INTEGER NOT NULL, `sentEpochMs` INTEGER NOT NULL,
                        `deliveredEpochMs` INTEGER NOT NULL, PRIMARY KEY(`localId`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sms_records_businessId_createdEpochMs` ON `sms_records` (`businessId`, `createdEpochMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sms_records_businessId_status` ON `sms_records` (`businessId`, `status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sms_records_businessId_category` ON `sms_records` (`businessId`, `category`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_sms_records_businessId_reference` ON `sms_records` (`businessId`, `reference`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sms_templates` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `code` TEXT NOT NULL,
                        `titleEn` TEXT NOT NULL, `titleSw` TEXT NOT NULL, `category` TEXT NOT NULL,
                        `bodyEn` TEXT NOT NULL, `bodySw` TEXT NOT NULL, `isSystemProtected` INTEGER NOT NULL,
                        `isActive` INTEGER NOT NULL, `updatedByUid` TEXT NOT NULL,
                        `updatedEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_sms_templates_businessId_code` ON `sms_templates` (`businessId`, `code`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sms_automation_rules` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `ruleKey` TEXT NOT NULL,
                        `titleEn` TEXT NOT NULL, `titleSw` TEXT NOT NULL, `enabled` INTEGER NOT NULL,
                        `cooldownMinutes` INTEGER NOT NULL, `quietHoursStartEat` INTEGER NOT NULL,
                        `quietHoursEndEat` INTEGER NOT NULL, `branchId` TEXT NOT NULL,
                        `recipientOverridePhone` TEXT NOT NULL, `updatedByUid` TEXT NOT NULL,
                        `updatedEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_sms_automation_rules_businessId_ruleKey` ON `sms_automation_rules` (`businessId`, `ruleKey`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sms_business_configs` (
                        `businessId` TEXT NOT NULL, `backendBaseUrl` TEXT NOT NULL, `connected` INTEGER NOT NULL,
                        `providerEnabled` INTEGER NOT NULL, `usePlatformManagedKey` INTEGER NOT NULL,
                        `maskedApiKey` TEXT NOT NULL, `defaultSenderId` TEXT NOT NULL, `senderIdsJson` TEXT NOT NULL,
                        `cachedBalanceCredits` REAL, `cachedBalanceFormatted` TEXT NOT NULL,
                        `cachedCurrency` TEXT NOT NULL, `sendingPaused` INTEGER NOT NULL,
                        `accountName` TEXT NOT NULL, `environment` TEXT NOT NULL,
                        `lastBalanceCheckedEpochMs` INTEGER NOT NULL, `lastVerifiedEpochMs` INTEGER NOT NULL,
                        `lastError` TEXT NOT NULL, `updatedEpochMs` INTEGER NOT NULL, PRIMARY KEY(`businessId`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_27_28 = object : Migration(27, 28) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `omnia_action_executions` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `branchId` TEXT NOT NULL,
                        `actionId` TEXT NOT NULL, `entityType` TEXT NOT NULL, `entityId` TEXT NOT NULL,
                        `entityTitle` TEXT NOT NULL, `state` TEXT NOT NULL, `riskLevel` TEXT NOT NULL,
                        `idempotencyKey` TEXT NOT NULL, `correlationId` TEXT NOT NULL,
                        `actorUid` TEXT NOT NULL, `actorName` TEXT NOT NULL, `actorRole` TEXT NOT NULL,
                        `reason` TEXT NOT NULL, `payloadJson` TEXT NOT NULL,
                        `beforeSnapshotJson` TEXT NOT NULL, `afterSnapshotJson` TEXT NOT NULL,
                        `resultMessage` TEXT NOT NULL, `errorCode` TEXT NOT NULL,
                        `reversible` INTEGER NOT NULL, `retryCount` INTEGER NOT NULL,
                        `maxRetries` INTEGER NOT NULL, `nextRetryEpochMs` INTEGER NOT NULL,
                        `prevHash` TEXT NOT NULL, `entryHash` TEXT NOT NULL,
                        `createdEpochMs` INTEGER NOT NULL, `updatedEpochMs` INTEGER NOT NULL,
                        `completedEpochMs` INTEGER, PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_omnia_action_executions_businessId_idempotencyKey` ON `omnia_action_executions` (`businessId`, `idempotencyKey`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_omnia_action_executions_businessId_createdEpochMs` ON `omnia_action_executions` (`businessId`, `createdEpochMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_omnia_action_executions_businessId_entityType_entityId` ON `omnia_action_executions` (`businessId`, `entityType`, `entityId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_omnia_action_executions_businessId_state` ON `omnia_action_executions` (`businessId`, `state`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `omnia_record_versions` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `entityType` TEXT NOT NULL,
                        `entityId` TEXT NOT NULL, `versionNumber` INTEGER NOT NULL,
                        `snapshotJson` TEXT NOT NULL, `diffSummary` TEXT NOT NULL,
                        `changedByUid` TEXT NOT NULL, `changedByName` TEXT NOT NULL,
                        `reason` TEXT NOT NULL, `executionId` TEXT NOT NULL,
                        `createdEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_omnia_record_versions_businessId_entityType_entityId_versionNumber` ON `omnia_record_versions` (`businessId`, `entityType`, `entityId`, `versionNumber`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_omnia_record_versions_businessId_createdEpochMs` ON `omnia_record_versions` (`businessId`, `createdEpochMs`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `omnia_approval_requests` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `branchId` TEXT NOT NULL,
                        `executionId` TEXT NOT NULL, `actionId` TEXT NOT NULL, `actionLabel` TEXT NOT NULL,
                        `entityType` TEXT NOT NULL, `entityId` TEXT NOT NULL, `entityTitle` TEXT NOT NULL,
                        `riskLevel` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL,
                        `requesterUid` TEXT NOT NULL, `requesterName` TEXT NOT NULL,
                        `requestReason` TEXT NOT NULL, `payloadJson` TEXT NOT NULL,
                        `status` TEXT NOT NULL, `reviewerUid` TEXT NOT NULL,
                        `reviewerName` TEXT NOT NULL, `reviewComment` TEXT NOT NULL,
                        `expiresEpochMs` INTEGER NOT NULL, `createdEpochMs` INTEGER NOT NULL,
                        `resolvedEpochMs` INTEGER, PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_omnia_approval_requests_businessId_status_createdEpochMs` ON `omnia_approval_requests` (`businessId`, `status`, `createdEpochMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_omnia_approval_requests_businessId_entityType_entityId` ON `omnia_approval_requests` (`businessId`, `entityType`, `entityId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `omnia_action_policies` (
                        `businessId` TEXT NOT NULL, `actionId` TEXT NOT NULL, `enabled` INTEGER NOT NULL,
                        `requireConfirmationOverride` TEXT NOT NULL, `requireApproval` INTEGER NOT NULL,
                        `approvalThresholdMinor` INTEGER NOT NULL, `maxBulkItems` INTEGER NOT NULL,
                        `allowSelfApproval` INTEGER NOT NULL, `retentionDays` INTEGER NOT NULL,
                        `version` INTEGER NOT NULL, `updatedByUid` TEXT NOT NULL,
                        `updatedEpochMs` INTEGER NOT NULL, PRIMARY KEY(`businessId`, `actionId`)
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `omnia_record_annotations` (
                        `businessId` TEXT NOT NULL, `entityType` TEXT NOT NULL, `entityId` TEXT NOT NULL,
                        `entityTitle` TEXT NOT NULL, `isPinned` INTEGER NOT NULL, `isFavorite` INTEGER NOT NULL,
                        `isWatched` INTEGER NOT NULL, `isLocked` INTEGER NOT NULL, `lockedByUid` TEXT NOT NULL,
                        `lockedByName` TEXT NOT NULL, `isFlagged` INTEGER NOT NULL, `flagReason` TEXT NOT NULL,
                        `tagsJson` TEXT NOT NULL, `notesJson` TEXT NOT NULL, `updatedEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`businessId`, `entityType`, `entityId`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_omnia_record_annotations_businessId_updatedEpochMs` ON `omnia_record_annotations` (`businessId`, `updatedEpochMs`)")
            }
        }

        val MIGRATION_28_29 = object : Migration(28, 29) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `fimipay_configs` (
                        `businessId` TEXT NOT NULL, `enabled` INTEGER NOT NULL,
                        `environment` TEXT NOT NULL, `backendBaseUrl` TEXT NOT NULL,
                        `merchantDisplayName` TEXT NOT NULL, `defaultCurrency` TEXT NOT NULL,
                        `hasSecretKeyOnBackend` INTEGER NOT NULL, `maskedSecretKey` TEXT NOT NULL,
                        `hasWebhookSecretOnBackend` INTEGER NOT NULL,
                        `mobileMoneyPushEnabled` INTEGER NOT NULL, `hostedCheckoutEnabled` INTEGER NOT NULL,
                        `paymentLinksEnabled` INTEGER NOT NULL, `bankTransferEnabled` INTEGER NOT NULL,
                        `cardEnabled` INTEGER NOT NULL, `refundEnabled` INTEGER NOT NULL,
                        `payoutEnabled` INTEGER NOT NULL, `settlementReportingEnabled` INTEGER NOT NULL,
                        `lastConnectionTestEpochMs` INTEGER NOT NULL, `lastConnectionTestOk` INTEGER NOT NULL,
                        `lastError` TEXT NOT NULL, `updatedEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`businessId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `fimipay_transactions` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `branchId` TEXT NOT NULL,
                        `idempotencyKey` TEXT NOT NULL, `internalReference` TEXT NOT NULL,
                        `providerReference` TEXT NOT NULL, `purpose` TEXT NOT NULL,
                        `saleId` TEXT NOT NULL, `customerId` TEXT NOT NULL, `invoiceId` TEXT NOT NULL,
                        `channel` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL,
                        `feeMinor` INTEGER NOT NULL, `refundedMinor` INTEGER NOT NULL,
                        `currency` TEXT NOT NULL, `customerPhone` TEXT NOT NULL,
                        `customerName` TEXT NOT NULL, `description` TEXT NOT NULL,
                        `checkoutUrl` TEXT NOT NULL, `status` TEXT NOT NULL,
                        `rawProviderStatus` TEXT NOT NULL, `environment` TEXT NOT NULL,
                        `verifiedEpochMs` INTEGER NOT NULL, `failureReason` TEXT NOT NULL,
                        `retryCount` INTEGER NOT NULL, `nextRetryEpochMs` INTEGER NOT NULL,
                        `journalPosted` INTEGER NOT NULL, `debtSettled` INTEGER NOT NULL,
                        `createdByUid` TEXT NOT NULL, `correlationId` TEXT NOT NULL,
                        `createdEpochMs` INTEGER NOT NULL, `updatedEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_fimipay_transactions_businessId_idempotencyKey` ON `fimipay_transactions` (`businessId`, `idempotencyKey`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_fimipay_transactions_businessId_internalReference` ON `fimipay_transactions` (`businessId`, `internalReference`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fimipay_transactions_businessId_status` ON `fimipay_transactions` (`businessId`, `status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fimipay_transactions_businessId_createdEpochMs` ON `fimipay_transactions` (`businessId`, `createdEpochMs`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `fimipay_attempts` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `transactionId` TEXT NOT NULL,
                        `action` TEXT NOT NULL, `requestId` TEXT NOT NULL, `httpStatus` INTEGER NOT NULL,
                        `outcome` TEXT NOT NULL, `errorCode` TEXT NOT NULL, `errorMessage` TEXT NOT NULL,
                        `createdEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fimipay_attempts_businessId_transactionId` ON `fimipay_attempts` (`businessId`, `transactionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fimipay_attempts_createdEpochMs` ON `fimipay_attempts` (`createdEpochMs`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `fimipay_webhook_events` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `providerEventId` TEXT NOT NULL,
                        `providerReference` TEXT NOT NULL, `eventType` TEXT NOT NULL,
                        `signatureValid` INTEGER NOT NULL, `processedStatus` TEXT NOT NULL,
                        `payloadHash` TEXT NOT NULL, `receivedEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_fimipay_webhook_events_businessId_providerEventId` ON `fimipay_webhook_events` (`businessId`, `providerEventId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fimipay_webhook_events_businessId_providerReference` ON `fimipay_webhook_events` (`businessId`, `providerReference`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `fimipay_refunds` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `transactionId` TEXT NOT NULL,
                        `amountMinor` INTEGER NOT NULL, `currency` TEXT NOT NULL, `reason` TEXT NOT NULL,
                        `mode` TEXT NOT NULL, `status` TEXT NOT NULL, `evidenceReference` TEXT NOT NULL,
                        `providerRefundReference` TEXT NOT NULL, `requestedByUid` TEXT NOT NULL,
                        `approvedByUid` TEXT NOT NULL, `journalPosted` INTEGER NOT NULL,
                        `createdEpochMs` INTEGER NOT NULL, `updatedEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fimipay_refunds_businessId_transactionId` ON `fimipay_refunds` (`businessId`, `transactionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fimipay_refunds_businessId_status` ON `fimipay_refunds` (`businessId`, `status`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `fimipay_settlements` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `settlementReference` TEXT NOT NULL,
                        `grossAmountMinor` INTEGER NOT NULL, `feesMinor` INTEGER NOT NULL,
                        `netAmountMinor` INTEGER NOT NULL, `currency` TEXT NOT NULL,
                        `status` TEXT NOT NULL, `bankAccountHint` TEXT NOT NULL,
                        `settledEpochMs` INTEGER NOT NULL, `journalPosted` INTEGER NOT NULL,
                        `recordedByUid` TEXT NOT NULL, `createdEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_fimipay_settlements_businessId_settlementReference` ON `fimipay_settlements` (`businessId`, `settlementReference`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fimipay_settlements_businessId_createdEpochMs` ON `fimipay_settlements` (`businessId`, `createdEpochMs`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `fimipay_audit_logs` (
                        `id` TEXT NOT NULL, `businessId` TEXT NOT NULL, `branchId` TEXT NOT NULL,
                        `action` TEXT NOT NULL, `entityType` TEXT NOT NULL, `entityId` TEXT NOT NULL,
                        `actorUid` TEXT NOT NULL, `actorRole` TEXT NOT NULL, `summary` TEXT NOT NULL,
                        `correlationId` TEXT NOT NULL, `prevHash` TEXT NOT NULL,
                        `entryHash` TEXT NOT NULL, `createdEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fimipay_audit_logs_businessId_createdEpochMs` ON `fimipay_audit_logs` (`businessId`, `createdEpochMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fimipay_audit_logs_businessId_entityId` ON `fimipay_audit_logs` (`businessId`, `entityId`)")
            }
        }

        /** Ordered, contiguous chain of migrations; add new ones here when bumping [APP_DATABASE_VERSION]. */
        val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6,
            MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10,
            MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14,
            MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18,
            MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22,
            MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25, MIGRATION_25_26,
            MIGRATION_26_27, MIGRATION_27_28, MIGRATION_28_29
        )

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "universal_pos_offline.db"
                ).addMigrations(*ALL_MIGRATIONS)
                    .fallbackToDestructiveMigrationFrom(1)
                    .build().also { INSTANCE = it }
            }
        }
    }
}
