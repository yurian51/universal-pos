package space.altavox.ui

import com.google.firebase.Timestamp
import java.util.Calendar
import java.util.Date
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import space.altavox.data.local.CachedStockTransferEntity
import space.altavox.data.local.OfflineSaleQueueEntity
import space.altavox.data.local.OfflineSyncStates
import space.altavox.domain.model.Branch
import space.altavox.domain.model.Business
import space.altavox.domain.model.CashSession
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Expense
import space.altavox.domain.model.NotificationSeverity
import space.altavox.domain.model.PaymentRecord
import space.altavox.domain.model.Product
import space.altavox.domain.model.Sale
import space.altavox.domain.model.StockTransferRequest
import space.altavox.domain.model.StockTransferStatus
import space.altavox.domain.model.Supplier

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PosViewModelDelegatesTest {

    @Test
    fun `computeDashboardMetrics separates receivables payables expenses and today sales accurately`() {
        val tz = TimeZone.getTimeZone("Africa/Dar_es_Salaam")
        val nowCal = Calendar.getInstance(tz).apply {
            set(2026, Calendar.JUNE, 15, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val yesterdayCal = (nowCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }

        val business = Business(id = "b1", name = "Kariakoo Shop", timezone = "Africa/Dar_es_Salaam")
        val branch = Branch(id = "br1", name = "Main")
        val products = listOf(
            Product(id = "p1", name = "A4 Ream", stockQty = 2L, minStockLevel = 5L, purchasePriceMinor = 10_000L, isActive = true),
            Product(id = "p2", name = "Toner", stockQty = 0L, minStockLevel = 3L, purchasePriceMinor = 25_000L, isActive = true),
            Product(id = "srv1", name = "Photocopy", stockQty = 0L, minStockLevel = 0L, isActive = true, itemType = "SERVICE")
        )
        val sales = listOf(
            Sale(
                id = "s1",
                branchId = "br1",
                status = "COMPLETED",
                totalMinor = 50_000L,
                costOfGoodsMinor = 30_000L,
                customerName = "Amina",
                paymentSummary = "CASH + M-PESA",
                dueAmountMinor = 10_000L,
                dueDateIso = "2026-06-10",
                createdAt = Timestamp(Date(nowCal.timeInMillis)),
                items = listOf(mapOf("productId" to "p1", "name" to "A4 Ream", "qty" to 2L, "netLineMinor" to 50_000L))
            ),
            Sale(
                id = "s2",
                branchId = "br1",
                status = "COMPLETED",
                totalMinor = 20_000L,
                costOfGoodsMinor = 12_000L,
                createdAt = Timestamp(Date(yesterdayCal.timeInMillis))
            ),
            Sale(
                id = "s3",
                branchId = "br1",
                status = "VOIDED",
                totalMinor = 999_000L,
                createdAt = Timestamp(Date(nowCal.timeInMillis))
            )
        )
        val expenses = listOf(
            Expense(id = "e1", category = "Rent", amountMinor = 5_000L, createdAt = Timestamp(Date(nowCal.timeInMillis)))
        )
        val customers = listOf(Customer(id = "c1", name = "Amina", outstandingBalanceMinor = 10_000L))
        val suppliers = listOf(Supplier(id = "sup1", name = "PaperCo", outstandingBalanceMinor = 4_000L))

        val metrics = PosDashboardMetricsCalculator.computeDashboardMetrics(
            business = business,
            branches = listOf(branch),
            products = products,
            sales = sales,
            expenses = expenses,
            customers = customers,
            suppliers = suppliers,
            nowMillis = nowCal.timeInMillis
        )

        assertEquals(50_000L, metrics.todaySalesMinor)
        assertEquals(1, metrics.todayTransactionCount)
        assertEquals(20_000L, metrics.yesterdaySalesMinor)
        assertEquals(1, metrics.yesterdayTransactionCount)
        assertEquals(2, metrics.transactionCount)
        assertEquals(28_000L, metrics.grossProfitMinor) // (50k+20k) - (30k+12k)
        assertEquals(23_000L, metrics.netProfitMinor)   // 28k - 5k
        assertEquals(10_000L, metrics.receivablesMinor)
        assertEquals(4_000L, metrics.payablesMinor)
        assertEquals(1, metrics.overdueCreditSalesCount)
        assertEquals(1, metrics.lowStockProducts.size)
        assertEquals(1, metrics.outOfStockProducts.size)
        assertEquals(20_000L, metrics.inventoryValuationMinor)
        assertEquals(14, metrics.peakHourToday)
    }

    @Test
    fun `computeNotifications flags critical out-of-stock warning low-stock and offline sync items`() {
        val notifications = PosDashboardMetricsCalculator.computeNotifications(
            products = listOf(
                Product(id = "p1", stockQty = 0L, minStockLevel = 2L, isActive = true),
                Product(id = "p2", stockQty = 2L, minStockLevel = 5L, isActive = true)
            ),
            offlineQueue = listOf(
                OfflineSaleQueueEntity(
                    localId = "q1",
                    businessId = "b1",
                    branchId = "br1",
                    receiptNumber = "INV-0001",
                    idempotencyKey = "k1",
                    cashierUid = "u1",
                    cashierName = "Owner",
                    customerId = "",
                    customerName = "Walk-in",
                    subtotalMinor = 10_000L,
                    discountMinor = 0L,
                    taxMinor = 0L,
                    totalMinor = 10_000L,
                    paidMinor = 10_000L,
                    balanceMinor = 0L,
                    costOfGoodsMinor = 6_000L,
                    paymentSummary = "CASH",
                    itemsJson = "[]",
                    paymentsJson = "[]",
                    syncStatus = OfflineSyncStates.QUEUED
                )
            ),
            payments = listOf(PaymentRecord(id = "pay1", status = "PENDING_VERIFICATION")),
            cashSessions = listOf(CashSession(id = "cs1", status = "CLOSED", varianceMinor = -500L))
        )

        assertTrue(notifications.any { it.id == "notif_out_stock" && it.severity == NotificationSeverity.CRITICAL })
        assertTrue(notifications.any { it.id == "notif_low_stock" && it.severity == NotificationSeverity.WARNING })
        assertTrue(notifications.any { it.id == "notif_offline_sync" && it.severity == NotificationSeverity.INFO })
        assertTrue(notifications.any { it.id == "notif_pay_recon" && it.severity == NotificationSeverity.WARNING })
        assertTrue(notifications.any { it.id == "notif_cash_variance" && it.severity == NotificationSeverity.INFO })
    }

    @Test
    fun `mergeTransfers keeps queued local transfers ahead of missing remote and tolerates malformed itemsJson`() {
        val queuedLocal = CachedStockTransferEntity(
            id = "local_only",
            businessId = "b1",
            ownerId = "u1",
            transferNumber = "TRF-LOCAL",
            sourceBranchId = "br1",
            sourceBranchName = "Main",
            sourceWarehouseId = "",
            targetBranchId = "br2",
            targetBranchName = "West",
            targetWarehouseId = "",
            status = StockTransferStatus.REQUESTED,
            itemsJson = "not-valid-json",
            totalRequestedQty = 5L,
            totalDispatchedQty = 0L,
            totalReceivedQty = 0L,
            reason = "Restock",
            notes = "",
            discrepancyNote = "",
            requestedByUid = "u1",
            requestedByName = "Owner",
            approvedByUid = "",
            approvedByName = "",
            dispatchedByUid = "",
            dispatchedByName = "",
            receivedByUid = "",
            receivedByName = "",
            cancelledOrRejectedByUid = "",
            cancelledOrRejectedByName = "",
            requestedEpochMs = 2_000L,
            dispatchedEpochMs = 0L,
            receivedEpochMs = 0L,
            syncStatus = OfflineSyncStates.QUEUED,
            updatedEpochMs = 2_000L
        )
        val matchingQueued = queuedLocal.copy(id = "shared", transferNumber = "TRF-STALE", requestedEpochMs = 1_000L)
        val remote = listOf(
            StockTransferRequest(
                id = "shared",
                transferNumber = "TRF-REMOTE",
                requestedEpochMs = 1_500L
            )
        )

        val merged = PosStockTransferDelegate.mergeTransfers(
            remote = remote,
            cached = listOf(queuedLocal, matchingQueued),
            isOfflineMode = false
        )

        assertEquals(listOf("local_only", "shared"), merged.map { it.id })
        assertEquals("TRF-REMOTE", merged.last().transferNumber)
        assertTrue(merged.first().items.isEmpty())
    }
}
