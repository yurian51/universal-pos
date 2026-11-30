package space.altavox.domain.inventory

import space.altavox.domain.model.Product
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductImportValidationEngineTest {
    @Test
    fun acceptsCleanRowsAndAppliesSafeDefaults() {
        val result = ProductImportValidationEngine.validate(
            listOf(Product(name = "  Sukari  ", sku = " SUG-01 ", category = "", unit = "")),
            emptyList(),
            defaultBranchId = "branch-main"
        )
        assertEquals(1, result.accepted.size)
        assertEquals("Sukari", result.accepted.single().name)
        assertEquals("SUG-01", result.accepted.single().sku)
        assertEquals("General", result.accepted.single().category)
        assertEquals("Pcs", result.accepted.single().unit)
        assertEquals("branch-main", result.accepted.single().branchId)
        assertTrue(result.rejected.isEmpty())
    }

    @Test
    fun rejectsDuplicateSkuAndBarcodeAgainstExistingAndIncomingRows() {
        val existing = listOf(Product(name = "Existing", sku = "ABC", barcode = "123"))
        val incoming = listOf(
            Product(name = "Duplicate SKU", sku = "abc", barcode = "456"),
            Product(name = "Duplicate barcode", sku = "NEW-B", barcode = "123"),
            Product(name = "Accepted in file", sku = "NEW-1", barcode = "999"),
            Product(name = "Duplicate in file", sku = "new-1", barcode = "789")
        )
        val result = ProductImportValidationEngine.validate(incoming, existing)
        assertEquals(1, result.accepted.size)
        assertEquals("NEW-1", result.accepted.single().sku)
        assertEquals(3, result.rejected.size)
        assertTrue(ProductImportRejection.DUPLICATE_SKU in result.rejected[0].reasons)
        assertTrue(ProductImportRejection.DUPLICATE_BARCODE in result.rejected[1].reasons)
        assertTrue(ProductImportRejection.DUPLICATE_SKU in result.rejected[2].reasons)
    }

    @Test
    fun reportsAllInvalidFieldsAndKeepsOriginalSpreadsheetRowNumber() {
        val result = ProductImportValidationEngine.validate(
            listOf(Product(name = "", sku = "", sellingPriceMinor = -1L, taxRateBps = 6000L, stockQty = -1L)),
            emptyList()
        )
        assertEquals(2, result.rejected.single().rowNumber)
        assertEquals(
            setOf(
                ProductImportRejection.MISSING_NAME,
                ProductImportRejection.MISSING_SKU,
                ProductImportRejection.INVALID_PRICE,
                ProductImportRejection.INVALID_TAX_RATE,
                ProductImportRejection.INVALID_STOCK
            ),
            result.rejected.single().reasons
        )
    }

    @Test
    fun duplicateIdentitiesAreCheckedWithoutTreatingBlankBarcodesAsDuplicates() {
        val result = ProductImportValidationEngine.validate(
            listOf(
                Product(name = "One", sku = "ONE", barcode = ""),
                Product(name = "Two", sku = "TWO", barcode = "")
            ),
            emptyList()
        )
        assertEquals(2, result.accepted.size)
    }
    @Test
    fun rejectedRowDoesNotReserveSkuOrBarcodeForLaterValidRows() {
        val result = ProductImportValidationEngine.validate(
            listOf(
                Product(name = "", sku = "REUSED", barcode = "BAR-1"),
                Product(name = "Valid replacement", sku = "reused", barcode = "bar-1")
            ),
            emptyList()
        )
        assertEquals(1, result.rejected.size)
        assertEquals(1, result.accepted.size)
        assertEquals("Valid replacement", result.accepted.single().name)
    }

}
