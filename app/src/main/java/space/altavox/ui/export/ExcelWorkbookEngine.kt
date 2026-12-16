package space.altavox.ui.export

import android.content.Context
import android.net.Uri
import space.altavox.domain.finance.AgingBuckets
import space.altavox.domain.finance.CostEntryMode
import space.altavox.domain.finance.DayBookEntry
import space.altavox.domain.finance.ExpenseCategoryCatalog
import space.altavox.domain.finance.ExpenseImportCandidate
import space.altavox.domain.finance.ItemProfitRow
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.finance.PartyProfitRow
import space.altavox.domain.finance.PurchaseCostCalculator
import space.altavox.domain.finance.TaxReturnSummary
import space.altavox.domain.finance.TrialBalanceRow
import space.altavox.domain.model.AppBrand
import space.altavox.domain.model.BankAccount
import space.altavox.domain.model.Business
import space.altavox.domain.model.ChequeEntry
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Expense
import space.altavox.domain.model.LoanAccount
import space.altavox.domain.model.OtherIncome
import space.altavox.domain.model.PartyPayment
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.RefundRecord
import space.altavox.domain.model.Sale
import space.altavox.domain.model.SaleDocument
import space.altavox.domain.model.Supplier
import space.altavox.domain.settings.AuditRecordView
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.io.StringReader
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.max

data class ExcelSheet(
    val name: String,
    val headers: List<String>,
    val rows: List<List<Any?>>,
    val numericColumns: Set<Int> = emptySet()
)

object ExcelWorkbookEngine {

    const val MIME_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    val SPREADSHEET_IMPORT_MIMES = arrayOf(
        MIME_XLSX,
        "application/vnd.ms-excel",
        "text/csv",
        "text/comma-separated-values",
        "text/plain",
        "*/*"
    )

