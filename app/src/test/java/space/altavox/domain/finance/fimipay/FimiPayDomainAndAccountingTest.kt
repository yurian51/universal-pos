package space.altavox.domain.finance.fimipay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.domain.finance.AccountingEngine
import space.altavox.domain.finance.PaymentProviderType
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.PosRole
import space.altavox.domain.model.RolePermissionMatrix
import java.nio.charset.StandardCharsets
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class FimiPayDomainAndAccountingTest {

    @Test
    fun stateMachineEnforcesStrict12StateTransitionsAndUnknownMapsToReview() {
        assertTrue(FimiPayStateMachine.canTransition(FimiPayTransactionStatus.DRAFT, FimiPayTransactionStatus.PENDING_INITIATION))
        assertFalse(FimiPayStateMachine.canTransition(FimiPayTransactionStatus.PENDING_INITIATION, FimiPayTransactionStatus.SUCCEEDED))
        assertTrue(FimiPayStateMachine.canTransition(FimiPayTransactionStatus.INITIATED, FimiPayTransactionStatus.PROCESSING))
        assertTrue(FimiPayStateMachine.canTransition(FimiPayTransactionStatus.PROCESSING, FimiPayTransactionStatus.SUCCEEDED))
        assertTrue(FimiPayStateMachine.canTransition(FimiPayTransactionStatus.SUCCEEDED, FimiPayTransactionStatus.PARTIALLY_REFUNDED))
        assertTrue(FimiPayStateMachine.canTransition(FimiPayTransactionStatus.PARTIALLY_REFUNDED, FimiPayTransactionStatus.REFUNDED))
        assertFalse(FimiPayStateMachine.canTransition(FimiPayTransactionStatus.FAILED, FimiPayTransactionStatus.SUCCEEDED))
        assertFalse(FimiPayStateMachine.canTransition(FimiPayTransactionStatus.REFUNDED, FimiPayTransactionStatus.SUCCEEDED))

        assertEquals(FimiPayTransactionStatus.REQUIRES_REVIEW, FimiPayStateMachine.mapProviderStatus("weird_unknown_state"))
        assertEquals(FimiPayTransactionStatus.SUCCEEDED, FimiPayStateMachine.mapProviderStatus("paid"))
        assertEquals(FimiPayTransactionStatus.AWAITING_CUSTOMER_ACTION, FimiPayStateMachine.mapProviderStatus("awaiting_payment"))
        assertEquals(FimiPayTransactionStatus.EXPIRED, FimiPayStateMachine.mapProviderStatus("timed_out"))
    }

    @Test
    fun debtBalanceOnlyDecreasesAfterVerifiedSucceededPayment() {
        assertEquals(100_000L, FimiPayStateMachine.computeRemainingDebtAfterPayment(100_000L, 30_000L, FimiPayTransactionStatus.PENDING_INITIATION))
        assertEquals(100_000L, FimiPayStateMachine.computeRemainingDebtAfterPayment(100_000L, 30_000L, FimiPayTransactionStatus.PROCESSING))
        assertEquals(100_000L, FimiPayStateMachine.computeRemainingDebtAfterPayment(100_000L, 30_000L, FimiPayTransactionStatus.FAILED))
        assertEquals(70_000L, FimiPayStateMachine.computeRemainingDebtAfterPayment(100_000L, 30_000L, FimiPayTransactionStatus.SUCCEEDED))
        assertEquals(0L, FimiPayStateMachine.computeRemainingDebtAfterPayment(20_000L, 30_000L, FimiPayTransactionStatus.SUCCEEDED))
    }

    @Test
    fun refundCapRejectsExcessRefund() {
        FimiPayStateMachine.validateRefundCap(100_000L, 30_000L, 70_000L)
        var failed = false
        try {
            FimiPayStateMachine.validateRefundCap(100_000L, 30_000L, 70_001L)
        } catch (_: IllegalArgumentException) {
            failed = true
        }
        assertTrue(failed)
    }

    @Test
    fun doubleEntryJournalsBalanceAcrossCollectionFeeSettlementDebtAndRefund() {
        assertTrue(AccountingEngine.DEFAULT_ACCOUNTS.any { it.code == "1022" })
        assertTrue(AccountingEngine.DEFAULT_ACCOUNTS.any { it.code == "6050" })
        assertTrue(PaymentProviderType.entries.contains(PaymentProviderType.FIMIPAY))

        val collection = FimiPayAccountingAdapter.buildCollectionJournal("tx1", "UPOS-FP-0001", 50_000L, vatMinor = 7_627L, feeMinor = 1_000L)
        assertEquals(collection.totalDebitMinor, collection.totalCreditMinor)

        val debtRepay = FimiPayAccountingAdapter.buildDebtRepaymentJournal("tx2", "UPOS-FP-0002", "Asha", 30_000L, feeMinor = 500L)
        assertEquals(debtRepay.totalDebitMinor, debtRepay.totalCreditMinor)

        val settlement = FimiPayAccountingAdapter.buildSettlementJournal("st1", "SET-001", 50_000L, feesMinor = 1_500L)
        assertEquals(settlement.totalDebitMinor, settlement.totalCreditMinor)

        val refund = FimiPayAccountingAdapter.buildRefundJournal("rf1", "UPOS-FP-0001", 10_000L, reverseReceivable = false)
        assertEquals(refund.totalDebitMinor, refund.totalCreditMinor)
    }

    @Test
    fun rbacEnforcesLeastPrivilegeForFimiPay() {
        val cashier = RolePermissionMatrix.defaultPermissionsFor(PosRole.CASHIER)
        assertTrue(cashier.contains(PosPermission.FIMIPAY_INITIATE_PAYMENT))
        assertFalse(cashier.contains(PosPermission.FIMIPAY_MANAGE_SETTINGS))
        assertFalse(cashier.contains(PosPermission.FIMIPAY_APPROVE_REFUND))
        assertFalse(cashier.contains(PosPermission.FIMIPAY_MANAGE_SETTLEMENTS))

        val finance = RolePermissionMatrix.defaultPermissionsFor(PosRole.FINANCE_MANAGER)
        assertTrue(finance.contains(PosPermission.FIMIPAY_APPROVE_REFUND))
        assertTrue(finance.contains(PosPermission.FIMIPAY_MANAGE_SETTLEMENTS))
        assertFalse(finance.contains(PosPermission.FIMIPAY_MANAGE_SETTINGS))

        val auditor = RolePermissionMatrix.defaultPermissionsFor(PosRole.AUDITOR)
        assertTrue(auditor.contains(PosPermission.FIMIPAY_EXPORT_AUDIT))
        assertFalse(auditor.contains(PosPermission.FIMIPAY_INITIATE_PAYMENT))

        val owner = RolePermissionMatrix.defaultPermissionsFor(PosRole.BUSINESS_OWNER)
        assertTrue(owner.contains(PosPermission.FIMIPAY_MANAGE_SETTINGS))
    }

    @Test
    fun hmacWebhookVerificationRejectsTamperingAndReplay() {
        val secret = "whsec_unit_test_secret"
        val body = """{"event_id":"evt_1","data":{"amount":50000,"currency":"TZS"}}""".toByteArray(StandardCharsets.UTF_8)
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(StandardCharsets.UTF_8), "HmacSHA256"))
        val validHex = mac.doFinal(body).joinToString("") { "%02x".format(it) }
        val now = 1_700_000_000L

        assertTrue(FimiPayStateMachine.verifyHmacSha256Signature(body, "sha256=$validHex", secret, now, now + 30))
        assertFalse(FimiPayStateMachine.verifyHmacSha256Signature(body, "sha256=$validHex", secret, now - 600, now))
        assertFalse(FimiPayStateMachine.verifyHmacSha256Signature("tampered".toByteArray(StandardCharsets.UTF_8), "sha256=$validHex", secret, now, now))
    }

    @Test
    fun tzOperatorHelperDetectsMsisdnOperators() {
        val mpesa = TzPhoneHelper.normalizeAndDetectOperator("0754123456")
        assertEquals(FimiPayChannel.MPESA, mpesa?.suggestedChannel)
        assertEquals("255754123456", mpesa?.normalizedMsisdn)

        val airtel = TzPhoneHelper.normalizeAndDetectOperator("255784123456")
        assertEquals(FimiPayChannel.AIRTEL_MONEY, airtel?.suggestedChannel)

        val yas = TzPhoneHelper.normalizeAndDetectOperator("0713123456")
        assertEquals(FimiPayChannel.MIXX_BY_YAS, yas?.suggestedChannel)

        val halo = TzPhoneHelper.normalizeAndDetectOperator("0622123456")
        assertEquals(FimiPayChannel.HALOPESA, halo?.suggestedChannel)
    }
}
