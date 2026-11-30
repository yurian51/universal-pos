package space.altavox.domain.finance

import space.altavox.domain.model.JournalEntry
import com.google.firebase.Timestamp
import org.junit.Assert.*
import org.junit.Test
import java.util.Date
import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory

class TallyXmlExportEngineTest {
    private fun entry(
        id: String = "j-1",
        debit: Long = 12500L,
        credit: Long = 12500L,
        date: Timestamp? = Timestamp(Date(1_700_000_000_000L))
    ) = JournalEntry(
        id = id, entryNumber = "JV-1", description = "Sale & service <local>",
        totalDebitMinor = debit, totalCreditMinor = credit,
        lines = listOf(
            mapOf("accountCode" to "1010", "accountName" to "Cash & Bank", "debitMinor" to debit, "creditMinor" to 0L),
            mapOf("accountCode" to "4000", "accountName" to "Sales", "debitMinor" to 0L, "creditMinor" to credit)
        ), createdAt = date
    )

    @Test fun exportsBalancedJournalAsTallyVoucher() {
        val result = TallyXmlExportEngine.exportJournalVouchers("Altavox & Co", listOf(entry()))
        assertEquals(1, result.exportedCount)
        assertEquals(0, result.skippedCount)
        assertTrue(result.xml.contains("<REPORTNAME>Vouchers</REPORTNAME>"))
        assertTrue(result.xml.contains("<VOUCHERTYPENAME>Journal</VOUCHERTYPENAME>"))
        assertTrue(result.xml.contains("<LEDGERNAME>Cash &amp; Bank</LEDGERNAME>"))
        assertTrue(result.xml.contains("<NARRATION>Sale &amp; service &lt;local&gt;</NARRATION>"))
        assertTrue(result.xml.contains("<AMOUNT>-125.00</AMOUNT>"))
        assertTrue(result.xml.contains("<AMOUNT>125.00</AMOUNT>"))
        assertTrue(result.xml.contains("<SVEXPORTFORMAT>${'$'}${'$'}SysName:XML</SVEXPORTFORMAT>"))
        val parser = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        parser.parse(ByteArrayInputStream(result.xml.toByteArray(Charsets.UTF_8)))
    }

    @Test fun skipsUnbalancedAndUndatedEntries() {
        val result = TallyXmlExportEngine.exportJournalVouchers(
            "Business", listOf(entry(id = "bad", debit = 100L, credit = 90L), entry(id = "undated", date = null))
        )
        assertEquals(0, result.exportedCount)
        assertEquals(2, result.skippedCount)
        assertTrue(result.skippedReasons.any { it.contains("unbalanced") })
        assertTrue(result.skippedReasons.any { it.contains("missing posting date") })
    }

    @Test fun doesNotEmitVoucherForInvalidLine() {
        val broken = entry().copy(lines = listOf(mapOf("accountCode" to "1010", "debitMinor" to -1L, "creditMinor" to 0L)))
        val result = TallyXmlExportEngine.exportJournalVouchers("Business", listOf(broken))
        assertEquals(0, result.exportedCount)
    }

    @Test fun requiresLedgerNameRatherThanSubstitutingAccountCode() {
        val broken = entry().copy(lines = listOf(
            mapOf("accountCode" to "1010", "debitMinor" to 12500L, "creditMinor" to 0L),
            mapOf("accountCode" to "4000", "debitMinor" to 0L, "creditMinor" to 12500L)
        ))
        val result = TallyXmlExportEngine.exportJournalVouchers("Business", listOf(broken))
        assertEquals(0, result.exportedCount)
        assertEquals(1, result.skippedCount)
    }
}
