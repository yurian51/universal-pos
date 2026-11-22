package com.example.ui.export

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

class ExcelWorkbookExporterTest {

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
