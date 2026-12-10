package space.altavox.ui.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UniversalInvoiceTemplateCatalogTest {
    @Test
    fun catalogContainsEighteenUniqueTemplates() {
        val styles = UniversalInvoiceTemplateStyle.entries
        assertEquals(18, styles.size)
        assertEquals(styles.size, styles.map { it.code }.toSet().size)
    }

    @Test
    fun catalogCoversRequiredFamilies() {
        val styles = UniversalInvoiceTemplateStyle.entries
        assertEquals(2, styles.count { it.code.startsWith("LANDSCAPE") })
        assertEquals(4, styles.count { it.category == InvoiceTemplateCategory.TAX_FOCUSED })
        assertEquals(3, styles.count { it.category == InvoiceTemplateCategory.PREMIUM })
        assertEquals(2, styles.count { it.code.startsWith("THERMAL") })
        assertTrue(styles.any { it.code == "THERMAL_58MM" })
        assertTrue(styles.any { it.code == "THERMAL_80MM" })
    }

    @Test
    fun styleLookupIsCaseInsensitiveAndHasSafeFallback() {
        assertEquals(UniversalInvoiceTemplateStyle.TAX_SPLIT, UniversalInvoiceTemplateStyle.fromCode("tax_split"))
        assertNotNull(UniversalInvoiceTemplateStyle.fromCode("unknown-style"))
        assertEquals(UniversalInvoiceTemplateStyle.MODERN_ACCENT, UniversalInvoiceTemplateStyle.fromCode("unknown-style"))
    }

    @Test
    fun amountInWordsHandlesLargeAndZeroAmounts() {
        assertTrue(NumberToWordsConverter.toCurrencyWords(0L, "TZS").isNotBlank())
        assertTrue(NumberToWordsConverter.toCurrencyWords(999_999_999_999L, "TZS").isNotBlank())
    }
}
