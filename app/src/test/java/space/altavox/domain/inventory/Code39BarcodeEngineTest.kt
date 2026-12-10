package space.altavox.domain.inventory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Code39BarcodeEngineTest {

    @Test
    fun encodesSupportedSkuWithStartStopAndQuietZones() {
        val runs = Code39BarcodeEngine.encode("A-123")

        assertEquals(10, runs?.first()?.modules)
        assertFalse(runs?.first()?.isBar ?: true)
        assertEquals(10, runs?.last()?.modules)
        assertFalse(runs?.last()?.isBar ?: true)
        assertTrue(runs.orEmpty().any { it.isBar })
        assertEquals(10 + 7 * 15 + 6 + 10, runs?.sumOf { it.modules })
    }

    @Test
    fun encodingIsCaseInsensitiveAndRejectsUnsupportedValues() {
        assertEquals(Code39BarcodeEngine.encode("abc-123"), Code39BarcodeEngine.encode("ABC-123"))
        assertNull(Code39BarcodeEngine.encode(""))
        assertNull(Code39BarcodeEngine.encode("SKU_123"))
        assertNull(Code39BarcodeEngine.encode("A*B"))
    }
}
