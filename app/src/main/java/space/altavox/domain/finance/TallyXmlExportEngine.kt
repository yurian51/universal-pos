package space.altavox.domain.finance

import space.altavox.domain.model.JournalEntry
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class TallyXmlExportResult(
    val xml: String,
    val exportedCount: Int,
    val skippedCount: Int,
    val skippedReasons: List<String>
)

object TallyXmlExportEngine {
    fun exportJournalVouchers(
        companyName: String,
        entries: List<JournalEntry>,
        timeZoneId: String = "Africa/Dar_es_Salaam"
    ): TallyXmlExportResult {
        val skipped = mutableListOf<String>()
        val vouchers = entries.mapNotNull { entry ->
            val label = entry.entryNumber.ifBlank { entry.id }
            val timestamp = entry.createdAt?.toDate()?.time
            if (timestamp == null) {
                skipped += "$label: missing posting date"
                return@mapNotNull null
            }
            if (entry.totalDebitMinor <= 0L || entry.totalDebitMinor != entry.totalCreditMinor || entry.lines.size < 2) {
                skipped += "$label: journal totals are invalid or unbalanced"
                return@mapNotNull null
            }
            val normalized = entry.lines.map { line ->
                val name = (line["accountName"] as? String).orEmpty().trim()
                val debit = (line["debitMinor"] as? Number)?.toLong() ?: 0L
                val credit = (line["creditMinor"] as? Number)?.toLong() ?: 0L
                Triple(name, debit, credit)
            }
            val invalid = normalized.any { (name, debit, credit) ->
                name.isBlank() || debit < 0L || credit < 0L ||
                    (debit > 0L && credit > 0L) || (debit == 0L && credit == 0L)
            }
            val debitSum = normalized.sumOf { it.second }
            val creditSum = normalized.sumOf { it.third }
            if (invalid || debitSum != entry.totalDebitMinor ||
                creditSum != entry.totalCreditMinor || debitSum != creditSum
            ) {
                skipped += "$label: journal lines are incomplete or unbalanced"
                return@mapNotNull null
            }
            val date = SimpleDateFormat("yyyyMMdd", Locale.US).apply {
                timeZone = TimeZone.getTimeZone(timeZoneId)
            }.format(Date(timestamp))
            val ledgerEntries = normalized.joinToString("\n") { (name, debit, credit) ->
                buildString {
                    if (debit > 0L) append(ledgerEntryXml(name, debit, true))
                    if (credit > 0L) append(ledgerEntryXml(name, credit, false))
                }
            }
            buildString {
                appendLine("""<TALLYMESSAGE xmlns:UDF="TallyUDF">""")
                appendLine("""  <VOUCHER VCHTYPE="Journal" ACTION="Create" OBJVIEW="Accounting Voucher View">""")
                appendLine("""    <DATE>$date</DATE>""")
                appendLine("""    <VOUCHERTYPENAME>Journal</VOUCHERTYPENAME>""")
                appendLine("""    <VOUCHERNUMBER>${xmlEscape(label)}</VOUCHERNUMBER>""")
                appendLine("""    <NARRATION>${xmlEscape(entry.description)}</NARRATION>""")
                appendLine("""    <PERSISTEDVIEW>Accounting Voucher View</PERSISTEDVIEW>""")
                appendLine("""    <ISINVOICE>No</ISINVOICE>""")
                ledgerEntries.lines().filter { it.isNotBlank() }.forEach { line ->
                    appendLine("    $line")
                }
                appendLine("""  </VOUCHER>""")
                append("""</TALLYMESSAGE>""")
            }
        }
        val xml = buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            appendLine("<ENVELOPE>")
            appendLine("  <HEADER>")
            appendLine("    <TALLYREQUEST>Import Data</TALLYREQUEST>")
            appendLine("  </HEADER>")
            appendLine("  <BODY>")
            appendLine("    <IMPORTDATA>")
            appendLine("      <REQUESTDESC>")
            appendLine("        <REPORTNAME>Vouchers</REPORTNAME>")
            appendLine("        <STATICVARIABLES>")
            appendLine("          <SVCURRENTCOMPANY>${xmlEscape(companyName)}</SVCURRENTCOMPANY>")
            appendLine("          <SVEXPORTFORMAT>${'$'}${'$'}SysName:XML</SVEXPORTFORMAT>")
            appendLine("        </STATICVARIABLES>")
            appendLine("      </REQUESTDESC>")
            appendLine("      <REQUESTDATA>")
            vouchers.forEach { voucherXml ->
                voucherXml.lines().forEach { line ->
                    appendLine("        $line")
                }
            }
            appendLine("      </REQUESTDATA>")
            appendLine("    </IMPORTDATA>")
            appendLine("  </BODY>")
            append("</ENVELOPE>")
        }
        return TallyXmlExportResult(xml, vouchers.size, skipped.size, skipped)
    }

    private fun ledgerEntryXml(name: String, minor: Long, isDebit: Boolean): String {
        val amount = BigDecimal.valueOf(minor, 2).setScale(2, RoundingMode.UNNECESSARY)
        val signed = if (isDebit) amount.negate() else amount
        val positive = if (isDebit) "Yes" else "No"
        return buildString {
            appendLine("<ALLLEDGERENTRIES.LIST>")
            appendLine("  <LEDGERNAME>${xmlEscape(name)}</LEDGERNAME>")
            appendLine("  <ISDEEMEDPOSITIVE>$positive</ISDEEMEDPOSITIVE>")
            appendLine("  <AMOUNT>$signed</AMOUNT>")
            append("</ALLLEDGERENTRIES.LIST>")
        }
    }

    private fun xmlEscape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
