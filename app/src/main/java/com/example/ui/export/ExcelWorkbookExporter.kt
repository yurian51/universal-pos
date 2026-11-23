package com.example.ui.export

import android.content.Context
import android.net.Uri
import com.example.domain.model.AppBrand
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ExcelSheetData(
    val sheetName: String,
    val title: String,
    val subtitle: String = "",
    val kpis: List<Pair<String, String>> = emptyList(),
    val headers: List<String>,
    val rows: List<List<String>>,
    val totalsRow: List<String> = emptyList(),
    val rightAlignedColumns: Set<Int> = emptySet(),
    val sectionRowIndices: Set<Int> = emptySet(),
    val freezeHeader: Boolean = true
)

/**
 * Pure-Kotlin OOXML (.xlsx) workbook generator using ZipOutputStream.
 * Produces multi-sheet Excel workbooks with styled header rows, grid borders,
 * right-aligned monetary columns, bold totals footers, and auto-fitted column widths.
 */
object ExcelWorkbookExporter {

    fun writeWorkbookToUri(
        context: Context,
        uri: Uri,
        sheets: List<ExcelSheetData>,
        businessName: String = AppBrand.APP_NAME,
        businessLogoBase64: String = "",
        accentColorHex: String = "#1D4ED8"
    ): Result<Unit> {
        return try {
            require(sheets.isNotEmpty()) { "At least one worksheet is required." }
            val bytes = buildWorkbookBytes(sheets, businessName, businessLogoBase64, accentColorHex)
            val outStream = if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                val target = File(uri.path!!)
                target.parentFile?.mkdirs()
                target.outputStream()
            } else {
                context.contentResolver.openOutputStream(uri)
                    ?: error("Unable to open output stream for $uri")
            }
            outStream.use { it.write(bytes) }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun buildWorkbookBytes(
        sheets: List<ExcelSheetData>,
        businessName: String = AppBrand.APP_NAME,
        businessLogoBase64: String = "",
        accentColorHex: String = "#1D4ED8"
    ): ByteArray {
        val sanitizedSheets = sheets.mapIndexed { idx, s ->
            val cleanName = s.sheetName
                .replace(Regex("[\\\\/?*\\[\\]:]"), " ")
                .trim()
                .ifBlank { "Sheet${idx + 1}" }
                .take(28)
            s.copy(sheetName = cleanName)
        }.let { list ->
            val used = mutableSetOf<String>()
            list.mapIndexed { idx, s ->
                var candidate = s.sheetName
                var n = 2
                while (!used.add(candidate.lowercase(Locale.US))) {
                    val suffix = "_$n"
                    candidate = s.sheetName.take(31 - suffix.length) + suffix
                    n++
                }
                s.copy(sheetName = candidate)
            }
        }

        val logoBytes = decodeLogoBytes(businessLogoBase64)
        val logoExtension = logoBytes?.let { if (it.first == "jpeg") "jpg" else "png" }
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", buildContentTypesXml(sanitizedSheets.size, logoExtension))
            writeZipEntry(zip, "_rels/.rels", buildRootRelsXml())
            writeZipEntry(zip, "xl/workbook.xml", buildWorkbookXml(sanitizedSheets))
            writeZipEntry(zip, "xl/_rels/workbook.xml.rels", buildWorkbookRelsXml(sanitizedSheets.size))
            writeZipEntry(zip, "xl/styles.xml", buildStylesXml(accentColorHex))
            sanitizedSheets.forEachIndexed { idx, sheet ->
                writeZipEntry(
                    zip,
                    "xl/worksheets/sheet${idx + 1}.xml",
                    buildWorksheetXml(sheet, businessName, logoBytes != null)
                )
                if (logoBytes != null) {
                    writeZipEntry(zip, "xl/worksheets/_rels/sheet${idx + 1}.xml.rels", buildWorksheetDrawingRels(idx + 1))
                    writeZipEntry(zip, "xl/drawings/drawing${idx + 1}.xml", buildDrawingXml(sanitizedSheets[idx].headers.size.coerceAtLeast(2)))
                    writeZipEntry(zip, "xl/drawings/_rels/drawing${idx + 1}.xml.rels", buildDrawingImageRels(logoExtension!!))
                }
            }
            if (logoBytes != null && logoExtension != null) {
                zip.putNextEntry(ZipEntry("xl/media/business-logo.$logoExtension"))
                zip.write(logoBytes.second)
                zip.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    private fun writeZipEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun buildContentTypesXml(sheetCount: Int, logoExtension: String?): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        if (logoExtension != null) {
            val imageType = if (logoExtension == "jpg") "image/jpeg" else "image/png"
            append("""<Default Extension="$logoExtension" ContentType="$imageType"/>""")
        }
        append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
        for (i in 1..sheetCount) {
            append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
            if (logoExtension != null) {
                append("""<Override PartName="/xl/drawings/drawing$i.xml" ContentType="application/vnd.openxmlformats-officedocument.drawing+xml"/>""")
            }
        }
        append("</Types>")
    }

    private fun buildRootRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>""".trimIndent()

    private fun buildWorkbookXml(sheets: List<ExcelSheetData>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        append("<sheets>")
        sheets.forEachIndexed { idx, s ->
            append("""<sheet name="${xmlEsc(s.sheetName)}" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>""")
        }
        append("</sheets></workbook>")
    }

    private fun buildWorkbookRelsXml(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..sheetCount) {
            append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        }
        append("""<Relationship Id="rId${sheetCount + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        append("</Relationships>")
    }

    /**
     * Style indices (cellXfs):
     * 0 = Default body left
     * 1 = Title banner (14pt bold navy)
     * 2 = Subtitle muted
     * 3 = Table header (white bold on #1E293B dark slate + thin border)
     * 4 = Body cell left + border
     * 5 = Body cell right-aligned (#,##0 numFmt for numbers) + border
     * 6 = Zebra row left (#F8FAFC) + border
     * 7 = Zebra row right (#F8FAFC, #,##0 numFmt for numbers) + border
     * 8 = Totals footer left (#E2E8F0 bold) + medium top / double bottom border
     * 9 = Totals footer right (#E2E8F0 bold, #,##0 numFmt) + medium top / double bottom border
     * 10 = KPI label bold (#EEF2FF) + border
     * 11 = KPI value bold right (#FFFFFF) + border
     * 12 = Statement section banner (#E0E7FF bold navy) + border
     */
    private fun buildStylesXml(accentColorHex: String): String {
        val hexClean = accentColorHex.removePrefix("#").takeIf { it.matches(Regex("(?i)^[0-9a-f]{6}$")) }.orEmpty().ifBlank { "1D4ED8" }.uppercase(Locale.US)
        val accent = "FF$hexClean"
        val r = hexClean.substring(0, 2).toInt(16)
        val g = hexClean.substring(2, 4).toInt(16)
        val b = hexClean.substring(4, 6).toInt(16)
        fun tintHex(weight: Float): String {
            val tr = (r * weight + 255f * (1f - weight)).toInt().coerceIn(0, 255)
            val tg = (g * weight + 255f * (1f - weight)).toInt().coerceIn(0, 255)
            val tb = (b * weight + 255f * (1f - weight)).toInt().coerceIn(0, 255)
            return String.format(Locale.US, "FF%02X%02X%02X", tr, tg, tb)
        }
        val kpiTint = tintHex(0.08f)
        val sectionTint = tintHex(0.15f)
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="5">
    <font><sz val="10"/><name val="Calibri"/><color rgb="FF0F172A"/></font>
    <font><b/><sz val="14"/><name val="Calibri"/><color rgb="FF0F172A"/></font>
    <font><sz val="10"/><name val="Calibri"/><color rgb="FF475569"/></font>
    <font><b/><sz val="10"/><name val="Calibri"/><color rgb="FFFFFFFF"/></font>
    <font><b/><sz val="10"/><name val="Calibri"/><color rgb="FF0F172A"/></font>
  </fonts>
  <fills count="7">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="$accent"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFF8FAFC"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFE2E8F0"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="$kpiTint"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="$sectionTint"/></patternFill></fill>
  </fills>
  <borders count="3">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFCBD5E1"/></left>
      <right style="thin"><color rgb="FFCBD5E1"/></right>
      <top style="thin"><color rgb="FFCBD5E1"/></top>
      <bottom style="thin"><color rgb="FFCBD5E1"/></bottom>
    </border>
    <border>
      <left style="thin"><color rgb="FF94A3B8"/></left>
      <right style="thin"><color rgb="FF94A3B8"/></right>
      <top style="medium"><color rgb="$accent"/></top>
      <bottom style="double"><color rgb="$accent"/></bottom>
    </border>
  </borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="13">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>
    <xf numFmtId="0" fontId="2" fillId="0" borderId="0" xfId="0" applyFont="1"/>
    <xf numFmtId="0" fontId="3" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf>
    <xf numFmtId="3" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="0" fontId="0" fillId="3" borderId="1" xfId="0" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf>
    <xf numFmtId="3" fontId="0" fillId="3" borderId="1" xfId="0" applyNumberFormat="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="0" fontId="4" fillId="4" borderId="2" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf>
    <xf numFmtId="3" fontId="4" fillId="4" borderId="2" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="0" fontId="4" fillId="5" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf>
    <xf numFmtId="0" fontId="4" fillId="0" borderId="1" xfId="0" applyFont="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="0" fontId="4" fillId="6" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf>
  </cellXfs>
</styleSheet>""".trimIndent()
    }


    private fun decodeLogoBytes(base64: String): Pair<String, ByteArray>? {
        if (base64.isBlank()) return null
        return runCatching {
            val bytes = java.util.Base64.getDecoder().decode(base64)
            require(bytes.isNotEmpty()) { "Business logo is empty" }
            val isJpeg = bytes.size >= 3 &&
                bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
            val isPng = bytes.size >= 8 &&
                bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
            require(isJpeg || isPng) { "Business logo must be a PNG or JPEG image" }
            (if (isJpeg) "jpeg" else "png") to bytes
        }.getOrNull()
    }

    private fun buildWorksheetDrawingRels(sheetNumber: Int): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/drawing" Target="../drawings/drawing$sheetNumber.xml"/>
</Relationships>""".trimIndent()

    private fun buildDrawingImageRels(logoExtension: String): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="../media/business-logo.$logoExtension"/>
</Relationships>""".trimIndent()

    private fun buildDrawingXml(columnCount: Int): String {
        val startColumn = (columnCount - 1).coerceAtLeast(1)
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<xdr:wsDr xmlns:xdr="http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
  <xdr:twoCellAnchor editAs="oneCell">
    <xdr:from><xdr:col>$startColumn</xdr:col><xdr:colOff>25000</xdr:colOff><xdr:row>0</xdr:row><xdr:rowOff>25000</xdr:rowOff></xdr:from>
    <xdr:to><xdr:col>${startColumn + 1}</xdr:col><xdr:colOff>90000</xdr:colOff><xdr:row>2</xdr:row><xdr:rowOff>90000</xdr:rowOff></xdr:to>
    <xdr:pic>
      <xdr:nvPicPr><xdr:cNvPr id="1" name="Business Logo" descr="Business logo"/><xdr:cNvPicPr><a:picLocks noChangeAspect="1"/></xdr:cNvPicPr></xdr:nvPicPr>
      <xdr:blipFill><a:blip r:embed="rId1" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"/><a:stretch><a:fillRect/></a:stretch></xdr:blipFill>
      <xdr:spPr><a:prstGeom prst="ellipse"><a:avLst/></a:prstGeom></xdr:spPr>
    </xdr:pic>
    <xdr:clientData/>
  </xdr:twoCellAnchor>
</xdr:wsDr>""".trimIndent()
    }

    private fun buildWorksheetXml(sheet: ExcelSheetData, businessName: String, hasLogo: Boolean): String {
        val colCount = maxOf(
            sheet.headers.size,
            sheet.rows.maxOfOrNull { it.size } ?: 0,
            sheet.totalsRow.size,
            2
        )
        val colWidths = IntArray(colCount) { 14 }
        sheet.headers.forEachIndexed { c, h ->
            colWidths[c] = maxOf(colWidths[c], (h.length + 4).coerceIn(12, 42))
        }
        sheet.rows.take(120).forEach { r ->
            r.forEachIndexed { c, cell ->
                if (c < colCount) colWidths[c] = maxOf(colWidths[c], (cell.length + 3).coerceIn(12, 42))
            }
        }
        sheet.totalsRow.forEachIndexed { c, cell ->
            if (c < colCount) colWidths[c] = maxOf(colWidths[c], (cell.length + 4).coerceIn(12, 42))
        }

        val generatedAt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        val sheetDataXml = StringBuilder()

        var rowIdx = 1
        // Title row
        sheetDataXml.append(buildRowXml(rowIdx++, listOf("$businessName — ${sheet.title}"), styleResolver = { _, _ -> 1 }))
        // Subtitle + generated timestamp
        val sub = listOfNotNull(sheet.subtitle.takeIf { it.isNotBlank() }, "Generated: $generatedAt").joinToString(" | ")
        sheetDataXml.append(buildRowXml(rowIdx++, listOf(sub), styleResolver = { _, _ -> 2 }))
        rowIdx++ // blank gap

        // KPI rows
        if (sheet.kpis.isNotEmpty()) {
            sheet.kpis.forEach { (k, v) ->
                sheetDataXml.append(
                    buildRowXml(
                        rowIdx++,
                        listOf(k, v),
                        styleResolver = { col, _ -> if (col == 0) 10 else 11 }
                    )
                )
            }
            rowIdx++ // blank gap
        }

        val headerRowNum = if (sheet.headers.isNotEmpty()) {
            val rNum = rowIdx++
            sheetDataXml.append(buildRowXml(rNum, sheet.headers, styleResolver = { _, _ -> 3 }))
            rNum
        } else 0

        // Data rows
        sheet.rows.forEachIndexed { idx, row ->
            val isSection = idx in sheet.sectionRowIndices
            val isZebra = !isSection && idx % 2 == 1
            sheetDataXml.append(
                buildRowXml(rowIdx++, row) { col, valStr ->
                    val right = col in sheet.rightAlignedColumns || looksNumericCell(valStr)
                    when {
                        isSection -> 12
                        isZebra && right -> 7
                        isZebra -> 6
                        right -> 5
                        else -> 4
                    }
                }
            )
        }

        // Totals / Closing footer row
        if (sheet.totalsRow.isNotEmpty()) {
            sheetDataXml.append(
                buildRowXml(rowIdx++, sheet.totalsRow) { col, valStr ->
                    val right = col in sheet.rightAlignedColumns || looksNumericCell(valStr)
                    if (right) 9 else 8
                }
            )
        }

        rowIdx++
        sheetDataXml.append(buildRowXml(rowIdx, listOf("${AppBrand.APP_NAME} | ${AppBrand.FOOTER_LINE}"), styleResolver = { _, _ -> 2 }))

        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        sb.append("""<sheetPr><pageSetUpPr fitToPage="1"/></sheetPr>""")
        if (sheet.freezeHeader && headerRowNum > 0) {
            val topLeftRow = headerRowNum + 1
            sb.append("""<sheetViews><sheetView tabSelected="1" workbookViewId="0"><pane ySplit="$headerRowNum" topLeftCell="A$topLeftRow" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
        }
        sb.append("<cols>")
        for (c in 0 until colCount) {
            sb.append("""<col min="${c + 1}" max="${c + 1}" width="${colWidths[c]}" customWidth="1"/>""")
        }
        sb.append("</cols>")
        sb.append("<sheetData>")
        sb.append(sheetDataXml)
        sb.append("</sheetData>")
        sb.append("""<pageSetup orientation="landscape" fitToWidth="1" fitToHeight="0"/>""")
        if (hasLogo) sb.append("""<drawing r:id="rId1"/>""")
        sb.append("</worksheet>")
        return sb.toString()
    }

    private fun buildRowXml(
        rowNum: Int,
        cells: List<String>,
        styleResolver: (colIdx: Int, value: String) -> Int
    ): String = buildString {
        append("""<row r="$rowNum">""")
        cells.forEachIndexed { colIdx, raw ->
            val ref = "${colLetter(colIdx)}$rowNum"
            val style = styleResolver(colIdx, raw)
            val pureNum = raw.trim().toDoubleOrNull()
            if (pureNum != null && !raw.trim().startsWith("0") && raw.trim().length <= 14 && style in listOf(4, 5, 6, 7, 8, 9)) {
                append("""<c r="$ref" s="$style"><v>${raw.trim()}</v></c>""")
            } else {
                append("""<c r="$ref" t="inlineStr" s="$style"><is><t>${xmlEsc(raw)}</t></is></c>""")
            }
        }
        append("</row>")
    }

    private fun looksNumericCell(raw: String): Boolean {
        val t = raw.trim()
        if (t.isEmpty() || t == "-") return false
        return t.endsWith("%") || t.matches(Regex("^-?(TZS|KES|USD|EUR|GBP|UGX|AED)?\\s?[0-9,]+(\\.[0-9]+)?$"))
    }

    private fun colLetter(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.insert(0, ('A' + (n % 26)))
            n = (n / 26) - 1
        }
        return sb.toString()
    }

    private fun xmlEsc(raw: String): String = buildString(raw.length) {
        for (ch in raw) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> if (ch.code == 0x9 || ch.code == 0xA || ch.code == 0xD || ch.code >= 0x20) append(ch)
            }
        }
    }
}
