package space.altavox.domain

import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.domain.engines.BusinessIntelligenceEngine
import space.altavox.domain.finance.CustomerIntelligenceEngine
import space.altavox.domain.inventory.InventoryIntelligenceEngine
import space.altavox.domain.model.Branch
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Expense
import space.altavox.domain.model.Product
import space.altavox.domain.model.Sale
import space.altavox.domain.search.GlobalSearchEngine
import space.altavox.domain.search.GlobalSearchRequest
import space.altavox.domain.search.SearchCategory
import space.altavox.domain.search.SearchPermissions
import java.util.Date
import kotlin.system.measureNanoTime

/**
 * Real JVM timing benchmark measuring 1,000-record dataset throughput across V2 Intelligence & Search engines.
 */
class V2PerformanceBenchmarkTest {

    @Test
    fun intelligenceEnginesProcess1000RecordsUnderBudget() {
        val nowMs = 1_750_000_000_000L
        val products = (1..1000).map { i ->
            Product(
                id = "p_$i",
                name = "Product $i",
                sku = "SKU-$i",
                branchId = if (i % 2 == 0) "b1" else "b2",
                stockQty = (i % 45 + 1).toLong(),
                minStockLevel = 5L,
                purchasePriceMinor = 1_000L,
                sellingPriceMinor = 1_800L,
                isActive = true
            )
        }
        val customers = (1..1000).map { i ->
            Customer(
                id = "c_$i",
                name = "Customer $i",
                phone = "+255700%06d".format(i),
                totalSpentMinor = 50_000L,
                visitCount = ((i % 6) + 1).toLong()
            )
        }
        val sales = (1..1000).map { i ->
            Sale(
                id = "s_$i",
                receiptNumber = "INV-$i",
                branchId = if (i % 2 == 0) "b1" else "b2",
                customerId = "c_${(i % 1000) + 1}",
                status = "COMPLETED",
                totalMinor = 18_000L,
                paidMinor = 18_000L,
                costOfGoodsMinor = 10_000L,
                items = listOf(
                    mapOf("productId" to "p_${(i % 1000) + 1}", "qty" to 10L, "netTotalMinor" to 18_000L, "unitCostMinor" to 1_000L)
                ),
                createdAt = Timestamp(Date(nowMs - (i % 45) * 86_400_000L))
            )
        }
        val expenses = (1..200).map { i ->
            Expense(id = "e_$i", category = "Utilities", amountMinor = 5_000L, createdAt = Timestamp(Date(nowMs - i * 86_400_000L)))
        }
        val branches = listOf(Branch(id = "b1", name = "HQ"), Branch(id = "b2", name = "Branch 2"))

        // Warm-up pass
        BusinessIntelligenceEngine.computeSnapshot(products, sales, expenses, customers, emptyList(), branches, "TZS", nowMs)

        val biNs = measureNanoTime {
            val snap = BusinessIntelligenceEngine.computeSnapshot(products, sales, expenses, customers, emptyList(), branches, "TZS", nowMs)
            assertEquals(1000, snap.completedSalesCount)
        }
        val invNs = measureNanoTime {
            val snap = InventoryIntelligenceEngine.analyze(products, sales, emptyList(), emptyList(), emptyList(), nowMs)
            assertEquals(1000, snap.totalActiveSkus)
        }
        val custNs = measureNanoTime {
            val snap = CustomerIntelligenceEngine.analyze(customers, sales, emptyList(), emptyList(), nowMs)
            assertEquals(1000, snap.totalCustomers)
        }
        val searchNs = measureNanoTime {
            val res = GlobalSearchEngine.search(
                GlobalSearchRequest(
                    query = "99",
                    category = SearchCategory.ALL,
                    activeBranchId = "b1",
                    permissions = SearchPermissions.fromMember(null, isPlatformAdmin = true),
                    limit = 20,
                    products = products,
                    customers = customers,
                    sales = sales,
                    expenses = expenses
                )
            )
            assertTrue(res.items.isNotEmpty())
        }

        val biMs = biNs / 1_000_000.0
        val invMs = invNs / 1_000_000.0
        val custMs = custNs / 1_000_000.0
        val searchMs = searchNs / 1_000_000.0
        println("BENCHMARK 1000-records: BI=${"%.2f".format(biMs)}ms, Inv=${"%.2f".format(invMs)}ms, Cust=${"%.2f".format(custMs)}ms, Search=${"%.2f".format(searchMs)}ms")

        assertTrue("BI engine exceeded 2000ms budget (${biMs}ms)", biMs < 2000.0)
        assertTrue("Inventory intelligence exceeded 2000ms budget (${invMs}ms)", invMs < 2000.0)
        assertTrue("Customer intelligence exceeded 2000ms budget (${custMs}ms)", custMs < 2000.0)
        assertTrue("Global Search exceeded 500ms budget (${searchMs}ms)", searchMs < 500.0)
    }
}
