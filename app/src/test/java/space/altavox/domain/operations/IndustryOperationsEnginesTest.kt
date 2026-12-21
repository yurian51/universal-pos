package space.altavox.domain.operations

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class IndustryOperationsEnginesTest {
    @Test
    fun cutLengthCalculatesKerfOffcutAndBoardFeetAccurately() {
        val alloc = CutLengthEngine.calculateCutAllocation(
            CutLengthRequest(
                sourceStockLengthMm = 6000L,
                sourceCostMinor = 30000L,
                requestedCutLengthMm = 1500L,
                quantity = 3,
                bladeKerfMm = 5L
            )
        )
        assertTrue(alloc.fitsSinglePiece)
        assertEquals(1, alloc.piecesRequired)
        assertEquals(4500L, alloc.totalConsumedMm)
        assertEquals(15L, alloc.totalKerfWasteMm)
        assertEquals(1485L, alloc.remainingOffcutMm)
        assertEquals(22500L, alloc.allocatedCostMinor)

        val bf = CutLengthEngine.boardFeet(BigDecimal("2"), BigDecimal("6"), BigDecimal("12"))
        assertEquals(BigDecimal("12.0000"), bf)
    }

    @Test
    fun abcVelocityClassifiesParetoAndFlagsReorderDrafts() {
        assertTrue(AbcVelocityEngine.analyze(emptyList()).isEmpty())

        val results = AbcVelocityEngine.analyze(
            listOf(
                ProductVelocityInput("p1", "SKU-1", "Cement", 800000L, 100, 12, 10, 4, 2),
                ProductVelocityInput("p2", "SKU-2", "Nails", 150000L, 50, 200, 10, 3, 2),
                ProductVelocityInput("p3", "SKU-3", "Washer", 50000L, 10, 50, 10, 3, 2)
            )
        )
        assertEquals(AbcVelocityClass.A, results[0].abcClass)
        assertEquals(AbcVelocityClass.B, results[1].abcClass)
        assertEquals(AbcVelocityClass.C, results[2].abcClass)
        assertTrue(results[0].needsReorder)
        assertFalse(results[1].needsReorder)
    }

    @Test
    fun tmdaExporterNeutralizesSpreadsheetFormulaInjection() {
        val csv = TmdaRegisterExporter.exportCsv(
            listOf(
                TmdaDispenseRecord(
                    dateIso = "2026-12-21",
                    prescriptionRef = "RX-101",
                    productName = "=SUM(A1:A2)",
                    batchNumber = "B-2026",
                    expiryDateIso = "2028-01-31",
                    quantityDispensed = 10,
                    patientName = "Juma Bakari",
                    prescriberName = "Dr. Asha",
                    pharmacistUid = "uid_ph_1"
                )
            )
        )
        assertTrue(csv.contains("'=SUM(A1:A2)"))
        assertTrue(csv.contains("\"Juma Bakari\""))
        assertFalse(csv.contains("\n=SUM"))
    }
}
