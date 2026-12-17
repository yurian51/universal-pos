package space.altavox.domain.reports

import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.Business
import space.altavox.domain.model.RefundRecord
import space.altavox.domain.model.Sale
import space.altavox.ui.BusinessSuiteUiState
import space.altavox.ui.PosUiState
import java.time.Instant

class DailyAndMonthlySalesReportTest {

    private fun ts(isoUtc: String): Timestamp {
        val instant = Instant.parse(isoUtc)
        return Timestamp(instant.epochSecond, instant.nano)
    }

    private fun testState(): PosUiState = PosUiState(
        activeBusiness = Business(
            id = "biz-1",
            name = "Karibu Stationery",
            currency = "TZS",
            timezone = "Africa/Dar_es_Salaam",
            dateFormat = "DD/MM/YYYY"
        )
    )

    private fun sampleSales(): List<Sale> = listOf(
        // 2026-03-01 13:00 EAT (UTC+3)
        Sale(
            id = "s1",
            receiptNumber = "RCP-001",
            status = "COMPLETED",
            totalMinor = 10_000L,
            discountMinor = 500L,
            taxMinor = 1_525L,
            refundedMinor = 0L,
            paidMinor = 10_000L,
            paymentStatus = "PAID",
            paymentSummary = "CASH",
            costOfGoodsMinor = 6_000L,
            items = listOf(mapOf("productId" to "p1", "qty" to 2L)),
            createdAt = ts("2026-03-01T10:00:00Z")
        ),
        // Excluded statuses
        Sale(id = "s2", status = "VOIDED", totalMinor = 99_000L, createdAt = ts("2026-03-01T11:00:00Z")),
        Sale(id = "s3", status = "CANCELLED", totalMinor = 50_000L, createdAt = ts("2026-03-01T12:00:00Z")),
        Sale(id = "s4", status = "QUOTATION", totalMinor = 25_000L, createdAt = ts("2026-03-01T13:00:00Z")),
        // 2026-03-02 01:30 EAT (UTC midnight boundary rollover from 2026-03-01!)
        Sale(
            id = "s5",
            receiptNumber = "RCP-002",
            status = "COMPLETED",
            totalMinor = 2_300L,
            paidMinor = 1_900L,
            balanceMinor = 400L,
            paymentStatus = "PARTIALLY_PAID",
            paymentSummary = "CASH + CUSTOMER_CREDIT",
            costOfGoodsMinor = 1_500L,
            items = listOf(mapOf("productId" to "p2", "qty" to 1L)),
            createdAt = ts("2026-03-01T22:30:00Z")
        ),
        // Full credit sale on 2026-03-02
        Sale(
            id = "s6",
            receiptNumber = "RCP-003",
            status = "COMPLETED",
            totalMinor = 5_000L,
            paidMinor = 0L,
            dueAmountMinor = 5_000L,
            paymentStatus = "UNPAID",
            paymentSummary = "CUSTOMER_CREDIT",
            costOfGoodsMinor = 3_000L,
            items = listOf(mapOf("productId" to "p3", "qty" to 2L)),
            createdAt = ts("2026-03-02T09:00:00Z")
        ),
        // Cash overpayment with change due (15,000 total, 20,000 tendered -> collected must be 15,000)
        Sale(
            id = "s7",
            receiptNumber = "RCP-004",
            status = "COMPLETED",
            totalMinor = 15_000L,
            paidMinor = 20_000L,
            balanceMinor = 0L,
            paymentStatus = "PAID",
            paymentSummary = "CASH",
            costOfGoodsMinor = 9_000L,
            items = listOf(mapOf("productId" to "p1", "qty" to 3L)),
            createdAt = ts("2026-03-02T14:00:00Z")
        ),
        // Partially refunded sale on 2026-04-05
        Sale(
            id = "s8",
            receiptNumber = "RCP-005",
            status = "PARTIALLY_REFUNDED",
            totalMinor = 12_000L,
            refundedMinor = 4_000L,
            paidMinor = 8_000L,
            paymentStatus = "PAID",
            paymentSummary = "CASH",
            costOfGoodsMinor = 6_000L,
            items = listOf(mapOf("productId" to "p1", "qty" to 3L)),
            createdAt = ts("2026-04-05T08:00:00Z")
        ),
        // Fully refunded sale on 2026-04-05
        Sale(
            id = "s9",
            receiptNumber = "RCP-006",
            status = "REFUNDED",
            totalMinor = 5_000L,
            refundedMinor = 5_000L,
            paidMinor = 0L,
            paymentStatus = "REFUNDED",
            paymentSummary = "CASH",
            costOfGoodsMinor = 3_000L,
            items = listOf(mapOf("productId" to "p2", "qty" to 1L)),
            createdAt = ts("2026-04-05T10:00:00Z")
        )
    )

