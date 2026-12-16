package space.altavox.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Single source of truth for the Room schema version; backups validate against it. */
const val APP_DATABASE_VERSION = 23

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
        PaperSettingsEntity::class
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

        /** Ordered, contiguous chain of migrations; add new ones here when bumping [APP_DATABASE_VERSION]. */
        val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6,
            MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10,
            MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14,
            MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18,
            MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22,
            MIGRATION_22_23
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
