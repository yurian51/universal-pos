package space.altavox.data.local

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PosDatabaseMigrationTest {

    private lateinit var db: PosDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, PosDatabase::class.java)
            .allowMainThreadQueries()
            .addMigrations(PosDatabase.MIGRATION_2_3, PosDatabase.MIGRATION_3_4, PosDatabase.MIGRATION_4_5, PosDatabase.MIGRATION_5_6, PosDatabase.MIGRATION_6_7, PosDatabase.MIGRATION_7_8, PosDatabase.MIGRATION_8_9)
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun outboxAndOfflineQueue_stateTransitionsPersistCleanly() = runBlocking {
        val saleEntity = OfflineSaleQueueEntity(
            localId = "loc_1",
            businessId = "biz_1",
            branchId = "br_1",
            receiptNumber = "RCP-OFF-001",
            idempotencyKey = "idem_off_001",
            transactionId = "tx_001",
            terminalId = "POS-01",
            localSequence = 1L,
            payloadVersion = 2,
            cashierUid = "uid_1",
            cashierName = "Amina",
            customerId = "",
            customerName = "Walk-in",
            subtotalMinor = 5000L,
            discountMinor = 0L,
            taxMinor = 900L,
            totalMinor = 5900L,
            paidMinor = 5900L,
            balanceMinor = 0L,
            costOfGoodsMinor = 3500L,
            paymentSummary = "CASH",
            itemsJson = "[]",
            paymentsJson = "[]",
            syncStatus = OfflineSyncStates.QUEUED,
            requestFingerprint = "fingerprint_offline_001"
        )
        db.offlineSaleQueueDao().upsert(saleEntity)

        val byIdempotency = db.offlineSaleQueueDao()
            .findByIdempotencyKey("biz_1", "idem_off_001")
        assertEquals("fingerprint_offline_001", byIdempotency?.requestFingerprint)
        assertEquals(null, db.offlineSaleQueueDao().findByIdempotencyKey("other_biz", "idem_off_001"))

        val pending = db.offlineSaleQueueDao().getPendingItems("biz_1")
        assertEquals(1, pending.size)
        assertEquals(OfflineSyncStates.QUEUED, pending.first().syncStatus)

        db.offlineSaleQueueDao().updateSyncState("loc_1", "biz_1", OfflineSyncStates.FAILED_RETRYABLE, 1, "Timeout")
        val retryPending = db.offlineSaleQueueDao().getPendingItems("biz_1")
        assertEquals(1, retryPending.size)
        assertEquals(1, retryPending.first().retryCount)

        db.offlineSaleQueueDao().updateSyncState("loc_1", "biz_1", OfflineSyncStates.VERIFIED, 1, "")
        assertTrue(db.offlineSaleQueueDao().getPendingItems("biz_1").isEmpty())
        db.offlineSaleQueueDao().updateSyncState(
            "loc_1",
            OfflineSyncStates.RECONCILIATION_REQUIRED,
            2,
            "Payment status unknown"
        )
        assertEquals(0, db.offlineSaleQueueDao().requeueForRetry("loc_1", "biz_1"))
        assertEquals(0, db.offlineSaleQueueDao().dismissResolvedItem("loc_1", "biz_1"))
        assertEquals(0, db.offlineSaleQueueDao().requeueForRetry("loc_1", "other_biz"))

        db.offlineSaleQueueDao().updateSyncState("loc_1", OfflineSyncStates.FAILED_RETRYABLE, 3, "Temporary error")
        assertEquals(1, db.offlineSaleQueueDao().requeueForRetry("loc_1", "biz_1"))
        assertEquals(OfflineSyncStates.QUEUED, db.offlineSaleQueueDao().getPendingItems("biz_1").single().syncStatus)
        db.offlineSaleQueueDao().markSynchronized("loc_1", "INV-001", 4)
        assertEquals(1, db.offlineSaleQueueDao().dismissResolvedItem("loc_1", "biz_1"))
        assertTrue(db.offlineSaleQueueDao().observeQueue("biz_1").first().isEmpty())

        val outboxEvent = OutboxEventEntity(
            id = "ob_1",
            businessId = "biz_1",
            branchId = "br_1",
            eventType = "SALE_QUEUED_OFFLINE",
            correlationId = "idem_off_001",
            payloadVersion = 1,
            payloadJson = "{\"receipt\":\"RCP-OFF-001\"}",
            status = OfflineSyncStates.QUEUED
        )
        db.outboxEventDao().upsert(outboxEvent)
        val outboxList = db.outboxEventDao().observeOutbox("biz_1").first()
        assertEquals(1, outboxList.size)
        assertEquals("SALE_QUEUED_OFFLINE", outboxList.first().eventType)
    }

    @Test
    fun outboxReplayOnlyRequeuesFailedEventsWithinTenant() = runBlocking {
        val dao = db.outboxEventDao()
        val deadLetter = OutboxEventEntity(
            id = "ob_dead_letter",
            businessId = "biz_1",
            branchId = "br_1",
            eventType = "SALE_COMPLETED",
            correlationId = "corr_retryable",
            payloadJson = "{}",
            status = OfflineSyncStates.DEAD_LETTER,
            retryCount = 3,
            lastError = "Timeout",
            nextAttemptEpochMs = Long.MAX_VALUE
        )
        val acknowledged = deadLetter.copy(id = "ob_acked", status = "ACKED")
        val otherTenant = deadLetter.copy(id = "ob_other_tenant", businessId = "biz_2")
        val automaticRetry = deadLetter.copy(id = "ob_automatic_retry", status = OfflineSyncStates.FAILED_RETRYABLE)
        val localEventDaoEvent = deadLetter.copy(
            id = "ob_local_event_dao",
            status = OfflineSyncStates.FAILED_PERMANENT,
            nextAttemptEpochMs = Long.MAX_VALUE
        )
        dao.upsert(deadLetter)
        dao.upsert(acknowledged)
        dao.upsert(otherTenant)
        dao.upsert(automaticRetry)
        dao.upsert(localEventDaoEvent)

        assertEquals(1, dao.replayForTenant("ob_dead_letter", "biz_1"))
        assertEquals(0, dao.replayForTenant("ob_acked", "biz_1"))
        assertEquals(0, dao.replayForTenant("ob_other_tenant", "biz_1"))
        assertEquals(0, dao.replayForTenant("ob_automatic_retry", "biz_1"))
        assertEquals(1, db.eventDao().requeueForReplay("ob_local_event_dao", "biz_1"))
        assertEquals(0, db.eventDao().requeueForReplay("ob_acked", "biz_1"))
        assertEquals(0, db.eventDao().requeueForReplay("ob_other_tenant", "biz_1"))
        assertEquals(0, db.eventDao().requeueForReplay("ob_automatic_retry", "biz_1"))

        val events = dao.observeOutbox("biz_1").first().associateBy { it.id }
        assertEquals(OfflineSyncStates.QUEUED, events.getValue("ob_dead_letter").status)
        assertEquals(0, events.getValue("ob_dead_letter").retryCount)
        assertEquals(0L, events.getValue("ob_dead_letter").nextAttemptEpochMs)
        assertEquals(OfflineSyncStates.QUEUED, events.getValue("ob_local_event_dao").status)
        assertEquals("ACKED", events.getValue("ob_acked").status)
    }

    @Test
    fun cachedProductStockDecrement_isScopedToBusinessAndBranch() = runBlocking {
        val dao = db.productCacheDao()
        dao.upsertAll(
            listOf(
                CachedProductEntity(
                    id = "prod_biz_a_branch_a",
                    businessId = "biz_a",
                    branchId = "branch_a",
                    name = "Water 1L",
                    sku = "WAT-1",
                    barcode = "620000000001",
                    category = "Beverages",
                    brand = "",
                    variantName = "",
                    unit = "Bottle",
                    purchasePriceMinor = 500L,
                    sellingPriceMinor = 1000L,
                    wholesalePriceMinor = 800L,
                    taxRateBps = 1800L,
                    stockQty = 10L,
                    minStockLevel = 2L,
                    batchNumber = "",
                    expiryDateIso = "",
                    isActive = true
                ),
                CachedProductEntity(
                    id = "prod_biz_a_branch_b",
                    businessId = "biz_a",
                    branchId = "branch_b",
                    name = "Water 1L",
                    sku = "WAT-1",
                    barcode = "620000000002",
                    category = "Beverages",
                    brand = "",
                    variantName = "",
                    unit = "Bottle",
                    purchasePriceMinor = 500L,
                    sellingPriceMinor = 1000L,
                    wholesalePriceMinor = 800L,
                    taxRateBps = 1800L,
                    stockQty = 12L,
                    minStockLevel = 2L,
                    batchNumber = "",
                    expiryDateIso = "",
                    isActive = true
                ),
                CachedProductEntity(
                    id = "prod_biz_b_branch_a",
                    businessId = "biz_b",
                    branchId = "branch_a",
                    name = "Water 1L",
                    sku = "WAT-1",
                    barcode = "620000000003",
                    category = "Beverages",
                    brand = "",
                    variantName = "",
                    unit = "Bottle",
                    purchasePriceMinor = 500L,
                    sellingPriceMinor = 1000L,
                    wholesalePriceMinor = 800L,
                    taxRateBps = 1800L,
                    stockQty = 20L,
                    minStockLevel = 2L,
                    batchNumber = "",
                    expiryDateIso = "",
                    isActive = true
                ),
                CachedProductEntity(
                    id = "prod_quarantined",
                    businessId = "biz_a",
                    branchId = "branch_a",
                    name = "Recalled Juice",
                    sku = "REC-01",
                    barcode = "620000000004",
                    category = "Beverages",
                    brand = "",
                    variantName = "",
                    unit = "Bottle",
                    purchasePriceMinor = 500L,
                    sellingPriceMinor = 1000L,
                    wholesalePriceMinor = 800L,
                    taxRateBps = 1800L,
                    stockQty = 5L,
                    minStockLevel = 2L,
                    batchNumber = "RECALL-1",
                    expiryDateIso = "",
                    isQuarantined = true,
                    isActive = true
                )
            )
        )

        val updatedRows = dao.decrementLocalStock(
            businessId = "biz_a",
            branchId = "branch_a",
            productId = "prod_biz_a_branch_a",
            qty = 3L
        )
        assertEquals(1, updatedRows)

        val businessA = dao.observeProducts("biz_a").first()
        assertEquals(7L, businessA.first { it.id == "prod_biz_a_branch_a" }.stockQty)
        assertEquals(12L, businessA.first { it.id == "prod_biz_a_branch_b" }.stockQty)

        val insufficientStockRows = dao.decrementLocalStock(
            businessId = "biz_a",
            branchId = "branch_a",
            productId = "prod_biz_a_branch_a",
            qty = 8L
        )
        assertEquals(0, insufficientStockRows)
        val afterInsufficientAttempt = dao.observeProducts("biz_a").first()
        assertEquals(7L, afterInsufficientAttempt.first { it.id == "prod_biz_a_branch_a" }.stockQty)

        val quarantinedRows = dao.decrementLocalStock(
            businessId = "biz_a",
            branchId = "branch_a",
            productId = "prod_quarantined",
            qty = 1L
        )
        assertEquals(0, quarantinedRows)
        val quarantined = dao.observeProducts("biz_a").first().first { it.id == "prod_quarantined" }
        assertEquals(5L, quarantined.stockQty)

        val businessB = dao.observeProducts("biz_b").first()
        assertEquals(20L, businessB.single().stockQty)
    }

    @Test
    fun offlineQueueAndStockReservation_rollBackAsOneTransaction() = runBlocking {
        val productDao = db.productCacheDao()
        productDao.upsertAll(
            listOf(
                CachedProductEntity(
                    id = "reserve_ok",
                    businessId = "biz_atomic",
                    branchId = "branch_atomic",
                    name = "Stock Available",
                    sku = "OK-1",
                    barcode = "620000000010",
                    category = "Test",
                    brand = "",
                    variantName = "",
                    unit = "Pcs",
                    purchasePriceMinor = 100L,
                    sellingPriceMinor = 200L,
                    wholesalePriceMinor = 150L,
                    taxRateBps = 0L,
                    stockQty = 10L,
                    minStockLevel = 1L,
                    batchNumber = "",
                    expiryDateIso = "",
                    isActive = true
                ),
                CachedProductEntity(
                    id = "reserve_short",
                    businessId = "biz_atomic",
                    branchId = "branch_atomic",
                    name = "Insufficient Stock",
                    sku = "SHORT-1",
                    barcode = "620000000011",
                    category = "Test",
                    brand = "",
                    variantName = "",
                    unit = "Pcs",
                    purchasePriceMinor = 100L,
                    sellingPriceMinor = 200L,
                    wholesalePriceMinor = 150L,
                    taxRateBps = 0L,
                    stockQty = 1L,
                    minStockLevel = 1L,
                    batchNumber = "",
                    expiryDateIso = "",
                    isActive = true
                )
            )
        )

        val queueEntry = OfflineSaleQueueEntity(
            localId = "atomic_queue_1",
            businessId = "biz_atomic",
            branchId = "branch_atomic",
            receiptNumber = "RCP-ATOMIC-001",
            idempotencyKey = "idem_atomic_001",
            transactionId = "idem_atomic_001",
            terminalId = "POS-01",
            localSequence = 1L,
            payloadVersion = 2,
            cashierUid = "uid_atomic",
            cashierName = "Cashier",
            customerId = "",
            customerName = "Walk-in",
            subtotalMinor = 1000L,
            discountMinor = 0L,
            taxMinor = 0L,
            totalMinor = 1000L,
            paidMinor = 1000L,
            balanceMinor = 0L,
            costOfGoodsMinor = 500L,
            paymentSummary = "CASH",
            itemsJson = "[]",
            paymentsJson = "[]",
            syncStatus = OfflineSyncStates.QUEUED
        )

        try {
            db.withTransaction {
                val first = productDao.decrementLocalStock("biz_atomic", "branch_atomic", "reserve_ok", 3L)
                check(first == 1) { "First stock reservation should succeed." }
                val second = productDao.decrementLocalStock("biz_atomic", "branch_atomic", "reserve_short", 2L)
                check(second == 1) { "Second stock reservation should fail and roll back." }
                db.offlineSaleQueueDao().upsert(queueEntry)
            }
        } catch (_: IllegalStateException) {
            // Expected: the second line cannot be reserved.
        }

        val remaining = productDao.observeProducts("biz_atomic").first()
        assertEquals(10L, remaining.first { it.id == "reserve_ok" }.stockQty)
        assertEquals(1L, remaining.first { it.id == "reserve_short" }.stockQty)
        assertTrue(db.offlineSaleQueueDao().observeQueue("biz_atomic").first().isEmpty())
    }

    @Test
    fun offlineQueueDuplicateRequest_reusesEntryWithoutReservingStockTwice() = runBlocking {
        val productDao = db.productCacheDao()
        val queueDao = db.offlineSaleQueueDao()
        productDao.upsertAll(
            listOf(
                CachedProductEntity(
                    id = "offline_idem_product",
                    businessId = "biz_idem",
                    branchId = "branch_idem",
                    name = "Notebook",
                    sku = "NOTE-1",
                    barcode = "620000000020",
                    category = "Stationery",
                    brand = "",
                    variantName = "",
                    unit = "Pcs",
                    purchasePriceMinor = 100L,
                    sellingPriceMinor = 200L,
                    wholesalePriceMinor = 150L,
                    taxRateBps = 0L,
                    stockQty = 10L,
                    minStockLevel = 1L,
                    batchNumber = "",
                    expiryDateIso = "",
                    isActive = true
                )
            )
        )
        val entry = OfflineSaleQueueEntity(
            localId = "offline_idem_entry",
            businessId = "biz_idem",
            branchId = "branch_idem",
            receiptNumber = "RCP-IDEM-001",
            idempotencyKey = "offline-idem-001",
            transactionId = "offline-idem-001",
            terminalId = "POS-01",
            localSequence = 1L,
            payloadVersion = 2,
            cashierUid = "uid_idem",
            cashierName = "Cashier",
            customerId = "",
            customerName = "Walk-in",
            subtotalMinor = 1000L,
            discountMinor = 0L,
            taxMinor = 0L,
            totalMinor = 1000L,
            paidMinor = 1000L,
            balanceMinor = 0L,
            costOfGoodsMinor = 500L,
            paymentSummary = "CASH",
            itemsJson = "[]",
            paymentsJson = "[]",
            syncStatus = OfflineSyncStates.QUEUED,
            requestFingerprint = "offline-fingerprint-001"
        )

        val first = db.withTransaction {
            val existing = queueDao.findByIdempotencyKey("biz_idem", entry.idempotencyKey)
            if (existing != null) {
                existing
            } else {
                val updated = productDao.decrementLocalStock("biz_idem", "branch_idem", "offline_idem_product", 3L)
                check(updated == 1)
                queueDao.upsert(entry)
                entry
            }
        }
        val replay = db.withTransaction {
            val existing = queueDao.findByIdempotencyKey("biz_idem", entry.idempotencyKey)
                ?: error("Expected persisted offline request.")
            check(existing.requestFingerprint == entry.requestFingerprint)
            existing
        }

        assertEquals(first.localId, replay.localId)
        assertEquals(7L, productDao.observeProducts("biz_idem").first().single().stockQty)
        assertEquals(1, queueDao.observeQueue("biz_idem").first().size)

        val mismatchedReplay = runCatching {
            db.withTransaction {
                val existing = queueDao.findByIdempotencyKey("biz_idem", entry.idempotencyKey)
                    ?: error("Expected persisted offline request.")
                check(existing.requestFingerprint == "different-payload")
            }
        }
        assertTrue(mismatchedReplay.isFailure)
        assertEquals(7L, productDao.observeProducts("biz_idem").first().single().stockQty)
    }

    @Test
    fun simulationScenarioDao_savesAndObservesEstimatesLocally() = runBlocking {
        db.simulationScenarioDao().upsert(
            SimulationScenarioEntity(
                id = "sim_1",
                businessId = "biz_1",
                name = "Expansion Test",
                scenarioType = "NEW_BRANCH",
                parametersJson = "{\"horizonDays\":90}",
                resultJson = "{\"baseNet\":45000}",
                createdByUid = "uid_1"
            )
        )
        val saved = db.simulationScenarioDao().observeScenarios("biz_1").first()
        assertEquals(1, saved.size)
        assertEquals("Expansion Test", saved.first().name)
    }

    @Test
    fun productDao_insertsUpdatesDeletesAndQueriesByBarcodeOrId() = runBlocking {
        val insertedId = db.productDao().insert(
            Product(
                name = "Kilimanjaro Drinking Water 1L",
                price = 1500.0,
                barcode = "6201234567890",
                stockQuantity = 24
            )
        ).toInt()

        val allProducts = db.productDao().observeAll().first()
        assertEquals(1, allProducts.size)
        assertEquals(insertedId, allProducts.first().id)

        val byId = db.productDao().getById(insertedId)
        assertEquals("Kilimanjaro Drinking Water 1L", byId?.name)
        assertEquals(byId, db.productDao().observeById(insertedId).first())

        val byBarcode = db.productDao().findByBarcode("6201234567890")
        assertEquals(1500.0, byBarcode?.price ?: 0.0, 0.001)
        assertEquals(24, byBarcode?.stockQuantity)
        assertEquals(byBarcode, db.productDao().observeByBarcode("6201234567890").first())

        val updatedProduct = byId!!.copy(price = 1750.0, stockQuantity = 30)
        db.productDao().update(updatedProduct)
        assertEquals(1750.0, db.productDao().getById(insertedId)?.price ?: 0.0, 0.001)
        assertEquals(30, db.productDao().getById(insertedId)?.stockQuantity)

        db.productDao().decrementStock(insertedId, 4)
        assertEquals(26, db.productDao().findByBarcode("6201234567890")?.stockQuantity)

        db.productDao().delete(updatedProduct.copy(stockQuantity = 26))
        assertEquals(null, db.productDao().getById(insertedId))

        val secondId = db.productDao().insert(
            Product(
                name = "Azam Mango Juice 500ml",
                sku = "AZM-500",
                price = 2000.0,
                barcode = "6209988776655",
                stockQuantity = 12,
                minStockLevel = 5
            )
        ).toInt()
        db.productDao().deleteById(secondId)
        assertTrue(db.productDao().observeAll().first().isEmpty())
    }

    @Test
    fun productDao_supportsSkuSearchAndStockLevelQueries() = runBlocking {
        val lowId = db.productDao().insert(
            Product(
                name = "Chai Tea Bags 50s",
                sku = "TEA-50",
                price = 3500.0,
                barcode = "6204441112220",
                stockQuantity = 3,
                minStockLevel = 5
            )
        ).toInt()
        val outId = db.productDao().insert(
            Product(
                name = "Cooking Oil 2L",
                sku = "OIL-2L",
                price = 9800.0,
                barcode = "6204441112221",
                stockQuantity = 0,
                minStockLevel = 4
            )
        ).toInt()
        db.productDao().insert(
            Product(
                name = "Mineral Water 500ml",
                sku = "WAT-500",
                price = 1000.0,
                barcode = "6204441112222",
                stockQuantity = 25,
                minStockLevel = 10
            )
        )

        assertEquals("Chai Tea Bags 50s", db.productDao().findBySku("TEA-50")?.name)
        assertEquals("Cooking Oil 2L", db.productDao().findByBarcodeOrSku("OIL-2L")?.name)
        assertEquals("Cooking Oil 2L", db.productDao().findByBarcodeOrSku("6204441112221")?.name)

        val searchResults = db.productDao().searchProducts("TEA-50").first()
        assertEquals(1, searchResults.size)
        assertEquals(lowId, searchResults.first().id)

        val lowStock = db.productDao().observeLowStock().first()
        assertEquals(2, lowStock.size)

        val outOfStock = db.productDao().observeOutOfStock().first()
        assertEquals(1, outOfStock.size)
        assertEquals(outId, outOfStock.first().id)

        db.productDao().adjustStock(outId, 6)
        assertEquals(6, db.productDao().getById(outId)?.stockQuantity)
        assertTrue(db.productDao().observeOutOfStock().first().isEmpty())

        db.productDao().updateStockLevel(lowId, 12, 6)
        val refreshedLow = db.productDao().getById(lowId)
        assertEquals(12, refreshedLow?.stockQuantity)
        assertEquals(6, refreshedLow?.minStockLevel)
        assertTrue(db.productDao().observeLowStock().first().isEmpty())
    }
    @Test
    fun cachedProduct_fixedTaxConfiguration_survivesRoomPersistence() = runBlocking {
        val product = CachedProductEntity(
            id = "fixed_tax_product",
            businessId = "biz_tax",
            branchId = "branch_tax",
            name = "Bottle with fixed levy",
            sku = "FIX-500",
            barcode = "620000000500",
            hsnCode = "2202.10",
            mrpMinor = 12000L,
            category = "Beverages",
            brand = "",
            variantName = "",
            unit = "Bottle",
            purchasePriceMinor = 4000L,
            sellingPriceMinor = 10000L,
            wholesalePriceMinor = 8000L,
            taxRateBps = 1800L,
            taxCalculationType = "FIXED_AMOUNT",
            fixedTaxMinorPerUnit = 500L,
            stockQty = 8L,
            minStockLevel = 2L,
            batchNumber = "",
            expiryDateIso = "",
            isActive = true
        )
        db.productCacheDao().upsertAll(listOf(product))

        val restored = db.productCacheDao().observeProducts("biz_tax").first().single()
        assertEquals("FIXED_AMOUNT", restored.taxCalculationType)
        assertEquals(500L, restored.fixedTaxMinorPerUnit)
        assertEquals("2202.10", restored.hsnCode)
        assertEquals(12000L, restored.mrpMinor)
    }

}
