package space.altavox.domain.finance

import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import space.altavox.domain.model.BankAccount
import space.altavox.domain.model.Business
import space.altavox.domain.model.BusinessVaultGoal
import space.altavox.domain.model.PaymentRecord
import space.altavox.domain.model.Sale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MpesaBusinessEngineTest {

    @Test
    fun `parseConfirmationSms extracts Vodacom M-Pesa Lipa reference, amount, and sender`() {
        val sms = "BL48X99K2P Confirmed. You have received TZS 45,000.00 from JOHN DOE on 04/12/2026 via M-PESA Lipa Namba."
        val parsed = MpesaBusinessEngine.parseConfirmationSms(sms, "TZS")
        assertNotNull(parsed)
        assertEquals("BL48X99K2P", parsed!!.referenceCode)
        assertEquals(45_000L, parsed.amountMinor)
        assertEquals("JOHN DOE", parsed.senderInfo)
        assertEquals(TanzaniaTelecomOperator.VODACOM_MPESA, parsed.operator)
        assertTrue(parsed.isMerchantLipaReceipt)
    }

    @Test
    fun `parseConfirmationSms detects Mixx by Yas and Airtel Money and handles malformed input`() {
        val mixxSms = "Imethibitishwa Ref: YAS98120KP. Umepokea Tsh 120,000 kutoka kwa AMINA JUMA via Mixx by Yas."
        val mixx = MpesaBusinessEngine.parseConfirmationSms(mixxSms, "TZS")
        assertNotNull(mixx)
        assertEquals("YAS98120KP", mixx!!.referenceCode)
        assertEquals(120_000L, mixx.amountMinor)
        assertEquals(TanzaniaTelecomOperator.MIXX_BY_YAS, mixx.operator)

        val airtelSms = "TID: AM77310ZQ Airtel Money payment of TZS 18,500 received."
        val airtel = MpesaBusinessEngine.parseConfirmationSms(airtelSms, "TZS")
        assertNotNull(airtel)
        assertEquals("AM77310ZQ", airtel!!.referenceCode)
        assertEquals(18_500L, airtel.amountMinor)
        assertEquals(TanzaniaTelecomOperator.AIRTEL_MONEY, airtel.operator)

        assertNull(MpesaBusinessEngine.parseConfirmationSms("", "TZS"))
        assertNull(MpesaBusinessEngine.parseConfirmationSms("Hello", "TZS"))
    }

    @Test
    fun `matchPendingPayments prioritizes exact reference then matching amount and method`() {
        val parsed = ParsedMobileMoneySms(
            rawText = "Ref BL48X99K2P TZS 45,000",
            referenceCode = "BL48X99K2P",
            amountMinor = 45_000L,
            senderInfo = "Customer",
            operator = TanzaniaTelecomOperator.VODACOM_MPESA,
            isMerchantLipaReceipt = true
        )
        val payments = listOf(
            PaymentRecord(id = "pay_confirmed", method = "MPESA", status = "CONFIRMED", amountMinor = 45_000L, providerTxId = "BL48X99K2P"),
            PaymentRecord(id = "pay_amt_only", method = "CASH", status = "PENDING_VERIFICATION", amountMinor = 45_000L, providerTxId = "OTHER1"),
            PaymentRecord(id = "pay_exact_ref", method = "MPESA", status = "RECONCILIATION_REQUIRED", amountMinor = 45_000L, providerTxId = "BL48X99K2P"),
            PaymentRecord(id = "pay_unrelated", method = "AIRTEL_MONEY", status = "PENDING_VERIFICATION", amountMinor = 10_000L, providerTxId = "XYZ999")
        )
        val ranked = MpesaBusinessEngine.matchPendingPayments(parsed, payments)
        assertEquals(3, ranked.size)
        assertEquals("pay_exact_ref", ranked.first().id)
        assertFalse(ranked.any { it.id == "pay_confirmed" })
    }

    @Test
    fun `buildLipaQrPayload and buildDialerUriString format counter QR and safe tel USSD URI`() {
        val biz = Business(
            id = "biz_1",
            name = "Kariakoo Minimart",
            currency = "TZS",
            lipaNetwork = "MPESA",
            lipaNumber = "5544332",
            lipaAccountName = "KARIAKOO MART",
            paybillNumber = "400200",
            paybillAccount = "SHOP1"
        )
        val payload = MpesaBusinessEngine.buildLipaQrPayload(biz, 25_000L)
        assertTrue(payload.startsWith("LIPA_POS|NET:MPESA|NAME:KARIAKOO MART"))
        assertTrue(payload.contains("LIPA:5544332"))
        assertTrue(payload.contains("PAYBILL:400200"))
        assertTrue(payload.contains("ACC:SHOP1"))
        assertTrue(payload.contains("AMT:TZS"))

        assertEquals("tel:*150*00%23", MpesaBusinessEngine.buildDialerUriString("*150*00#"))
        assertEquals("tel:*150*01%23", MpesaBusinessEngine.buildDialerUriString("*150*01#"))
    }

    @Test
    fun `summarizeHub aggregates mobile totals, float accounts, and tax vault gap accurately`() {
        val todayStart = 1_700_000_000L
        val payments = listOf(
            PaymentRecord(id = "p1", method = "MPESA", status = "CONFIRMED", amountMinor = 50_000L, createdAt = Timestamp(todayStart + 100, 0)),
            PaymentRecord(id = "p2", method = "MPESA", status = "CONFIRMED", amountMinor = 20_000L, createdAt = Timestamp(todayStart - 500, 0)),
            PaymentRecord(id = "p3", method = "AIRTEL_MONEY", status = "PENDING_VERIFICATION", amountMinor = 15_000L),
            PaymentRecord(id = "p4", method = "CASH", status = "CONFIRMED", amountMinor = 99_000L)
        )
        val accounts = listOf(
            BankAccount(id = "b1", bankName = "Vodacom M-Pesa Wakala", accountName = "Till Float", balanceMinor = 300_000L),
            BankAccount(id = "b2", bankName = "CRDB Bank", accountName = "Main Checking", balanceMinor = 900_000L)
        )
        val sales = listOf(
            Sale(id = "s1", status = "COMPLETED", taxMinor = 18_000L),
            Sale(id = "s2", status = "CANCELLED", taxMinor = 9_000L)
        )
        val vaults = listOf(
            BusinessVaultGoal(id = "v1", category = "TAX_RESERVE", savedAmountMinor = 10_000L),
            BusinessVaultGoal(id = "v2", category = "RENT", savedAmountMinor = 50_000L)
        )

        val summary = MpesaBusinessEngine.summarizeHub(
            payments = payments,
            bankAccounts = accounts,
            sales = sales,
            vaultGoals = vaults,
            todayStartEpochSec = todayStart
        )

        assertEquals(70_000L, summary.totalConfirmedMinor)
        assertEquals(50_000L, summary.todayConfirmedMinor)
        assertEquals(1, summary.pendingReconciliationCount)
        assertEquals(15_000L, summary.pendingReconciliationMinor)
        assertEquals(1, summary.floatAccounts.size)
        assertEquals(300_000L, summary.totalFloatBalanceMinor)
        assertEquals(18_000L, summary.taxCollectedMinor)
        assertEquals(10_000L, summary.taxVaultSavedMinor)
        assertEquals(8_000L, summary.suggestedTaxTopUpMinor)
    }
}