    private fun sampleRefunds(): List<RefundRecord> = listOf(
        RefundRecord(
            id = "r1",
            saleId = "s8",
            amountMinor = 4_000L,
            returnedItems = listOf(
                mapOf("disposition" to "SELLABLE", "unitCostMinor" to 2_000L, "returnedQty" to 1L),
                mapOf("disposition" to "DAMAGED", "unitCostMinor" to 500L, "returnedQty" to 1L)
            )
        ),
        RefundRecord(
            id = "r2",
            saleId = "s9",
            amountMinor = 5_000L,
            returnedItems = listOf(
                mapOf("disposition" to "SELLABLE", "unitCostMinor" to 3_000L, "returnedQty" to 1L)
            )
        )
    )

    @Test
    fun `daily aggregation honors Dar es Salaam timezone excludes non-sales and separates credit from collected`() {
        val summaries = UniversalReportBuilder.aggregateSalesByPeriod(
            sales = sampleSales(),
            refunds = sampleRefunds(),
            granularity = SalesPeriodGranularity.DAILY,
            timezoneId = "Africa/Dar_es_Salaam",
            dateFormat = "DD/MM/YYYY",
            isSwahili = false
        )

        // Newest-first ordering across 3 local days
        assertEquals(listOf("2026-04-05", "2026-03-02", "2026-03-01"), summaries.map { it.periodKey })

        val apr5 = summaries[0]
        val mar2 = summaries[1]
        val mar1 = summaries[2]

        // Day 1: 2026-03-01
        assertEquals("01/03/2026", mar1.label)
        assertEquals(1, mar1.receiptsCount)
        assertEquals(2L, mar1.unitsSold)
        assertEquals(10_000L, mar1.grossSalesMinor)
        assertEquals(500L, mar1.discountMinor)
        assertEquals(1_525L, mar1.taxMinor)
        assertEquals(0L, mar1.refundedMinor)
        assertEquals(10_000L, mar1.netSalesMinor)
        assertEquals(10_000L, mar1.collectedMinor)
        assertEquals(0L, mar1.creditUnpaidMinor)
        assertEquals(6_000L, mar1.cogsMinor)
        assertEquals(4_000L, mar1.grossProfitMinor)
        assertEquals(10_000L, mar1.avgBasketMinor)
        assertEquals(4_000, mar1.marginBps)
        assertNull(mar1.changeBpsVsPrevious)

        // Day 2: 2026-03-02 (includes 2026-03-01T22:30:00Z partial credit rollover)
        assertEquals("02/03/2026", mar2.label)
        assertEquals(3, mar2.receiptsCount)
        assertEquals(6L, mar2.unitsSold)
        assertEquals(22_300L, mar2.netSalesMinor)
        assertEquals(16_900L, mar2.collectedMinor) // 1,900 + 0 + 15,000 (change 5,000 excluded)
        assertEquals(5_400L, mar2.creditUnpaidMinor) // 400 + 5,000 + 0
        assertEquals(13_500L, mar2.cogsMinor)
        assertEquals(8_800L, mar2.grossProfitMinor)
        assertEquals(7_433L, mar2.avgBasketMinor)
        assertEquals(12_300, mar2.changeBpsVsPrevious)

        // Day 3: 2026-04-05 (sellable returned COGS deducted, damaged COGS retained)
        assertEquals("05/04/2026", apr5.label)
        assertEquals(2, apr5.receiptsCount)
        assertEquals(4L, apr5.unitsSold)
        assertEquals(17_000L, apr5.grossSalesMinor)
        assertEquals(9_000L, apr5.refundedMinor)
        assertEquals(8_000L, apr5.netSalesMinor)
        assertEquals(8_000L, apr5.collectedMinor)
        assertEquals(0L, apr5.creditUnpaidMinor)
        assertEquals(4_000L, apr5.cogsMinor) // 9,000 raw - 5,000 sellable returned
        assertEquals(4_000L, apr5.grossProfitMinor)
        assertEquals(4_000L, apr5.avgBasketMinor)
        assertEquals(-6_413, apr5.changeBpsVsPrevious)
    }

