package space.altavox.domain.ai

import org.junit.Assert.assertTrue
import org.junit.Test

class CsvDatasetAnalyzerTest {
    @Test
    fun calculatesNumericStatisticsAcrossAllRowsAndCategoryFrequencies() {
        val dataset = CsvDatasetParser.parse(
            "product,amount\nPen,100\nPen,250\nBook,150\n"
        )
        val summary = CsvDatasetAnalyzer.summarize(dataset)
        assertTrue(summary.contains("Dataset dimensions: 3 rows × 2 columns."))
        assertTrue(summary.contains("sum=500.00"))
        assertTrue(summary.contains("average=166.67"))
        assertTrue(summary.contains("Pen (2)"))
    }

    @Test
    fun reportsMissingValuesAndBoundsOutput() {
        val dataset = CsvDatasetParser.parse("amount\n10\n\n20\n")
        val summary = CsvDatasetAnalyzer.summarize(dataset, maxOutputChars = 500)
        assertTrue(summary.contains("empty"))
    }
}
