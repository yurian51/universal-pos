package space.altavox.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import space.altavox.data.local.PaperProductEntity
import space.altavox.data.local.ServiceOrderEntity

class ServiceOrdersHelperTest {

    private fun sampleOrder(
        paperSize: String = "A4",
        paperType: String = "80gsm",
        printSides: String = "Double-sided",
        pageCount: Long = 5L,
        copyCount: Long = 10L
    ) = ServiceOrderEntity(
        id = "so-1",
        businessId = "biz-1",
        branchId = "main",
        orderNumber = "SO-001",
        customerId = "",
        customerName = "Amina",
        customerPhone = "0712000000",
        serviceProductId = "srv-1",
        serviceName = "Booklet Printing",
        serviceCategory = "Printing",
        quantity = 10L,
        unit = "Copy",
        paperSize = paperSize,
        paperType = paperType,
        printSides = printSides,
        colourMode = "Colour",
        pageCount = pageCount,
        copyCount = copyCount,
        finishingJson = "",
        eventDateIso = "",
        dueDateIso = "2026-12-20",
        designNotes = "",
        customerInstructions = "",
        quotedAmountMinor = 50_000L,
        depositAmountMinor = 20_000L,
        balanceAmountMinor = 30_000L,
        status = "IN_PRODUCTION",
        statusNote = "",
        createdEpochMs = 1_000L,
        updatedEpochMs = 1_000L
    )

    private fun samplePaper(
        id: String,
        name: String,
        size: String,
        gsm: Int,
        active: Boolean = true
    ) = PaperProductEntity(
        id = id,
        businessId = "biz-1",
        branchId = "main",
        name = name,
        paperSize = size,
        gsmWeight = gsm,
        paperType = "Bond",
        brand = "Rotatrim",
        color = "White",
        sku = id.uppercase(),
        barcode = "",
        isActive = active
    )

    @Test
    fun suggestPaperProductMatchesSizeAndGsmOverInactiveOrSizeOnly() {
        val products = listOf(
            samplePaper("p-inactive", "A4 80gsm Old", "A4", 80, active = false),
            samplePaper("p-a4-70", "A4 Light 70gsm", "A4", 70),
            samplePaper("p-a4-80", "A4 Standard 80gsm", "A4", 80),
            samplePaper("p-a3-80", "A3 Standard 80gsm", "A3", 80)
        )
        val chosen = suggestPaperProductForServiceOrder(sampleOrder(), products)
        assertEquals("p-a4-80", chosen?.id)
    }

    @Test
    fun suggestPaperProductFallsBackToSizeMatchThenFirstActive() {
        val products = listOf(
            samplePaper("p-a3", "A3 120gsm", "A3", 120),
            samplePaper("p-a4", "A4 75gsm", "A4", 75)
        )
        assertEquals("p-a4", suggestPaperProductForServiceOrder(sampleOrder(paperSize = "A4", paperType = "Glossy"), products)?.id)
        assertEquals("p-a3", suggestPaperProductForServiceOrder(sampleOrder(paperSize = "A5", paperType = "Glossy"), products)?.id)
        assertNull(suggestPaperProductForServiceOrder(sampleOrder(), emptyList()))
    }

    @Test
    fun estimateServiceOrderSheetsRespectsDuplexCeilingPerCopyAndWastage() {
        // 5 pages duplex => ceil(5/2) = 3 sheets/copy * 10 copies = 30 + 2 wasted = 32
        val sheets = estimateServiceOrderSheets(
            order = sampleOrder(printSides = "Double-sided", pageCount = 5L, copyCount = 10L),
            wastedSheets = 2L
        )
        assertEquals(32L, sheets)
    }
}
