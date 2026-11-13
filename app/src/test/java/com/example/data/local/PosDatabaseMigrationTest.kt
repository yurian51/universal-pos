package com.example.data.local

import android.content.Context
import androidx.room.Room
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
@Config(sdk = [36])
class PosDatabaseMigrationTest {

    private lateinit var db: PosDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, PosDatabase::class.java)
            .allowMainThreadQueries()
            .addMigrations(PosDatabase.MIGRATION_2_3)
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
            syncStatus = OfflineSyncStates.QUEUED
        )
        db.offlineSaleQueueDao().upsert(saleEntity)

        val pending = db.offlineSaleQueueDao().getPendingItems("biz_1")
        assertEquals(1, pending.size)
        assertEquals(OfflineSyncStates.QUEUED, pending.first().syncStatus)

        db.offlineSaleQueueDao().updateSyncState("loc_1", OfflineSyncStates.FAILED_RETRYABLE, 1, "Timeout")
        val retryPending = db.offlineSaleQueueDao().getPendingItems("biz_1")
        assertEquals(1, retryPending.size)
        assertEquals(1, retryPending.first().retryCount)

        db.offlineSaleQueueDao().updateSyncState("loc_1", OfflineSyncStates.VERIFIED, 1, "")
        assertTrue(db.offlineSaleQueueDao().getPendingItems("biz_1").isEmpty())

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
}
