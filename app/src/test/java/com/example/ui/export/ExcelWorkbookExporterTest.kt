package com.example.ui.export

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

class ExcelWorkbookExporterTest {


    @Test
    fun `business logo and workspace accent are embedded into every official report sheet`() {
        // Valid 1x1 transparent PNG. The exporter preserves the uploaded logo bytes.
        val logoBase64 = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/pS8AAAAASUVORK5CYII="
        val bytes = ExcelWorkbookExporter.buildWorkbookBytes(
            businessName = "Mwangaza Stores",
            businessLogoBase64 = logoBase64,
            accentColorHex = "#16A34A",
            sheets = listOf(
                ExcelSheetData(
                    sheetName = "Report Cover",
                    title = "OFFICIAL REPORT",
                    headers = listOf("Field", "Value"),
                    rows = listOf(listOf("Organisation", "Mwangaza Stores"))
                ),
                ExcelSheetData(
                    sheetName = "Sales Report",
                    title = "SALES REPORT",
                    headers = listOf("Date", "Total"),
                    rows = listOf(listOf("22/11/2026", "25000"))
                )
            )
        )

        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.readBytes()
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        assertTrue(entries.containsKey("xl/media/business-logo.png"))
        assertTrue(entries.containsKey("xl/drawings/drawing1.xml"))
        assertTrue(entries.containsKey("xl/drawings/drawing2.xml"))
        assertTrue(entries.containsKey("xl/worksheets/_rels/sheet1.xml.rels"))
        assertTrue(entries.containsKey("xl/worksheets/_rels/sheet2.xml.rels"))
        assertTrue(entries.getValue("xl/worksheets/sheet1.xml").toString(Charsets.UTF_8).contains("<drawing r:id=\\"rId1\\"/>"))
        assertTrue(entries.getValue("xl/styles.xml").toString(Charsets.UTF_8).contains("FF16A34A"))
    }

    @Test
    fun `buildWorkbookBytes produces valid multi-sheet xlsx archive with headers rows and totals`() {
        val bytes = ExcelWorkbookExporter.buildWorkbookBytes(
            businessName = "Altavox Traders",
            sheets = listOf(
                ExcelSheetData(
                    sheetName = "Day Book",
                    title = "Day Book & Voucher Register",
                    subtitle = "Currency: TZS",
                    kpis = listOf("Total In" to "TZS 125,000", "Total Out" to "TZS 40,000"),
                    headers = listOf("Date", "Voucher #", "Party", "Cash In", "Cash Out"),
                    rows = listOf(
                        listOf("21/11/2026", "RCP-001", "Kariakoo Shop", "125000", "0"),
                        listOf("21/11/2026", "EXP-001", "Landlord", "0", "40000")
                    ),
                    totalsRow = listOf("TOTAL", "", "2 Vouchers", "125000", "40000"),
                    rightAlignedColumns = setOf(3, 4)
                ),
                ExcelSheetData(
                    sheetName = "General Ledger / Trial?",
                    title = "Trial Balance",
                    headers = listOf("Code", "Account", "Net"),
                    rows = listOf(listOf("1000", "Cash Drawer", "85000")),
                    totalsRow = listOf("TOTAL", "1 Account", "85000"),
                    rightAlignedColumns = setOf(2)
                )
            )
        )

        assertTrue(bytes.size > 200)

        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        assertTrue(entries.containsKey("[Content_Types].xml"))
        assertTrue(entries.containsKey("_rels/.rels"))
        assertTrue(entries.containsKey("xl/workbook.xml"))
        assertTrue(entries.containsKey("xl/_rels/workbook.xml.rels"))
        assertTrue(entries.containsKey("xl/styles.xml"))
        assertTrue(entries.containsKey("xl/worksheets/sheet1.xml"))
        assertTrue(entries.containsKey("xl/worksheets/sheet2.xml"))

        val workbookXml = entries.getValue("xl/workbook.xml")
        assertTrue(workbookXml.contains("Day Book"))
        // Excel forbids / and ? in worksheet tab names
        assertFalse(workbookXml.contains("General Ledger / Trial?"))

        val sheet1Xml = entries.getValue("xl/worksheets/sheet1.xml")
        assertTrue(sheet1Xml.contains("Altavox Traders"))
        assertTrue(sheet1Xml.contains("RCP-001"))
        assertTrue(sheet1Xml.contains("TOTAL"))
        assertTrue(sheet1Xml.contains("<v>125000</v>"))

        val sheet2Xml = entries.getValue("xl/worksheets/sheet2.xml")
        assertTrue(sheet2Xml.contains("Cash Drawer"))
        assertTrue(sheet2Xml.contains("<v>85000</v>"))
    }
}