    fun writeWorkbookToUri(
        context: Context,
        uri: Uri,
        sheets: List<ExcelSheet>,
        business: Business? = null,
        accentColorHex: String? = null
    ): Result<Unit> = runCatching {
        val resolvedHex = accentColorHex ?: business?.invoiceAccentColorHex ?: "#1E3A8A"
        val bytes = buildWorkbookBytes(sheets, resolvedHex)
        val out = if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
            val f = java.io.File(uri.path!!)
            f.parentFile?.mkdirs()
            f.outputStream()
        } else {
            context.contentResolver.openOutputStream(uri)
                ?: error("Unable to open Excel output stream.")
        }
        out.use { it.write(bytes) }
    }

    fun writeWorkbookToStream(
        sheets: List<ExcelSheet>,
        output: OutputStream,
        accentColorHex: String = "#1E3A8A"
    ) {
        output.write(buildWorkbookBytes(sheets, accentColorHex))
    }

    fun buildWorkbookBytes(
        sheets: List<ExcelSheet>,
        accentColorHex: String = "#1E3A8A"
    ): ByteArray {
        val sanitizedHex = accentColorHex
            .removePrefix("#")
            .takeIf { it.matches(Regex("(?i)^[0-9a-f]{6}$")) }
            ?.uppercase(Locale.US)
            ?: "1E3A8A"
        val accentArgb = "FF$sanitizedHex"
        val safeSheets = (sheets.ifEmpty {
            listOf(ExcelSheet("Sheet1", listOf("Info"), listOf(listOf("No data"))))
        }).mapIndexed { idx, s ->
            val cleaned = s.name.replace(Regex("[:\\\\/?*\\[\\]]"), "_").trim().take(28).ifBlank { "Sheet${idx + 1}" }
            s.copy(name = cleaned)
        }.let { list ->
            val seen = mutableSetOf<String>()
            list.mapIndexed { idx, s ->
                var candidate = s.name
                if (!seen.add(candidate.lowercase(Locale.US))) {
                    candidate = "${candidate.take(25)}_${idx + 1}"
                    seen.add(candidate.lowercase(Locale.US))
                }
                s.copy(name = candidate)
            }
        }

        val sharedStrings = mutableListOf<String>()
        val sharedMap = HashMap<String, Int>()
        fun intern(text: String): Int = sharedMap.getOrPut(text) {
            val idx = sharedStrings.size
            sharedStrings.add(text)
            idx
        }

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun putEntry(path: String, xml: String) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(xml.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            // Build worksheet XMLs first so sharedStrings collects everything
            val sheetXmls = safeSheets.map { sheet ->
                buildSheetXml(sheet, ::intern)
            }

            // [Content_Types].xml
            val sheetOverrides = safeSheets.indices.joinToString("\n") { i ->
                """  <Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>"""
            }
            putEntry(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
  <Override PartName="/xl/sharedStrings.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sharedStrings+xml"/>
$sheetOverrides
</Types>"""
            )

            // _rels/.rels
            putEntry(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
            )

            // xl/_rels/workbook.xml.rels
            val sheetRels = safeSheets.indices.joinToString("\n") { i ->
                """  <Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${i + 1}.xml"/>"""
            }
            val stylesRelId = "rId${safeSheets.size + 1}"
            val stringsRelId = "rId${safeSheets.size + 2}"
            putEntry(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
$sheetRels
  <Relationship Id="$stylesRelId" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
  <Relationship Id="$stringsRelId" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/sharedStrings" Target="sharedStrings.xml"/>
</Relationships>"""
            )

            // xl/workbook.xml
            val sheetDefs = safeSheets.mapIndexed { i, s ->
                """    <sheet name="${escapeXml(s.name)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>"""
            }.joinToString("\n")
            putEntry(
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
$sheetDefs
  </sheets>
</workbook>"""
            )

            // xl/styles.xml (0 = body, 1 = styled header white on business accent, 2 = numeric right-aligned)
            putEntry(
                "xl/styles.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="10"/><color rgb="FF0F172A"/><name val="Calibri"/></font>
    <font><b/><sz val="10"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
  </fonts>
  <fills count="3">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="$accentArgb"/><bgColor indexed="64"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFE2E8F0"/></left>
      <right style="thin"><color rgb="FFE2E8F0"/></right>
      <top style="thin"><color rgb="FFE2E8F0"/></top>
      <bottom style="thin"><color rgb="FFE2E8F0"/></bottom>
      <diagonal/>
    </border>
  </borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="3">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1"><alignment vertical="center"/></xf>
    <xf numFmtId="4" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1"><alignment horizontal="right"/></xf>
  </cellXfs>
</styleSheet>"""
            )

            // xl/sharedStrings.xml
            val ssBody = sharedStrings.joinToString("") { s ->
                """<si><t xml:space="preserve">${escapeXml(s)}</t></si>"""
            }
            putEntry(
                "xl/sharedStrings.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="${sharedStrings.size}" uniqueCount="${sharedStrings.size}">$ssBody</sst>"""
            )

            sheetXmls.forEachIndexed { idx, xml ->
                putEntry("xl/worksheets/sheet${idx + 1}.xml", xml)
            }
        }
        return baos.toByteArray()
    }

    private fun buildSheetXml(sheet: ExcelSheet, intern: (String) -> Int): String {
        val colCount = max(
            sheet.headers.size,
            sheet.rows.maxOfOrNull { it.size } ?: 0
        ).coerceAtLeast(1)
        val colWidths = IntArray(colCount) { c ->
            (sheet.headers.getOrNull(c)?.length ?: 10).coerceIn(10, 42)
        }
        sheet.rows.forEach { row ->
            row.forEachIndexed { c, v ->
                if (c < colCount) {
                    val len = (v?.toString()?.length ?: 0) + 3
                    if (len > colWidths[c]) colWidths[c] = len.coerceAtMost(48)
                }
            }
        }

        val colsXml = (1..colCount).joinToString("") { c ->
            """<col min="$c" max="$c" width="${colWidths[c - 1]}" customWidth="1"/>"""
        }

        val rowsSb = StringBuilder()
        if (sheet.headers.isNotEmpty()) {
            rowsSb.append("""<row r="1" ht="22" customHeight="1">""")
            sheet.headers.forEachIndexed { c, h ->
                val ref = "${colIndexToLetter(c)}1"
                val sIdx = intern(h)
                rowsSb.append("""<c r="$ref" t="s" s="1"><v>$sIdx</v></c>""")
            }
            rowsSb.append("</row>")
        }
        val startRow = if (sheet.headers.isNotEmpty()) 2 else 1
        sheet.rows.forEachIndexed { rIdx, row ->
            val excelRow = startRow + rIdx
            rowsSb.append("""<row r="$excelRow">""")
            row.forEachIndexed { c, v ->
                val ref = "${colIndexToLetter(c)}$excelRow"
                when (v) {
                    null -> {}
                    is Number -> {
                        val style = if (c in sheet.numericColumns) """ s="2"""" else ""
                        rowsSb.append("""<c r="$ref" t="n"$style><v>$v</v></c>""")
                    }
                    is Boolean -> {
                        rowsSb.append("""<c r="$ref" t="b"><v>${if (v) 1 else 0}</v></c>""")
                    }
                    else -> {
                        val str = v.toString()
                        val parsedNum = if (c in sheet.numericColumns) str.toDoubleOrNull() else null
                        if (parsedNum != null && str.isNotBlank()) {
                            rowsSb.append("""<c r="$ref" t="n" s="2"><v>$parsedNum</v></c>""")
                        } else {
                            val sIdx = intern(str)
                            rowsSb.append("""<c r="$ref" t="s"><v>$sIdx</v></c>""")
                        }
                    }
                }
            }
            rowsSb.append("</row>")
        }

        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <cols>$colsXml</cols>
  <sheetData>$rowsSb</sheetData>
</worksheet>"""
    }

    // -------------------------------------------------------------------------
    // Universal Spreadsheet Reader (.xlsx + .csv)
    // -------------------------------------------------------------------------
    fun readRowsFromUri(context: Context, uri: Uri): Result<List<List<String>>> = runCatching {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Unable to open selected spreadsheet file.")
        parseSpreadsheetBytes(bytes)
    }

    fun parseSpreadsheetBytes(bytes: ByteArray): List<List<String>> {
        val isZipXlsx = bytes.size >= 4 &&
            bytes[0] == 'P'.code.toByte() &&
            bytes[1] == 'K'.code.toByte()
        return if (isZipXlsx) parseXlsxBytes(bytes) else parseCsvBytes(bytes)
    }

    private fun parseCsvBytes(bytes: ByteArray): List<List<String>> {
        val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
        return text.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .map { parseCsvLine(it) }
    }

    private fun parseXlsxBytes(bytes: ByteArray): List<List<String>> {
        var sharedStringsXml = ""
        var firstSheetXml = ""
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val name = entry.name.lowercase(Locale.US)
                when {
                    name == "xl/sharedstrings.xml" -> sharedStringsXml = zis.readBytes().toString(Charsets.UTF_8)
                    name == "xl/worksheets/sheet1.xml" -> firstSheetXml = zis.readBytes().toString(Charsets.UTF_8)
                    firstSheetXml.isBlank() && name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml") -> {
                        firstSheetXml = zis.readBytes().toString(Charsets.UTF_8)
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        if (firstSheetXml.isBlank()) return emptyList()
        val shared = if (sharedStringsXml.isNotBlank()) parseSharedStringsXml(sharedStringsXml) else emptyList()
        return parseWorksheetXml(firstSheetXml, shared)
    }

    private fun parseSharedStringsXml(xml: String): List<String> {
        val list = mutableListOf<String>()
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))
        var inSi = false
        var inText = false
        val current = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name.lowercase(Locale.US)) {
                    "si" -> { inSi = true; current.clear() }
                    "t" -> if (inSi) inText = true
                }
                XmlPullParser.TEXT -> if (inSi && inText) current.append(parser.text.orEmpty())
                XmlPullParser.END_TAG -> when (parser.name.lowercase(Locale.US)) {
                    "t" -> inText = false
                    "si" -> { list.add(current.toString()); inSi = false }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseWorksheetXml(xml: String, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))

        var currentRow: MutableList<String>? = null
        var cellRef = ""
        var cellType = ""
        var inValue = false
        var inInlineText = false
        val valueBuf = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name.lowercase(Locale.US)) {
                    "row" -> currentRow = mutableListOf()
                    "c" -> {
                        cellRef = parser.getAttributeValue(null, "r").orEmpty()
                        cellType = parser.getAttributeValue(null, "t").orEmpty()
                        valueBuf.clear()
                    }
                    "v" -> inValue = true
                    "t" -> if (cellType == "inlineStr") inInlineText = true
                }
                XmlPullParser.TEXT -> if (inValue || inInlineText) {
                    valueBuf.append(parser.text.orEmpty())
                }
                XmlPullParser.END_TAG -> when (parser.name.lowercase(Locale.US)) {
                    "v" -> inValue = false
                    "t" -> inInlineText = false
                    "c" -> {
                        val row = currentRow
                        if (row != null) {
                            val colIdx = cellRefToColIndex(cellRef) ?: row.size
                            while (row.size <= colIdx) row.add("")
                            val raw = valueBuf.toString().trim()
                            val resolved = when (cellType) {
                                "s" -> raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: raw
                                "b" -> if (raw == "1") "true" else "false"
                                else -> raw
                            }
                            row[colIdx] = resolved
                        }
                    }
                    "row" -> {
                        val r = currentRow
                        if (r != null && r.any { it.isNotBlank() }) {
                            rows.add(r)
                        }
                        currentRow = null
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    // -------------------------------------------------------------------------
    // Product Excel Export / Template / Import
    // -------------------------------------------------------------------------
    fun buildProductsWorkbook(business: Business?, products: List<Product>): List<ExcelSheet> {
        val currency = business?.currency?.ifBlank { "TZS" } ?: "TZS"
        val headers = listOf(
            "name", "sku", "barcode", "category", "brand", "unit",
            "purchasePriceMinor", "sellingPriceMinor", "wholesalePriceMinor",
            "taxRateBps", "stockQty", "minStockLevel", "batchNumber", "expiryDateIso",
            "requiresPrescription", "manufacturer", "registrationRef", "isQuarantined"
        )
        val prodRows = products.map { p ->
            listOf(
                p.name, p.sku, p.barcode, p.category, p.brand, p.unit,
                p.purchasePriceMinor, p.sellingPriceMinor, p.wholesalePriceMinor,
                p.taxRateBps, p.stockQty, p.minStockLevel, p.batchNumber, p.expiryDateIso,
                p.requiresPrescription, p.manufacturer, p.registrationRef, p.isQuarantined
            )
        }
        val lowRows = products.filter { it.isActive && !it.isService && it.stockQty <= it.minStockLevel }.map { p ->
            val deficit = max(1L, (p.minStockLevel - p.stockQty) + p.minStockLevel)
            listOf(
                p.name, p.sku, p.stockQty, p.minStockLevel, deficit,
                p.purchasePriceMinor, deficit * p.purchasePriceMinor,
                MoneyFormatter.format(deficit * p.purchasePriceMinor, currency)
            )
        }
        val valRows = products.filterNot { it.isService }.groupBy { it.category.ifBlank { "General" } }.map { (cat, list) ->
            val costVal = list.sumOf { max(0L, it.stockQty) * it.purchasePriceMinor }
            val retailVal = list.sumOf { max(0L, it.stockQty) * it.sellingPriceMinor }
            listOf(cat, list.size, list.sumOf { it.stockQty }, costVal, retailVal, retailVal - costVal)
        }
        return listOf(
            ExcelSheet("Products", headers, prodRows, setOf(6, 7, 8, 9, 10, 11)),
            ExcelSheet(
                "Low_Stock_Reorder",
                listOf("Name", "SKU", "Stock Qty", "Min Level", "Suggested Reorder", "Unit Cost Minor", "Est. Cost Minor", "Formatted Cost"),
                lowRows,
                setOf(2, 3, 4, 5, 6)
            ),
            ExcelSheet(
                "Inventory_Valuation",
                listOf("Category", "SKUs", "Total Units", "Cost Value Minor", "Retail Value Minor", "Potential Margin Minor"),
                valRows,
                setOf(1, 2, 3, 4, 5)
            )
        )
    }

    fun buildProductImportTemplateWorkbook(): List<ExcelSheet> = listOf(
        ExcelSheet(
            name = "Products_Template",
            headers = listOf(
                "name", "sku", "barcode", "category", "brand", "unit",
                "purchasePriceMinor", "sellingPriceMinor", "wholesalePriceMinor",
                "taxRateBps", "stockQty", "minStockLevel", "batchNumber", "expiryDateIso",
                "requiresPrescription", "manufacturer", "registrationRef", "isQuarantined"
            ),
            rows = listOf(
                listOf(
                    "Sample Sugar 1kg", "SUG-001", "620100000101", "Groceries", "Kilombero", "Bag",
                    2800L, 3500L, 3200L, 1800L, 50L, 10L, "B-2026-01", "2027-12-31",
                    false, "Kilombero Sugar", "", false
                )
            ),
            numericColumns = setOf(6, 7, 8, 9, 10, 11)
        )
    )

    fun parseProductsFromSpreadsheetBytes(bytes: ByteArray, branchId: String): List<Product> {
        val table = parseSpreadsheetBytes(bytes)
        if (table.size <= 1) return emptyList()
        val header = table.first().map { normalizeHeader(it) }
        val hasKnownHeaders = header.any {
            it in setOf(
                "name", "productname", "itemname", "item", "product",
                "sku", "itemcode", "code",
                "purchasepriceminor", "unitpurchasepriceminor", "unitcostminor", "purchaseprice", "costprice", "buyprice", "cost",
                "totalcostminor", "totalpurchasepriceminor", "batchcostminor", "totalcost",
                "sellingpriceminor", "sellingprice", "saleprice", "price",
                "stockqty", "stock", "qty", "quantity", "openingstock"
            )
        }
        fun idxOf(vararg aliases: String, fallback: Int): Int {
            for (a in aliases) {
                val found = header.indexOf(a)
                if (found >= 0) return found
            }
            return if (hasKnownHeaders) -1 else fallback
        }
        val nameIdx = idxOf("name", "productname", "itemname", "item", "product", fallback = 0)
        val skuIdx = idxOf("sku", "itemcode", "code", fallback = 1)
        val barcodeIdx = idxOf("barcode", "ean", "upc", fallback = 2)
        val catIdx = idxOf("category", "group", fallback = 3)
        val brandIdx = idxOf("brand", fallback = 4)
        val unitIdx = idxOf("unit", "uom", fallback = 5)
        val buyIdx = idxOf("purchasepriceminor", "unitpurchasepriceminor", "unitcostminor", "purchaseprice", "costprice", "buyprice", "cost", fallback = 6)
        val totalCostIdx = idxOf("totalcostminor", "totalpurchasepriceminor", "batchcostminor", "totalcost", fallback = -1)
        val sellIdx = idxOf("sellingpriceminor", "sellingprice", "saleprice", "price", fallback = 7)
        val wholeIdx = idxOf("wholesalepriceminor", "wholesaleprice", "wholesale", fallback = 8)
        val taxIdx = idxOf("taxratebps", "taxrate", "vat", "gst", fallback = 9)
        val stockIdx = idxOf("stockqty", "stock", "qty", "quantity", "openingstock", fallback = 10)
        val minIdx = idxOf("minstocklevel", "minstock", "reorderlevel", fallback = 11)
        val batchIdx = idxOf("batchnumber", "batch", fallback = 12)
        val expIdx = idxOf("expirydateiso", "expirydate", "expiry", fallback = 13)
        val rxIdx = idxOf("requiresprescription", "rx", fallback = 14)
        val mfgIdx = idxOf("manufacturer", "maker", fallback = 15)
        val regIdx = idxOf("registrationref", "regno", fallback = 16)
        val quarIdx = idxOf("isquarantined", "quarantined", fallback = 17)

        return table.drop(1).mapIndexedNotNull { rowOffset, cols ->
            val name = cols.getOrNull(nameIdx)?.trim().orEmpty()
            if (name.isBlank()) return@mapIndexedNotNull null
            val qty = max(0L, cols.getOrNull(stockIdx)?.toDoubleOrNull()?.toLong() ?: 0L)
            val sell = cols.getOrNull(sellIdx)?.toDoubleOrNull()?.toLong() ?: 0L
            val rawBuy = if (buyIdx >= 0) cols.getOrNull(buyIdx)?.toDoubleOrNull()?.toLong() ?: 0L else 0L
            val rawBatchTotal = if (totalCostIdx >= 0) cols.getOrNull(totalCostIdx)?.toDoubleOrNull()?.toLong() ?: 0L else 0L
            val buy = if (rawBuy > 0L) rawBuy else if (rawBatchTotal > 0L && qty > 0L) {
                PurchaseCostCalculator.resolveUnitCostMinor(rawBatchTotal, qty, CostEntryMode.TOTAL_BATCH_COST)
            } else 0L
            val whole = cols.getOrNull(wholeIdx)?.toDoubleOrNull()?.toLong() ?: sell
            val rawTax = cols.getOrNull(taxIdx)?.toDoubleOrNull() ?: 1800.0
            val taxBps = if (rawTax in 0.0..50.0 && "taxratebps" !in header) (rawTax * 100.0).toLong() else rawTax.toLong()
            Product(
                branchId = branchId,
                name = name,
                sku = cols.getOrNull(skuIdx)?.trim()?.takeIf { it.isNotBlank() }
                    ?: "SKU-${System.currentTimeMillis()}-$rowOffset",
                barcode = cols.getOrNull(barcodeIdx)?.trim().orEmpty(),
                category = cols.getOrNull(catIdx)?.trim()?.ifBlank { "General" } ?: "General",
                brand = cols.getOrNull(brandIdx)?.trim().orEmpty(),
                unit = cols.getOrNull(unitIdx)?.trim()?.ifBlank { "Pcs" } ?: "Pcs",
                purchasePriceMinor = max(0L, buy),
                sellingPriceMinor = max(0L, sell),
                wholesalePriceMinor = max(0L, whole),
                taxRateBps = taxBps.coerceIn(0L, 5000L),
                stockQty = qty,
                minStockLevel = max(0L, cols.getOrNull(minIdx)?.toDoubleOrNull()?.toLong() ?: 5L),
                batchNumber = cols.getOrNull(batchIdx)?.trim().orEmpty(),
                expiryDateIso = cols.getOrNull(expIdx)?.trim().orEmpty(),
                requiresPrescription = cols.getOrNull(rxIdx).equals("true", true),
                manufacturer = cols.getOrNull(mfgIdx)?.trim().orEmpty(),
                registrationRef = cols.getOrNull(regIdx)?.trim().orEmpty(),
                isQuarantined = cols.getOrNull(quarIdx).equals("true", true),
                isActive = true
            )
        }
    }

    // -------------------------------------------------------------------------
    // Parties (Customers & Suppliers) Excel Export / Import
    // -------------------------------------------------------------------------
    fun buildPartiesWorkbook(
        business: Business?,
        customers: List<Customer>,
        suppliers: List<Supplier>,
        vouchers: List<PartyPayment>
    ): List<ExcelSheet> {
        val tz = business?.timezone ?: "Africa/Dar_es_Salaam"
        return listOf(
            ExcelSheet(
                name = "Customers",
                headers = listOf("name", "phone", "normalizedPhone", "email", "customerType", "priceTier", "creditEligible", "creditLimitMinor", "outstandingBalanceMinor", "totalPaymentsMinor", "status", "recoveryStage", "loyaltyPoints", "totalSpentMinor"),
                rows = customers.map { c ->
                    listOf(c.name, c.phone, c.normalizedPhone, c.email, c.customerType, c.priceTier, c.creditEligible, c.creditLimitMinor, c.outstandingBalanceMinor, c.totalPaymentsMinor, c.status, c.recoveryStage, c.loyaltyPoints, c.totalSpentMinor)
                },
                numericColumns = setOf(7, 8, 9, 12, 13)
            ),
            ExcelSheet(
                name = "Suppliers",
                headers = listOf("name", "contactPerson", "phone", "email", "address", "outstandingBalanceMinor", "totalPurchasedMinor"),
                rows = suppliers.map { s ->
                    listOf(s.name, s.contactPerson, s.phone, s.email, s.address, s.outstandingBalanceMinor, s.totalPurchasedMinor)
                },
                numericColumns = setOf(5, 6)
            ),
            ExcelSheet(
                name = "Party_Payments",
                headers = listOf("receiptNumber", "direction", "partyType", "partyName", "method", "referenceNo", "amountMinor", "status", "isReversalEntry", "notes", "date"),
                rows = vouchers.map { v ->
                    listOf(
                        v.receiptNumber, v.direction, v.partyType, v.partyName, v.method, v.referenceNo,
                        v.amountMinor, v.status, v.isReversalEntry, v.notes, MoneyFormatter.formatTimestamp(v.createdAt, tz)
                    )
                },
                numericColumns = setOf(6)
            )
        )
    }

    fun parseCustomersFromSpreadsheetBytes(bytes: ByteArray): List<Customer> {
        val table = parseSpreadsheetBytes(bytes)
        if (table.size <= 1) return emptyList()
        val header = table.first().map { normalizeHeader(it) }
        fun idx(vararg keys: String, fb: Int) = keys.firstNotNullOfOrNull { k -> header.indexOf(k).takeIf { it >= 0 } } ?: fb
        val nameIdx = idx("name", "customername", "partyname", fb = 0)
        val phoneIdx = idx("phone", "mobile", "tel", fb = 1)
        val emailIdx = idx("email", fb = 2)
        val catIdx = idx("category", "group", fb = 3)
        val tierIdx = idx("pricetier", "tier", fb = 4)
        val limitIdx = idx("creditlimitminor", "creditlimit", fb = 5)
        val balIdx = idx("outstandingbalanceminor", "balance", "due", fb = 6)

        return table.drop(1).mapNotNull { cols ->
            val name = cols.getOrNull(nameIdx)?.trim().orEmpty()
            if (name.isBlank()) return@mapNotNull null
            val rawTier = cols.getOrNull(tierIdx)?.trim().orEmpty()
            Customer(
                name = name,
                phone = cols.getOrNull(phoneIdx)?.trim().orEmpty(),
                email = cols.getOrNull(emailIdx)?.trim().orEmpty(),
                category = cols.getOrNull(catIdx)?.trim()?.ifBlank { "Retail" } ?: "Retail",
                priceTier = if (rawTier.equals("WHOLESALE", true)) "WHOLESALE" else "RETAIL",
                creditLimitMinor = max(0L, cols.getOrNull(limitIdx)?.toDoubleOrNull()?.toLong() ?: 0L),
                outstandingBalanceMinor = max(0L, cols.getOrNull(balIdx)?.toDoubleOrNull()?.toLong() ?: 0L)
            )
        }
    }

    fun parseSuppliersFromSpreadsheetBytes(bytes: ByteArray): List<Supplier> {
        val table = parseSpreadsheetBytes(bytes)
        if (table.size <= 1) return emptyList()
        val header = table.first().map { normalizeHeader(it) }
        fun idx(vararg keys: String, fb: Int) = keys.firstNotNullOfOrNull { k -> header.indexOf(k).takeIf { it >= 0 } } ?: fb
        val nameIdx = idx("name", "suppliername", "vendor", "partyname", fb = 0)
        val contactIdx = idx("contactperson", "contact", fb = 1)
        val phoneIdx = idx("phone", "mobile", "tel", fb = 2)
        val emailIdx = idx("email", fb = 3)
        val addrIdx = idx("address", "location", fb = 4)
        val balIdx = idx("outstandingbalanceminor", "balance", "payable", fb = 5)

        return table.drop(1).mapNotNull { cols ->
            val name = cols.getOrNull(nameIdx)?.trim().orEmpty()
            if (name.isBlank()) return@mapNotNull null
            Supplier(
                name = name,
                contactPerson = cols.getOrNull(contactIdx)?.trim().orEmpty(),
                phone = cols.getOrNull(phoneIdx)?.trim().orEmpty(),
                email = cols.getOrNull(emailIdx)?.trim().orEmpty(),
                address = cols.getOrNull(addrIdx)?.trim().orEmpty(),
                outstandingBalanceMinor = max(0L, cols.getOrNull(balIdx)?.toDoubleOrNull()?.toLong() ?: 0L)
            )
        }
    }

    // -------------------------------------------------------------------------
    // Complete Business Reports Excel Workbook (8 Real Worksheets)
    // -------------------------------------------------------------------------
    fun buildBusinessReportsWorkbook(
        business: Business?,
        sales: List<Sale>,
        dayBookEntries: List<DayBookEntry>,
        itemPnL: List<ItemProfitRow>,
        partyPnL: List<PartyProfitRow>,
        taxSummary: TaxReturnSummary,
        receivablesAging: AgingBuckets,
        payablesAging: AgingBuckets,
        products: List<Product>,
        grossSalesMinor: Long,
        refundsMinor: Long,
        cogsMinor: Long,
        grossProfitMinor: Long,
        expenseMinor: Long,
        otherIncomeMinor: Long,
        netProfitMinor: Long
    ): List<ExcelSheet> {
        val currency = business?.currency?.ifBlank { "TZS" } ?: "TZS"
        val tz = business?.timezone ?: "Africa/Dar_es_Salaam"

        val summarySheet = ExcelSheet(
            name = "Financial_Summary",
            headers = listOf("Metric", "Amount Minor", "Formatted ($currency)"),
            rows = listOf(
                listOf("Business Name", 0L, business?.name ?: AppBrand.APP_NAME),
                listOf("Gross Sales", grossSalesMinor, MoneyFormatter.format(grossSalesMinor, currency)),
                listOf("Refunds & Returns", refundsMinor, MoneyFormatter.format(refundsMinor, currency)),
                listOf("Cost of Goods Sold", cogsMinor, MoneyFormatter.format(cogsMinor, currency)),
                listOf("Gross Profit", grossProfitMinor, MoneyFormatter.format(grossProfitMinor, currency)),
                listOf("Other Operating Income", otherIncomeMinor, MoneyFormatter.format(otherIncomeMinor, currency)),
                listOf("Operating Expenses", expenseMinor, MoneyFormatter.format(expenseMinor, currency)),
                listOf("Net Profit", netProfitMinor + otherIncomeMinor, MoneyFormatter.format(netProfitMinor + otherIncomeMinor, currency)),
                listOf("Output VAT", taxSummary.outputTaxMinor, MoneyFormatter.format(taxSummary.outputTaxMinor, currency)),
                listOf("Est. Input Tax", taxSummary.estimatedInputTaxMinor, MoneyFormatter.format(taxSummary.estimatedInputTaxMinor, currency)),
                listOf("Net Tax Payable", taxSummary.netTaxPayableMinor, MoneyFormatter.format(taxSummary.netTaxPayableMinor, currency)),
                listOf("Receivables Total", receivablesAging.totalMinor, MoneyFormatter.format(receivablesAging.totalMinor, currency)),
                listOf("Payables Total", payablesAging.totalMinor, MoneyFormatter.format(payablesAging.totalMinor, currency))
            ),
            numericColumns = setOf(1)
        )

        val salesSheet = ExcelSheet(
            name = "Sales_Invoices",
            headers = listOf("receiptNumber", "date", "branchId", "cashier", "customer", "status", "subtotalMinor", "discountMinor", "taxMinor", "totalMinor", "paidMinor", "refundedMinor", "cogsMinor", "paymentSummary"),
            rows = sales.map { s ->
                listOf(
                    s.receiptNumber, MoneyFormatter.formatTimestamp(s.createdAt, tz), s.branchId,
                    s.cashierName, s.customerName, s.status, s.subtotalMinor, s.discountMinor,
                    s.taxMinor, s.totalMinor, s.paidMinor, s.refundedMinor, s.costOfGoodsMinor, s.paymentSummary
                )
            },
            numericColumns = setOf(6, 7, 8, 9, 10, 11, 12)
        )

        val dayBookSheet = buildDayBookSheet(dayBookEntries)

        val itemSheet = ExcelSheet(
            name = "Item_Profit_Loss",
            headers = listOf("Product", "Qty Sold", "Revenue Minor", "Cost Minor", "Profit Minor", "Margin %"),
            rows = itemPnL.map {
                listOf(it.productName, it.qtySold, it.revenueMinor, it.costMinor, it.profitMinor, String.format(Locale.US, "%.2f", it.marginPct))
            },
            numericColumns = setOf(1, 2, 3, 4, 5)
        )

        val partySheet = ExcelSheet(
            name = "Party_Profit_Loss",
            headers = listOf("Party", "Invoices", "Sales Minor", "Cost Minor", "Profit Minor", "Due Minor"),
            rows = partyPnL.map {
                listOf(it.partyName, it.invoiceCount, it.salesMinor, it.costMinor, it.profitMinor, it.outstandingDueMinor)
            },
            numericColumns = setOf(1, 2, 3, 4, 5)
        )

        val vatSheet = ExcelSheet(
            name = "VAT_Tax_Return",
            headers = listOf("Tax Rate %", "Taxable Base Minor", "Tax Amount Minor"),
            rows = taxSummary.slabs.map {
                listOf(String.format(Locale.US, "%.2f", it.rateBps / 100.0), it.taxableAmountMinor, it.taxAmountMinor)
            },
            numericColumns = setOf(0, 1, 2)
        )

        val agingSheet = ExcelSheet(
            name = "Aging_AR_AP",
            headers = listOf("Ledger Side", "0-30 Days Minor", "31-60 Days Minor", "61+ Days Overdue Minor", "Total Minor"),
            rows = listOf(
                listOf("Receivables (To Collect)", receivablesAging.current0To30Minor, receivablesAging.days31To60Minor, receivablesAging.over60DaysMinor, receivablesAging.totalMinor),
                listOf("Payables (To Pay)", payablesAging.current0To30Minor, payablesAging.days31To60Minor, payablesAging.over60DaysMinor, payablesAging.totalMinor)
            ),
            numericColumns = setOf(1, 2, 3, 4)
        )

        val reorderRows = products.filter { it.isActive && !it.isService && it.stockQty <= it.minStockLevel }.map { p ->
            val deficit = max(1L, p.minStockLevel - p.stockQty + p.minStockLevel)
            listOf(p.name, p.sku, p.stockQty, p.minStockLevel, deficit, deficit * p.purchasePriceMinor)
        }
        val reorderSheet = ExcelSheet(
            name = "Stock_Reorder",
            headers = listOf("Product", "SKU", "Current Stock", "Min Level", "Suggested Order Qty", "Est Cost Minor"),
            rows = reorderRows,
            numericColumns = setOf(2, 3, 4, 5)
        )

        return listOf(summarySheet, salesSheet, dayBookSheet, itemSheet, partySheet, vatSheet, agingSheet, reorderSheet)
    }

    fun buildDayBookSheet(entries: List<DayBookEntry>): ExcelSheet = ExcelSheet(
        name = "Day_Book",
        headers = listOf("type", "referenceNumber", "partyName", "paymentMode", "direction", "amountMinor", "epochSeconds"),
        rows = entries.map { e ->
            listOf(
                e.type, e.referenceNumber, e.partyName, e.paymentMode,
                if (e.isInflow) "INFLOW" else "OUTFLOW", e.amountMinor, e.epochSeconds
            )
        },
        numericColumns = setOf(5, 6)
    )

    fun buildBillingDocsWorkbook(
        business: Business?,
        sales: List<Sale>,
        docs: List<SaleDocument>,
        refunds: List<RefundRecord>,
        returnedPos: List<PurchaseOrder>
    ): List<ExcelSheet> {
        val tz = business?.timezone ?: "Africa/Dar_es_Salaam"
        return listOf(
            ExcelSheet(
                name = "Sales_Invoices",
                headers = listOf("receiptNumber", "customer", "status", "payment", "subtotalMinor", "taxMinor", "totalMinor", "paidMinor", "date"),
                rows = sales.filter { it.status !in listOf("QUOTATION", "HELD") }.map { s ->
                    listOf(s.receiptNumber, s.customerName, s.status, s.paymentSummary, s.subtotalMinor, s.taxMinor, s.totalMinor, s.paidMinor, MoneyFormatter.formatTimestamp(s.createdAt, tz))
                },
                numericColumns = setOf(4, 5, 6, 7)
            ),
            ExcelSheet(
                name = "Sale_Documents",
                headers = listOf("docNumber", "docType", "status", "customerName", "customerPhone", "shippingAddress", "vehicleNumber", "dueDateIso", "recurrenceDays", "subtotalMinor", "taxMinor", "totalMinor", "advancePaidMinor", "convertedSaleId", "notes"),
                rows = docs.map { d ->
                    listOf(d.docNumber, d.docType, d.status, d.customerName, d.customerPhone, d.shippingAddress, d.vehicleNumber, d.dueDateIso, d.recurrenceDays, d.subtotalMinor, d.taxMinor, d.totalMinor, d.advancePaidMinor, d.convertedSaleId, d.notes)
                },
                numericColumns = setOf(8, 9, 10, 11, 12)
            ),
            ExcelSheet(
                name = "Credit_Notes",
                headers = listOf("receiptNumber", "reason", "amountMinor", "isExchange", "date"),
                rows = refunds.map { r ->
                    listOf(r.receiptNumber, r.reason, r.amountMinor, r.isExchange, MoneyFormatter.formatTimestamp(r.createdAt, tz))
                },
                numericColumns = setOf(2)
            ),
            ExcelSheet(
                name = "Debit_Notes",
                headers = listOf("poNumber", "supplier", "invoiceNumber", "totalCostMinor", "notes"),
                rows = returnedPos.map { p ->
                    listOf(p.poNumber, p.supplierName, p.invoiceNumber, p.totalCostMinor, p.notes)
                },
                numericColumns = setOf(3)
            )
        )
    }

    fun buildFinanceLedgerWorkbook(
        business: Business?,
        banks: List<BankAccount>,
        cheques: List<ChequeEntry>,
        loans: List<LoanAccount>,
        expenses: List<Expense>,
        otherIncomes: List<OtherIncome>,
        trialBalance: List<TrialBalanceRow>
    ): List<ExcelSheet> {
        val tz = business?.timezone ?: "Africa/Dar_es_Salaam"
        return listOf(
            ExcelSheet(
                name = "Bank_Accounts",
                headers = listOf("accountName", "bankName", "accountNumber", "branchName", "balanceMinor", "isDefault"),
                rows = banks.map { b -> listOf(b.accountName, b.bankName, b.accountNumber, b.branchName, b.balanceMinor, b.isDefault) },
                numericColumns = setOf(4)
            ),
            ExcelSheet(
                name = "Cheques",
                headers = listOf("chequeNumber", "direction", "partyName", "bankName", "amountMinor", "dueDateIso", "status", "notes"),
                rows = cheques.map { c -> listOf(c.chequeNumber, c.direction, c.partyName, c.bankName, c.amountMinor, c.dueDateIso, c.status, c.notes) },
                numericColumns = setOf(4)
            ),
            ExcelSheet(
                name = "Loan_Accounts",
                headers = listOf("accountName", "lenderName", "principalMinor", "outstandingMinor", "interestRateBps", "emiMinor", "dueDateIso", "status"),
                rows = loans.map { l -> listOf(l.accountName, l.lenderName, l.principalMinor, l.outstandingMinor, l.interestRateBps, l.emiMinor, l.dueDateIso, l.status) },
                numericColumns = setOf(2, 3, 4, 5)
            ),
            ExcelSheet(
                name = "Expenses",
                headers = listOf("title", "category", "paymentMethod", "amountMinor", "notes", "date"),
                rows = expenses.map { e -> listOf(e.title, e.category, e.paymentMethod, e.amountMinor, e.notes, MoneyFormatter.formatTimestamp(e.createdAt, tz)) },
                numericColumns = setOf(3)
            ),
            ExcelSheet(
                name = "Other_Income",
                headers = listOf("title", "category", "paymentMethod", "amountMinor", "notes", "date"),
                rows = otherIncomes.map { i -> listOf(i.title, i.category, i.paymentMethod, i.amountMinor, i.notes, MoneyFormatter.formatTimestamp(i.createdAt, tz)) },
                numericColumns = setOf(3)
            ),
            ExcelSheet(
                name = "Trial_Balance",
                headers = listOf("code", "accountName", "accountType", "debitTotalMinor", "creditTotalMinor", "netBalanceMinor"),
                rows = trialBalance.map { t -> listOf(t.accountCode, t.accountName, t.accountType, t.debitTotalMinor, t.creditTotalMinor, t.netBalanceMinor) },
                numericColumns = setOf(3, 4, 5)
            )
        )
    }

    // -------------------------------------------------------------------------
    // Expenses Excel Export / Fill-in Template / Import (.xlsx & .csv)
    // -------------------------------------------------------------------------
    fun buildExpensesWorkbook(
        business: Business?,
        expenses: List<Expense>,
        isSwahili: Boolean = false
    ): List<ExcelSheet> {
        val tz = business?.timezone?.ifBlank { "Africa/Dar_es_Salaam" } ?: "Africa/Dar_es_Salaam"
        val dateFormat = business?.dateFormat?.ifBlank { "DD/MM/YYYY" } ?: "DD/MM/YYYY"
        val totalMinor = expenses.sumOf { it.amountMinor }
        val expenseRows = expenses.map { e ->
            listOf(
                e.expenseNumber,
                e.expenseDateIso,
                e.expenseTimeLabel,
                e.firmName,
                e.title,
                e.category,
                ExpenseCategoryCatalog.displayLabel(e.category, isSwahili),
                e.paymentMethod,
                e.amountMinor,
                e.taxEnabled,
                e.taxMinor,
                e.notes,
                MoneyFormatter.formatTimestamp(e.createdAt, tz, dateFormat)
            )
        }
        val categoryRows = expenses
            .groupBy { it.category.ifBlank { ExpenseCategoryCatalog.OPERATIONS } }
            .entries
            .sortedByDescending { entry -> entry.value.sumOf { it.amountMinor } }
            .map { (cat, list) ->
                val catTotal = list.sumOf { it.amountMinor }
                val share = if (totalMinor > 0L) (catTotal * 100.0) / totalMinor else 0.0
                listOf(
                    cat,
                    ExpenseCategoryCatalog.displayLabel(cat, isSwahili),
                    list.size,
                    catTotal,
                    String.format(Locale.US, "%.1f%%", share)
                )
            }
        return listOf(
            ExcelSheet(
                name = "Expenses",
                headers = listOf(
                    "expenseNumber", "expenseDateIso", "expenseTimeLabel", "firmName",
                    "title", "category", "categoryLabel", "paymentMethod",
                    "amountMinor", "taxEnabled", "taxMinor", "notes", "recordedAt"
                ),
                rows = expenseRows,
                numericColumns = setOf(8, 10)
            ),
            ExcelSheet(
                name = "Category_Summary",
                headers = listOf("categoryCode", "categoryLabel", "voucherCount", "totalAmountMinor", "sharePct"),
                rows = categoryRows,
                numericColumns = setOf(2, 3)
            )
        )
    }

    fun buildExpenseImportTemplateWorkbook(
        currency: String = "TZS",
        isSwahili: Boolean = false
    ): List<ExcelSheet> {
        val sampleOneAmount = MoneyFormatter.minorToPlainInput(
            if (MoneyFormatter.isTwoDecimalCurrency(currency)) 5000L else 50000L,
            currency
        )
        val sampleTwoAmount = MoneyFormatter.minorToPlainInput(
            if (MoneyFormatter.isTwoDecimalCurrency(currency)) 1500L else 15000L,
            currency
        )
        val guideRows = ExpenseCategoryCatalog.options.map { opt ->
            listOf(opt.code, opt.label(false), opt.label(true), "CASH / MPESA / BANK_TRANSFER / CARD")
        }
        return listOf(
            ExcelSheet(
                name = "Expenses_Template",
                headers = listOf(
                    "expenseNumber", "expenseDateIso", "expenseTimeLabel", "firmName",
                    "title", "category", "paymentMethod", "amount",
                    "taxEnabled", "taxAmount", "notes"
                ),
                rows = listOf(
                    listOf(
                        "EXP-1001", "2026-03-15", "09:30", "TANESCO",
                        if (isSwahili) "LUKU ya Duka" else "Monthly Electricity Token",
                        ExpenseCategoryCatalog.UTILITIES, "MPESA", sampleOneAmount,
                        false, "0", if (isSwahili) "Mita kuu ya duka" else "Main shop meter"
                    ),
                    listOf(
                        "EXP-1002", "2026-03-15", "14:15", "Stationery Hub",
                        if (isSwahili) "Roli za karatasi ya risiti" else "Receipt Printer Paper Rolls",
                        ExpenseCategoryCatalog.OFFICE_SUPPLIES, "CASH", sampleTwoAmount,
                        false, "0", if (isSwahili) "Pakiti 20 za risiti" else "20 thermal rolls"
                    )
                ),
                numericColumns = setOf(7, 9)
            ),
            ExcelSheet(
                name = "Categories_Guide",
                headers = listOf("Category Code", "English Name", "Swahili Name", "Allowed Payment Methods"),
                rows = guideRows
            )
        )
    }

    fun buildExpenseImportTemplateCsv(currency: String = "TZS", isSwahili: Boolean = false): String {
        val sampleOneAmount = MoneyFormatter.minorToPlainInput(
            if (MoneyFormatter.isTwoDecimalCurrency(currency)) 5000L else 50000L,
            currency
        )
        val sampleTwoAmount = MoneyFormatter.minorToPlainInput(
            if (MoneyFormatter.isTwoDecimalCurrency(currency)) 1500L else 15000L,
            currency
        )
        val rows = listOf(
            listOf(
                "EXP-1001", "2026-03-15", "09:30", "TANESCO",
                if (isSwahili) "LUKU ya Duka" else "Monthly Electricity Token",
                ExpenseCategoryCatalog.UTILITIES, "MPESA", sampleOneAmount,
                "false", "0", if (isSwahili) "Mita kuu ya duka" else "Main shop meter"
            ),
            listOf(
                "EXP-1002", "2026-03-15", "14:15", "Stationery Hub",
                if (isSwahili) "Roli za karatasi ya risiti" else "Receipt Printer Paper Rolls",
                ExpenseCategoryCatalog.OFFICE_SUPPLIES, "CASH", sampleTwoAmount,
                "false", "0", if (isSwahili) "Pakiti 20 za risiti" else "20 thermal rolls"
            )
        )
        val headers = listOf(
            "expenseNumber", "expenseDateIso", "expenseTimeLabel", "firmName",
            "title", "category", "paymentMethod", "amount",
            "taxEnabled", "taxAmount", "notes"
        )
        val sb = StringBuilder()
        fun escCsv(raw: String) = "\"${raw.replace("\"", "\"\"")}\""
        sb.appendLine(headers.joinToString(",") { escCsv(it) })
        rows.forEach { row -> sb.appendLine(row.joinToString(",") { escCsv(it) }) }
        return sb.toString()
    }

    fun parseExpensesFromSpreadsheetBytes(
        bytes: ByteArray,
        currency: String = "TZS",
        defaultDateIso: String = ""
    ): List<ExpenseImportCandidate> {
        val table = parseSpreadsheetBytes(bytes)
        if (table.size <= 1) return emptyList()
        val header = table.first().map { normalizeHeader(it) }
        fun idxOf(vararg aliases: String): Int {
            for (a in aliases) {
                val found = header.indexOf(a)
                if (found >= 0) return found
            }
            return -1
        }
        val numIdx = idxOf("expensenumber", "voucherno", "voucher", "expno", "number", "ref", "namba")
        val dateIdx = idxOf("expensedateiso", "expensedate", "date", "tarehe")
        val timeIdx = idxOf("expensetimelabel", "time", "muda")
        val firmIdx = idxOf("firmname", "vendorfirm", "vendor", "payee", "supplier", "merchant", "mpokeajiduka")
        val titleIdx = idxOf("title", "description", "expensedescription", "particulars", "item", "name", "maelezo", "matumizi")
        val catIdx = idxOf("category", "categorycode", "group", "kundi", "aina")
        val methodIdx = idxOf("paymentmethod", "method", "payment", "mode", "malipo", "njiayamalipo")
        val amtMinorIdx = idxOf("amountminor")
        val amtIdx = if (amtMinorIdx >= 0) amtMinorIdx else idxOf("amount", "total", "cost", "kiasi", "gharama")
        val taxEnabledIdx = idxOf("taxenabled", "includetax", "vat", "taxable")
        val taxMinorIdx = idxOf("taxminor")
        val taxIdx = if (taxMinorIdx >= 0) taxMinorIdx else idxOf("taxamount", "tax", "kodi")
        val notesIdx = idxOf("notes", "note", "remarks", "maoni")

        fun parseSpreadsheetMoney(raw: String, isMinorColumn: Boolean): Long {
            val cleaned = raw.trim()
                .replace(Regex("[^0-9.,\\-]"), "")
                .replace(",", "")
            if (cleaned.isBlank() || cleaned == "-") return 0L
            return if (isMinorColumn) {
                cleaned.toBigDecimalOrNull()?.setScale(0, java.math.RoundingMode.HALF_UP)?.toLong() ?: 0L
            } else {
                MoneyFormatter.parseInputToMinor(cleaned, currency)
            }
        }

        return table.drop(1).mapNotNull { cols ->
            val firstCol = cols.firstOrNull()?.trim().orEmpty()
            if (firstCol.equals("TOTAL", ignoreCase = true) || firstCol.equals("GRAND TOTAL", ignoreCase = true)) {
                return@mapNotNull null
            }
            if (cols.all { it.isBlank() }) return@mapNotNull null

            val title = if (titleIdx >= 0) cols.getOrNull(titleIdx)?.trim().orEmpty()
            else cols.getOrNull(4)?.trim().orEmpty()

            val amtRaw = if (amtIdx >= 0) cols.getOrNull(amtIdx).orEmpty() else cols.getOrNull(7).orEmpty()
            val amountMinor = parseSpreadsheetMoney(amtRaw, isMinorColumn = amtMinorIdx >= 0)

            val taxRaw = if (taxIdx >= 0) cols.getOrNull(taxIdx).orEmpty() else ""
            val taxMinor = if (taxRaw.isNotBlank()) parseSpreadsheetMoney(taxRaw, isMinorColumn = taxMinorIdx >= 0) else 0L
            val taxEnabledRaw = if (taxEnabledIdx >= 0) cols.getOrNull(taxEnabledIdx)?.trim().orEmpty() else ""
            val taxEnabled = taxEnabledRaw.equals("true", true) || taxEnabledRaw == "1" || taxMinor > 0L

            val categoryRaw = if (catIdx >= 0) cols.getOrNull(catIdx)?.trim().orEmpty() else cols.getOrNull(5)?.trim().orEmpty()
            val methodRaw = if (methodIdx >= 0) cols.getOrNull(methodIdx)?.trim().orEmpty() else cols.getOrNull(6)?.trim().orEmpty()
            val dateRaw = if (dateIdx >= 0) cols.getOrNull(dateIdx)?.trim().orEmpty() else cols.getOrNull(1)?.trim().orEmpty()

            ExpenseImportCandidate(
                expenseNumber = if (numIdx >= 0) cols.getOrNull(numIdx)?.trim().orEmpty() else cols.getOrNull(0)?.trim().orEmpty(),
                expenseDateIso = dateRaw.ifBlank { defaultDateIso },
                expenseTimeLabel = if (timeIdx >= 0) cols.getOrNull(timeIdx)?.trim().orEmpty() else cols.getOrNull(2)?.trim().orEmpty(),
                firmName = if (firmIdx >= 0) cols.getOrNull(firmIdx)?.trim().orEmpty() else cols.getOrNull(3)?.trim().orEmpty(),
                title = title,
                category = categoryRaw.ifBlank { ExpenseCategoryCatalog.OPERATIONS },
                paymentMethod = methodRaw.ifBlank { "CASH" },
                amountMinor = amountMinor.coerceAtLeast(0L),
                taxEnabled = taxEnabled,
                taxMinor = taxMinor.coerceAtLeast(0L),
                notes = if (notesIdx >= 0) cols.getOrNull(notesIdx)?.trim().orEmpty() else cols.getOrNull(10)?.trim().orEmpty()
            )
        }
    }

    fun buildAuditLogsWorkbook(records: List<AuditRecordView>, tz: String, dateFormat: String): List<ExcelSheet> = listOf(
        ExcelSheet(
            name = "Audit_Trail",
            headers = listOf("id", "timestamp", "action", "entityType", "actorName", "actorRole", "actorUid", "details"),
            rows = records.map { r ->
                listOf(
                    r.id,
                    MoneyFormatter.formatEpochMillis(r.createdAtEpochMs, tz, dateFormat),
                    r.action, r.entityType, r.actorName, r.actorRole, r.actorUid, r.details
                )
            }
        )
    )

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------
    private fun colIndexToLetter(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.append(('A'.code + (n % 26)).toChar())
            n = n / 26 - 1
        }
        return sb.reverse().toString()
    }

    private fun cellRefToColIndex(cellRef: String): Int? {
        val letters = cellRef.takeWhile { it.isLetter() }.uppercase(Locale.US)
        if (letters.isEmpty()) return null
        var acc = 0
        for (ch in letters) {
            acc = acc * 26 + (ch - 'A' + 1)
        }
        return acc - 1
    }

    private fun normalizeHeader(raw: String): String =
        raw.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")

    private fun escapeXml(raw: String): String = buildString(raw.length) {
        for (ch in raw) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> if (ch.code >= 32 || ch == '\n' || ch == '\r' || ch == '\t') append(ch)
            }
        }
    }

    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                    current.append('"')
                    i++
                }
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result.add(current.toString().trim())
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString().trim())
        return result
    }
}
