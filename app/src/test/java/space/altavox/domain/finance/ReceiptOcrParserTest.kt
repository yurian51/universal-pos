package space.altavox.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptOcrParserTest {
    @Test
    fun extractsMerchantAndLabeledTotal() {
        val result = ReceiptOcrParser.parse(
            """
                KILIMANJARO SUPPLIES
                Tax Invoice #A-102
                Date: 05/12/2026
                Subtotal TZS 10,500.00
                Grand Total: TZS 12,390.00
            """.trimIndent()
        )

        assertEquals("KILIMANJARO SUPPLIES", result.merchantName)
        assertEquals("12390.00", result.totalAmountInput)
        assertTrue(result.recognizedText.contains("Grand Total"))
    }

    @Test
    fun leavesAmountBlankWhenNoLabeledTotalIsRecognized() {
        val result = ReceiptOcrParser.parse("Corner Shop\nTomatoes 2,000\nCash")

        assertEquals("Corner Shop", result.merchantName)
        assertEquals("", result.totalAmountInput)
    }

    @Test
    fun handlesEmptyAndUnstructuredText() {
        assertEquals(ReceiptOcrResult("", "", ""), ReceiptOcrParser.parse(""))
        assertEquals("", ReceiptOcrParser.parse("Thank you").totalAmountInput)
        assertEquals("", ReceiptOcrParser.parse("Thank you").merchantName)
    }
}