    @Test
    fun `monthly report formats Swahili headers month labels KPIs and chronological trend`() {
        val state = testState().copy(refunds = sampleRefunds())
        val report = UniversalReportBuilder.buildReport(
            type = BusinessReportType.MONTHLY_SALES_DETAILED,
            state = state,
            suite = BusinessSuiteUiState(),
            filteredSales = sampleSales(),
            isSwahili = true
        )

        assertEquals(BusinessReportType.MONTHLY_SALES_DETAILED.titleSw, report.title)
        assertEquals(13, report.headers.size)
        assertEquals("Mwezi", report.headers[0])
        assertEquals("Mauzo Halisi", report.headers[6])
        assertEquals("Imekusanywa", report.headers[7])
        assertEquals("Deni / Mkopo", report.headers[8])
        assertEquals("Mwelekeo", report.headers[12])

        assertEquals(2, report.rows.size)
        // Newest-first: Apr 2026 then Mac 2026
        assertEquals("Apr 2026", report.rows[0][0])
        assertEquals(MoneyFormatter.format(8_000L, "TZS"), report.rows[0][6])
        assertEquals("-75.2%", report.rows[0][12])

        assertEquals("Mac 2026", report.rows[1][0])
        assertEquals(MoneyFormatter.format(32_300L, "TZS"), report.rows[1][6])
        assertEquals(MoneyFormatter.format(26_900L, "TZS"), report.rows[1][7])
        assertEquals(MoneyFormatter.format(5_400L, "TZS"), report.rows[1][8])
        assertEquals("—", report.rows[1][12])

        assertEquals("JUMLA (2)", report.totalsRow[0])
        assertEquals("6", report.totalsRow[1])
        assertEquals("12", report.totalsRow[2])
        assertEquals(MoneyFormatter.format(40_300L, "TZS"), report.totalsRow[6])
        assertEquals(MoneyFormatter.format(34_900L, "TZS"), report.totalsRow[7])
        assertEquals(MoneyFormatter.format(5_400L, "TZS"), report.totalsRow[8])

        assertEquals(6, report.kpis.size)
        assertEquals("Mauzo Halisi", report.kpis[0].first)
        assertEquals("Zilizokusanywa", report.kpis[1].first)
        assertEquals("Madeni ya Mauzo", report.kpis[2].first)
        assertEquals("Wastani / Mwezi", report.kpis[4].first)
        assertEquals("Mwezi Bora", report.kpis[5].first)
        assertTrue(report.kpis[5].second.contains("Mac 2026"))
    }

    @Test
    fun `empty sales report avoids divide by zero and shows dash for best period`() {
        val report = UniversalReportBuilder.buildReport(
            type = BusinessReportType.DAILY_SALES_DETAILED,
            state = testState(),
            suite = BusinessSuiteUiState(),
            filteredSales = emptyList(),
            isSwahili = false
        )

        assertTrue(report.rows.isEmpty())
        assertTrue(report.totalsRow.isEmpty())
        assertEquals(13, report.headers.size)
        assertEquals(6, report.kpis.size)
        assertEquals("Best Day", report.kpis[5].first)
        assertEquals("—", report.kpis[5].second)
    }

    @Test
    fun `unknown timestamp sales are placed last and do not distort trend baseline`() {
        val sales = listOf(
            Sale(
                id = "u1",
                status = "COMPLETED",
                totalMinor = 5_000L,
                paidMinor = 5_000L,
                paymentStatus = "PAID",
                createdAt = null
            ),
            Sale(
                id = "d1",
                status = "COMPLETED",
                totalMinor = 10_000L,
                paidMinor = 10_000L,
                paymentStatus = "PAID",
                createdAt = ts("2026-03-01T10:00:00Z")
            )
        )
        val summaries = UniversalReportBuilder.aggregateSalesByPeriod(
            sales = sales,
            refunds = emptyList(),
            granularity = SalesPeriodGranularity.DAILY,
            isSwahili = true
        )

        assertEquals(listOf("2026-03-01", "0000-00-00"), summaries.map { it.periodKey })
        assertNull(summaries[0].changeBpsVsPrevious)
        assertEquals("Haijulikani", summaries[1].label)
        assertNull(summaries[1].changeBpsVsPrevious)
    }
}
