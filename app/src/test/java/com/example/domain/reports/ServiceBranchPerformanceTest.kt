package com.example.domain.reports

import com.example.domain.model.RefundRecord
import com.example.domain.model.Sale
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceBranchPerformanceTest {

    @Test
    fun groupsServicePerformanceByBranchAndUtcDayAndAppliesRefunds() {
        val sales = listOf(
            Sale(
                id = "sale-a",
                branchId = "branch-a",
                status = "COMPLETED",
                createdAt = Timestamp(1_800_000_000L, 0),
                items = listOf(
                    mapOf("productId" to "service_copy", "name" to "Photocopy", "qty" to 4L,
                        "unitPriceMinor" to 500L, "netLineMinor" to 2_000L,
                        "unitCostMinor" to 100L, "inventoryTracked" to false),
                    mapOf("productId" to "stock-paper", "qty" to 2L, "unitPriceMinor" to 1000L,
                        "unitCostMinor" to 500L, "inventoryTracked" to true)
                )
            ),
            Sale(
                id = "sale-b",
                branchId = "branch-b",
                status = "COMPLETED",
                createdAt = Timestamp(1_800_000_000L, 0),
                items = listOf(
                    mapOf("productId" to "service_typing", "name" to "Typing", "qty" to 2L,
                        "unitPriceMinor" to 1_000L, "unitCostMinor" to 300L,
                        "inventoryTracked" to false)
                )
            )
        )
        val refunds = listOf(
            RefundRecord(
                id = "refund-a",
                saleId = "sale-a",
                amountMinor = 500L,
                returnedItems = listOf(
                    mapOf("productId" to "service_copy", "returnedQty" to 1L,
                        "unitPriceMinor" to 500L, "unitCostMinor" to 100L,
                        "inventoryTracked" to false)
                )
            )
        )

        val rows = VyaparReportBuilder.computeServiceBranchPerformance(sales, refunds)
        assertEquals(2, rows.size)

        val branchA = rows.single { it.branchId == "branch-a" }
        assertEquals(4L, branchA.serviceUnits)
        assertEquals(1L, branchA.refundedUnits)
        assertEquals(1, branchA.serviceCount)
        assertEquals(2_000L, branchA.grossRevenueMinor)
        assertEquals(500L, branchA.refundsMinor)
        assertEquals(1_500L, branchA.netRevenueMinor)
        assertEquals(300L, branchA.estimatedCostMinor)
        assertEquals(1_200L, branchA.grossProfitMinor)

        val branchB = rows.single { it.branchId == "branch-b" }
        assertEquals(2L, branchB.serviceUnits)
        assertEquals(2_000L, branchB.netRevenueMinor)
        assertEquals(600L, branchB.estimatedCostMinor)
        assertEquals(1_400L, branchB.grossProfitMinor)
        assertEquals(branchA.dayEpoch, branchB.dayEpoch)
    }

    @Test
    fun ignoresCancelledSalesAndStockOnlyLines() {
        val sales = listOf(
            Sale(
                id = "cancelled",
                branchId = "branch-a",
                status = "CANCELLED",
                createdAt = Timestamp(1_800_000_000L, 0),
                items = listOf(mapOf("productId" to "service_x", "qty" to 1L,
                    "unitPriceMinor" to 100L, "inventoryTracked" to false))
            ),
            Sale(
                id = "stock",
                branchId = "branch-a",
                status = "COMPLETED",
                createdAt = Timestamp(1_800_000_000L, 0),
                items = listOf(mapOf("productId" to "stock_x", "qty" to 2L,
                    "unitPriceMinor" to 100L, "inventoryTracked" to true))
            )
        )
        assertTrue(VyaparReportBuilder.computeServiceBranchPerformance(sales, emptyList()).isEmpty())
    }
}
