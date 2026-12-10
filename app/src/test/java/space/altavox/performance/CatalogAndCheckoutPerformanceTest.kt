package space.altavox.performance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.domain.analyst.AnalysisTableSpec
import space.altavox.domain.analyst.CsvAndGcsLoader
import space.altavox.domain.inventory.CatalogSearchIndex
import space.altavox.domain.model.Product
import java.util.Locale
import kotlin.system.measureNanoTime

class CatalogAndCheckoutPerformanceTest {

    @Test
    fun catalogSearchIndex_matchesNaiveFilterAndMeasuresJvmThroughputFor5000Products() {
        val categories = listOf("Beverages", "Electronics", "Groceries", "Hardware", "Pharmacy")
        val products = (1..5_000).map { idx ->
            Product(
                id = "prod_$idx",
                businessId = "biz_perf",
                branchId = "br_main",
                name = "Tanzania Highland Tea Pack $idx",
                sku = "SKU-${idx.toString().padStart(5, '0')}",
                barcode = "620000${idx.toString().padStart(6, '0')}",
                category = categories[idx % categories.size],
                sellingPriceMinor = 250_00L + idx
            )
        }
        val queries = listOf("tea", "499", "sku-012", "6200004", "pack 25", "")
        val index = CatalogSearchIndex.fromProducts(products)

        // Verify strict functional equivalence against unindexed baseline
        categories.plus("All").forEach { cat ->
            queries.forEach { q ->
                val clean = q.trim().lowercase(Locale.ROOT)
                val expected = products.filter { p ->
                    (cat == "All" || p.category == cat) &&
                        (clean.isEmpty() ||
                            p.name.lowercase(Locale.ROOT).contains(clean) ||
                            p.sku.lowercase(Locale.ROOT).contains(clean) ||
                            p.barcode.lowercase(Locale.ROOT).contains(clean))
                }
                val actual = index.filter(q, cat)
                assertEquals("Mismatch for query='$q', category='$cat'", expected, actual)
            }
        }

        // Warmup JVM JIT
        repeat(10) {
            index.filter("499", "All")
        }

        val indexedNs = measureNanoTime {
            repeat(25) { step ->
                index.filter(queries[step % queries.size], "All")
            }
        }
        val baselineNs = measureNanoTime {
            repeat(25) { step ->
                val clean = queries[step % queries.size].trim().lowercase(Locale.ROOT)
                products.filter { p ->
                    clean.isEmpty() ||
                        p.name.lowercase(Locale.ROOT).contains(clean) ||
                        p.sku.lowercase(Locale.ROOT).contains(clean) ||
                        p.barcode.lowercase(Locale.ROOT).contains(clean)
                }
            }
        }

        val indexedMs = indexedNs / 1_000_000.0
        val baselineMs = baselineNs / 1_000_000.0
        println("JVM_BENCHMARK CatalogSearchIndex(5000x25): indexed=${"%.2f".format(Locale.US, indexedMs)}ms baseline=${"%.2f".format(Locale.US, baselineMs)}ms")
        assertTrue("25 indexed filter passes over 5000 products should finish within 2000ms (actual=$indexedMs ms)", indexedMs < 2000.0)
    }

    @Test
    fun csvExportBuild_exports2000AnalyzedRowsCleanlyInJvm() {
        val spec = AnalysisTableSpec(
            title = "Perf Table 2000",
            headers = listOf("sku", "name", "qty", "revenue"),
            rows = (1..2_000).map { i ->
                listOf("SKU-$i", "Item $i, Grade A", "${i % 50}", "${i * 1500}.00")
            }
        )
        var csv = ""
        val exportNs = measureNanoTime {
            csv = CsvAndGcsLoader.buildCsvForAnalysisTable(spec)
        }
        val exportMs = exportNs / 1_000_000.0
        val lineCount = csv.trimEnd().lines().size
        println("JVM_BENCHMARK CsvExport(2000_rows): elapsed=${"%.2f".format(Locale.US, exportMs)}ms lines=$lineCount")
        assertEquals(2_001, lineCount)
        assertTrue(exportMs < 2000.0)
    }
}
