package space.altavox.domain.operations

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WarehouseAndCatalogEnginesTest {
    @Test
    fun warehousePickListOrdersByBinAndFlagsShortPicks() {
        assertNotNull(BinLocation.parse("A-02-R3-S1"))
        val stock = listOf(
            WarehouseBinStock("SKU-1", "Cement", "B-01-R1-S1", 5),
            WarehouseBinStock("SKU-1", "Cement", "A-01-R2-S1", 3),
            WarehouseBinStock("SKU-2", "Paint", "A-02-R1-S1", 2)
        )
        val picks = WarehousePickEngine.buildPickList(
            stock = stock,
            orderLines = listOf(PickOrderLine("SKU-1", 6), PickOrderLine("SKU-2", 5))
        )
        assertEquals(listOf("A-01-R2-S1", "A-02-R1-S1", "B-01-R1-S1", "UNASSIGNED"), picks.map { it.binCode })
        assertEquals(3, picks.first { it.binCode == "A-01-R2-S1" }.pickQty)
        assertEquals(3, picks.first { it.binCode == "B-01-R1-S1" }.pickQty)
        assertEquals(3, picks.first { it.binCode == "UNASSIGNED" }.shortQty)
    }

    @Test
    fun variantMatrixAndImeiLuhnValidationWorkAccurately() {
        val matrix = VariantAndImeiEngine.buildMatrix("shirt", listOf("M", "L"), listOf("Black", "White"))
        assertEquals(4, matrix.size)
        assertEquals("SHIRT-M-BLA", matrix.first().sku)
        assertTrue(VariantAndImeiEngine.isValidImei("490154203237518"))
        assertFalse(VariantAndImeiEngine.isValidImei("490154203237519"))
        assertFalse(VariantAndImeiEngine.isValidImei("12345"))
    }

    @Test
    fun bomVarianceAndSupplierDebitNoteComputeExactMinorUnits() {
        val bom = BomVarianceEngine.evaluate(
            plannedOutputUnits = 100L,
            actualGoodUnits = 95L,
            components = listOf(BomComponentUsage("Flour", 10L, 12L, 2000L))
        )
        assertEquals(20000L, bom.standardCostMinor)
        assertEquals(24000L, bom.actualCostMinor)
        assertEquals(4000L, bom.costVarianceMinor)
        assertEquals(9500, bom.yieldPercentBps)
        assertTrue(bom.isOverBudget)

        val dn = SupplierDebitNoteEngine.buildDraft(
            supplierName = "Kibo Supply",
            sourcePoRef = "PO-2026-10",
            lines = listOf(SupplierReturnLine("SKU-1", 4, 10000L, 1800, "Damaged"))
        )
        assertEquals(40000L, dn.subtotalMinor)
        assertEquals(7200L, dn.taxReversalMinor)
        assertEquals(47200L, dn.totalDebitMinor)
        assertTrue(dn.requiresApproval)
    }
}
