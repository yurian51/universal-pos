package space.altavox.domain.analyst

import org.junit.Assert.assertEquals
import org.junit.Test

class CsvExportHelperTest {

    @Test
    fun buildCsvForAnalysisTable_escapesSpecialCharactersAndExportsAllRows() {
        val rows = (1..25).map { idx ->
            listOf("Item \"$idx\", Special", (idx * 100).toString(), "Line1\nLine2")
        }
        val spec = AnalysisTableSpec(
            title = "Top Products / 2026!",
            headers = listOf("Product, Name", "Revenue", "Notes"),
            rows = rows
        )

        val csv = CsvAndGcsLoader.buildCsvForAnalysisTable(spec)
        val lines = csv.trimEnd().split('\n').map { it.trimEnd('\r') }

        // Header + 25 rows (each row has one embedded newline inside quotes, so split carefully via parseCsvText round-trip)
        val reparsed = CsvAndGcsLoader.parseCsvText(csv, "exported", "LOCAL_CSV")
        assertEquals(listOf("Product, Name", "Revenue", "Notes"), reparsed.headers)
        assertEquals(25, reparsed.rows.size)
        assertEquals("Item \"1\", Special", reparsed.rows[0][0])
        assertEquals("100", reparsed.rows[0][1])
        assertEquals("Line1\nLine2", reparsed.rows[0][2])
        assertEquals("Item \"25\", Special", reparsed.rows[24][0])
        assertEquals("2500", reparsed.rows[24][1])
        assertEquals("top_products_2026.csv", CsvAndGcsLoader.buildSafeCsvFileName(spec.title))
    }

    @Test
    fun buildCsvForAnalystTable_roundTripsThroughParser() {
        val table = AnalystTable(
            name = "pos_sales",
            sourceType = "POS_LIVE",
            headers = listOf("receipt", "customer", "total"),
            rows = listOf(
                listOf("INV-001", "Asha, Store", "15000.00"),
                listOf("INV-002", "Juma \"Pro\"", "2500.50")
            )
        )

        val csv = CsvAndGcsLoader.buildCsvForAnalystTable(table)
        val reparsed = CsvAndGcsLoader.parseCsvText(csv, "pos_sales", "LOCAL_CSV")

        assertEquals(table.headers, reparsed.headers)
        assertEquals(table.rows, reparsed.rows)
        assertEquals("pos_sales.csv", CsvAndGcsLoader.buildSafeCsvFileName("pos_sales.csv"))
    }
}
