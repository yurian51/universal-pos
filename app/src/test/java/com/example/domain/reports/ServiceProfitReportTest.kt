package com.example.domain.reports

import com.example.domain.model.RefundRecord
import com.example.domain.model.Sale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceProfitReportTest {

    @Test
    fun aggregatesServiceRevenueRefundsAndEstimatedDirectCosts() {
        val sales = listOf(
            Sale(
                id = "sale-1",
                status = "COMPLETED",
                items = listOf(
                    mapOf(
                        "productId" to "service-copy",
                        "name" to "Photocopy A4",
                        "qty" to 3L,
                        "unitPriceMinor" to 1_000L,
                        "unitCostMinor" to 250L,
                        "netLineMinor" to 2_700L,
                        "inventoryTracked" to false
                    ),
                    mapOf(
                        "productId" to "stock-paper",
                        "name" to "Paper ream",
                        "qty" to 1L,
                        "unitPriceMinor" to 2_000L,
                        "unitCostMinor" to 1_200L,
                        "netLineMinor" to 2_000L,
                        "inventoryTracked" to true
                    )
                )
            )
        )
        val refunds = listOf(
            RefundRecord(
                id = "refund-1",
                saleId = "sale-1",
                returnedItems = listOf(
                    mapOf(
                        "productId" to "service-copy",
                        "name" to "Photocopy A4",
                        "returnedQty" to 1L,
                        "unitPriceMinor" to 900L,
                        "unitCostMinor" to 250L,
                        "inventoryTracked" to false
                    )
                )
            )
        )

        val row = VyaparReportBuilder.computeServiceProfitLoss(sales, refunds).single()
        assertEquals("copy", row.serviceId)
        assertEquals("Photocopy A4", row.serviceName)
        assertEquals(3L, row.quantitySold)
        assertEquals(1L, row.quantityRefunded)
        assertEquals(2_700L, row.grossRevenueMinor)
        assertEquals(900L, row.refundsMinor)
        assertEquals(1_800L, row.netRevenueMinor)
        assertEquals(500L, row.estimatedCostMinor)
        assertEquals(1_300L, row.grossProfitMinor)
        assertTrue(row.marginPct > 72.2 && row.marginPct < 72.3)
    }

    @Test
    fun ignoresStockLinesAndCancelledOrHeldSales() {
        val sales = listOf(
            Sale(
                id = "sale-cancelled",
                status = "CANCELLED",
                items = listOf(
                    mapOf("productId" to "service-x", "name" to "Typing", "qty" to 1L, "unitPriceMinor" to 500L, "inventoryTracked" to false)
                )
            ),
            Sale(
                id = "sale-stock",
                status = "COMPLETED",
                items = listOf(
                    mapOf("productId" to "stock-x", "name" to "Notebook", "qty" to 2L, "unitPriceMinor" to 100L, "inventoryTracked" to true)
                )
            )
        )
        assertTrue(VyaparReportBuilder.computeServiceProfitLoss(sales, emptyList()).isEmpty())
    }
}
