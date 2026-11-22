package com.example.domain.finance

import com.example.domain.model.JournalEntry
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
        currency: String = "TZS",
        timeZoneId: String = "Africa/Dar_es_Salaam"
    ): TallyXmlExportResult {
        val skipped = mutableListOf<String>()
        val vouchers = entries.mapNotNull { entry ->
            val timestamp = entry.createdAt?.toDate()?.time
            if (timestamp == null) {
                skipped += "${entry.entryNumber.ifBlank { entry.id }}: missing posting date"
                return@mapNotNull null
            }
            if (entry.totalDebitMinor <= 0L || entry.totalDebitMinor != entry.totalCreditMinor || entry.lines.size < 2) {
                skipped += "${entry.entryNumber.ifBlank { entry.id }}: journal totals are invalid or unbalanced"
                return@mapNotNull null
            }
            val normalized = entry.lines.map { line ->
                val code = (line["accountCode"] as? String).orEmpty().trim()
                val name = (line["accountName"] as? String).orEmpty().trim().ifBlank { code }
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
            if (invalid || debitSum != entry.totalDebitMinor || creditSum != entry.totalCreditMinor || debitSum != creditSum) {
                skipped += "${entry.entryNumber.ifBlank { entry.id }}: journal lines are incomplete or unbalanced"
                return@mapNotNull null
            }
            val dateFormat = SimpleDateFormat("yyyyMMdd", Locale.US).apply {
                timeZone = TimeZone.getTimeZone(timeZoneId)
            }
            val date = dateFormat.format(Date(timestamp))
            val ledgerEntries = normalized.joinToString("") { (name, debit, credit) ->
                buildString {
                    if (debit > 0L) append(ledgerEntryXml(name, debit, true))
                    if (credit > 0L) append(ledgerEntryXml(name, credit, false))
                }
            }
            """
            <TALLYMESSAGE xmlns:UDF="TallyUDF">
              <VOUCHER VCHTYPE="Journal" ACTION="Create" OBJVIEW="Accounting Voucher View">
                <DATE>$date</DATE>
                <VOUCHERTYPENAME>Journal</VOUCHERTYPENAME>
                <VOUCHERNUMBER>${xmlEscape(entry.entryNumber.ifBlank { entry.id })}</VOUCHERNUMBER>
                <NARRATION>${xmlEscape(entry.description)}</NARRATION>
                <PERSISTEDVIEW>Accounting Voucher View</PERSISTEDVIEW>
                <ISINVOICE>No</ISINVOICE>
                $ledgerEntries
              </VOUCHER>
            </TALLYMESSAGE>
            """.trimIndent()
        }
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <ENVELOPE>
              <HEADER>
                <TALLYREQUEST>Import Data</TALLYREQUEST>
              </HEADER>
              <BODY>
                <IMPORTDATA>
                  <REQUESTDESC>
                    <REPORTNAME>Vouchers</REPORTNAME>
                    <STATICVARIABLES>
                      <SVCURRENTCOMPANY>${xmlEscape(companyName)}</SVCURRENTCOMPANY>
                      <SVCURRENTDATE></SVCURRENTDATE>
                      <SVEXPORTFORMAT>${'
                      <CURRENCYNAME>${xmlEscape(currency)}</CURRENCYNAME>
                    </STATICVARIABLES>
                  </REQUESTDESC>
                  <REQUESTDATA>
                    ${vouchers.joinToString("\n")}
                  </REQUESTDATA>
                </IMPORTDATA>
              </BODY>
            </ENVELOPE>
        """.trimIndent()
        return TallyXmlExportResult(xml, vouchers.size, skipped.size, skipped)
    }

    private fun ledgerEntryXml(name: String, minor: Long, isDebit: Boolean): String {
        val amount = BigDecimal.valueOf(minor, 2).setScale(2, RoundingMode.UNNECESSARY)
        val signed = if (isDebit) amount.negate() else amount
        val positive = if (isDebit) "Yes" else "No"
        return """
            <ALLLEDGERENTRIES.LIST>
              <LEDGERNAME>${xmlEscape(name)}</LEDGERNAME>
              <ISDEEMEDPOSITIVE>$positive</ISDEEMEDPOSITIVE>
              <AMOUNT>$signed</AMOUNT>
            </ALLLEDGERENTRIES.LIST>
        """.trimIndent()
    }

    private fun xmlEscape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
}${'
                      <CURRENCYNAME>${xmlEscape(currency)}</CURRENCYNAME>
                    </STATICVARIABLES>
                  </REQUESTDESC>
                  <REQUESTDATA>
                    ${vouchers.joinToString("\n")}
                  </REQUESTDATA>
                </IMPORTDATA>
              </BODY>
            </ENVELOPE>
        """.trimIndent()
        return TallyXmlExportResult(xml, vouchers.size, skipped.size, skipped)
    }

    private fun ledgerEntryXml(name: String, minor: Long, isDebit: Boolean): String {
        val amount = BigDecimal.valueOf(minor, 2).setScale(2, RoundingMode.UNNECESSARY)
        val signed = if (isDebit) amount.negate() else amount
        val positive = if (isDebit) "Yes" else "No"
        return """
            <ALLLEDGERENTRIES.LIST>
              <LEDGERNAME>${xmlEscape(name)}</LEDGERNAME>
              <ISDEEMEDPOSITIVE>$positive</ISDEEMEDPOSITIVE>
              <AMOUNT>$signed</AMOUNT>
            </ALLLEDGERENTRIES.LIST>
        """.trimIndent()
    }

    private fun xmlEscape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
}SysName:XML</SVEXPORTFORMAT>
                      <CURRENCYNAME>${xmlEscape(currency)}</CURRENCYNAME>
                    </STATICVARIABLES>
                  </REQUESTDESC>
                  <REQUESTDATA>
                    ${vouchers.joinToString("\n")}
                  </REQUESTDATA>
                </IMPORTDATA>
              </BODY>
            </ENVELOPE>
        """.trimIndent()
        return TallyXmlExportResult(xml, vouchers.size, skipped.size, skipped)
    }

    private fun ledgerEntryXml(name: String, minor: Long, isDebit: Boolean): String {
        val amount = BigDecimal.valueOf(minor, 2).setScale(2, RoundingMode.UNNECESSARY)
        val signed = if (isDebit) amount.negate() else amount
        val positive = if (isDebit) "Yes" else "No"
        return """
            <ALLLEDGERENTRIES.LIST>
              <LEDGERNAME>${xmlEscape(name)}</LEDGERNAME>
              <ISDEEMEDPOSITIVE>$positive</ISDEEMEDPOSITIVE>
              <AMOUNT>$signed</AMOUNT>
            </ALLLEDGERENTRIES.LIST>
        """.trimIndent()
    }

    private fun xmlEscape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
