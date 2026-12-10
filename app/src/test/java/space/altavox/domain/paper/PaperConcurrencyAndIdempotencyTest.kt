package space.altavox.domain.paper

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM concurrency & idempotency verification harness matching PaperRepository's
 * per-business Mutex + atomic allocation + idempotency-key contract (Scenarios D & E).
 */
class PaperConcurrencyAndIdempotencyTest {

    private class AtomicPaperPoolHarness(initialLots: List<PaperLotSnapshot>) {
        private val mutex = Mutex()
        private val lots = initialLots.associateBy { it.id }.toMutableMap()
        private val processedKeys = mutableMapOf<String, PaperLotAllocationResult>()

        suspend fun deductAtomically(
            idempotencyKey: String,
            sheetsNeeded: Long,
            strategy: PaperAllocationStrategy = PaperAllocationStrategy.FIFO
        ): Result<Pair<PaperLotAllocationResult, Boolean>> = mutex.withLock {
            processedKeys[idempotencyKey]?.let { existing ->
                return@withLock Result.success(existing to true)
            }
            val planResult = PaperCalculationEngine.planLotAllocation(
                lots = lots.values.toList(),
                sheetsNeeded = sheetsNeeded,
                strategy = strategy,
                preventNegativeStock = true
            )
            if (planResult.isFailure) return@withLock Result.failure(planResult.exceptionOrNull()!!)
            val plan = planResult.getOrThrow()
            for (slice in plan.slices) {
                val cur = lots[slice.lotId]!!
                val newRemaining = cur.remainingSheets - slice.sheetsTaken
                lots[slice.lotId] = cur.copy(
                    remainingSheets = newRemaining,
                    consumedSheets = cur.consumedSheets + slice.sheetsTaken,
                    status = if (newRemaining == 0L) PaperLotStatus.EXHAUSTED else PaperLotStatus.IN_USE
                )
            }
            processedKeys[idempotencyKey] = plan
            Result.success(plan to false)
        }

        fun totalRemaining(): Long = lots.values.sumOf { it.remainingSheets }
        fun lot(id: String): PaperLotSnapshot = lots.getValue(id)
    }

    @Test
    fun scenarioD_twoConcurrent300SheetJobsAgainst500SheetsOnlyOneSucceedsZeroNegativeStock() = runBlocking {
        val harness = AtomicPaperPoolHarness(
            listOf(
                PaperLotSnapshot(
                    id = "lot1", productId = "p1", lotNumber = "LOT-001",
                    purchasedSheets = 500L, remainingSheets = 500L, consumedSheets = 0L, wastedSheets = 0L,
                    totalCostMinor = 1_200_000L, purchaseDateEpochMs = 1000L, expiryOrReviewEpochMs = null,
                    status = PaperLotStatus.AVAILABLE
                )
            )
        )

        val jobs = (1..2).map { idx ->
            async(Dispatchers.Default) {
                harness.deductAtomically("job-$idx", 300L)
            }
        }
        val results = jobs.awaitAll()
        assertEquals(1, results.count { it.isSuccess })
        assertEquals(1, results.count { it.isFailure && it.exceptionOrNull() is InsufficientPaperStockException })
        assertEquals(200L, harness.totalRemaining())
        assertTrue(harness.lot("lot1").remainingSheets >= 0L)
    }

    @Test
    fun highContention20ParallelDeductionsNeverCauseNegativeStockOrOversell() = runBlocking {
        val harness = AtomicPaperPoolHarness(
            listOf(
                PaperLotSnapshot(
                    id = "lot1", productId = "p1", lotNumber = "LOT-001",
                    purchasedSheets = 500L, remainingSheets = 500L, consumedSheets = 0L, wastedSheets = 0L,
                    totalCostMinor = 1_200_000L, purchaseDateEpochMs = 1000L, expiryOrReviewEpochMs = null,
                    status = PaperLotStatus.AVAILABLE
                ),
                PaperLotSnapshot(
                    id = "lot2", productId = "p1", lotNumber = "LOT-002",
                    purchasedSheets = 500L, remainingSheets = 500L, consumedSheets = 0L, wastedSheets = 0L,
                    totalCostMinor = 1_250_000L, purchaseDateEpochMs = 2000L, expiryOrReviewEpochMs = null,
                    status = PaperLotStatus.AVAILABLE
                )
            )
        )

        // 20 parallel requests x 75 sheets = 1500 requested against 1000 available -> max 13 succeed (975 sheets), 7 fail cleanly, 25 sheets left
        val results = (1..20).map { i ->
            async(Dispatchers.Default) {
                harness.deductAtomically("batch-$i", 75L)
            }
        }.awaitAll()

        val succeeded = results.count { it.isSuccess }
        val failed = results.count { it.isFailure }
        assertEquals(13, succeeded)
        assertEquals(7, failed)
        assertEquals(25L, harness.totalRemaining())
        assertEquals(PaperLotStatus.EXHAUSTED, harness.lot("lot1").status)
        assertEquals(PaperLotStatus.IN_USE, harness.lot("lot2").status)
    }

    @Test
    fun scenarioE_duplicateSubmissionWithSameIdempotencyKeyDedupesCleanly() = runBlocking {
        val harness = AtomicPaperPoolHarness(
            listOf(
                PaperLotSnapshot(
                    id = "lot1", productId = "p1", lotNumber = "LOT-001",
                    purchasedSheets = 500L, remainingSheets = 500L, consumedSheets = 0L, wastedSheets = 0L,
                    totalCostMinor = 1_200_000L, purchaseDateEpochMs = 1000L, expiryOrReviewEpochMs = null,
                    status = PaperLotStatus.AVAILABLE
                )
            )
        )

        val first = harness.deductAtomically("service_order_42", 120L).getOrThrow()
        val retry = harness.deductAtomically("service_order_42", 120L).getOrThrow()

        assertEquals(false, first.second)
        assertEquals(true, retry.second)
        assertEquals(380L, harness.totalRemaining())
        assertEquals(first.first.totalAllocatedCostMinor, retry.first.totalAllocatedCostMinor)
    }
}
