package space.altavox.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentAdapterTest {

    @Test
    fun cashPayment_isImmediatelyConfirmedAsLocalTender() {
        val result = CashPaymentAdapter().initiatePayment(
            saleId = "sale-001",
            amountMinor = 12500L,
            reference = "",
            isOffline = false
        )

        assertEquals(PaymentTransactionStatus.SUCCESS, result.txStatus)
        assertEquals("CONFIRMED", result.status)
        assertTrue(result.gatewayConfigured)
        assertEquals("CASH-sale-001", result.providerRef)
    }

    @Test
    fun unconfiguredMobileMoney_neverFabricatesConfirmation() {
        val methods = listOf(
            PaymentMethod.MPESA,
            PaymentMethod.AIRTEL_MONEY,
            PaymentMethod.MIXX_BY_YAS,
            PaymentMethod.HALOPESA,
            PaymentMethod.AZAMPESA
        )

        methods.forEach { method ->
            val result = MobileMoneyProviderAdapter(method).initiatePayment(
                saleId = "sale-002",
                amountMinor = 50000L,
                reference = "CUSTOMER-REF",
                isOffline = false
            )

            assertEquals(method, result.method)
            assertEquals(PaymentTransactionStatus.PENDING, result.txStatus)
            assertEquals("PENDING_VERIFICATION", result.status)
            assertFalse(result.gatewayConfigured)
        }
    }

    @Test
    fun cardTerminal_isNotConfirmedWithoutTerminalIntegration() {
        val result = DirectSettlementAdapter(PaymentMethod.CARD).initiatePayment(
            saleId = "sale-card-001",
            amountMinor = 30000L,
            reference = "",
            isOffline = false
        )

        assertEquals(PaymentTransactionStatus.PENDING, result.txStatus)
        assertEquals("PENDING_VERIFICATION", result.status)
        assertFalse(result.gatewayConfigured)
    }

    @Test
    fun bankTransfer_requiresManualOrBankProviderReconciliation() {
        val result = DirectSettlementAdapter(PaymentMethod.BANK_TRANSFER).initiatePayment(
            saleId = "sale-bank-001",
            amountMinor = 45000L,
            reference = "",
            isOffline = false
        )

        assertEquals(PaymentTransactionStatus.PENDING, result.txStatus)
        assertEquals("PENDING_VERIFICATION", result.status)
        assertFalse(result.gatewayConfigured)
    }

    @Test
    fun customerCredit_isRecordedAsReceivable_notExternalCashSettlement() {
        val result = DirectSettlementAdapter(PaymentMethod.CUSTOMER_CREDIT).initiatePayment(
            saleId = "sale-credit-001",
            amountMinor = 80000L,
            reference = "",
            isOffline = false
        )

        assertEquals(PaymentTransactionStatus.SUCCESS, result.txStatus)
        assertEquals("CONFIRMED", result.status)
        assertTrue(result.message.contains("accounts-receivable", ignoreCase = true))
        assertTrue(result.message.contains("not as cash received", ignoreCase = true))
    }

    @Test
    fun configuredMobileMoney_waitsForProviderCallback() {
        val result = MobileMoneyProviderAdapter(
            method = PaymentMethod.MPESA,
            apiKeyConfigured = true
        ).initiatePayment(
            saleId = "sale-003",
            amountMinor = 10000L,
            reference = "",
            isOffline = false
        )

        assertEquals(PaymentTransactionStatus.PROCESSING, result.txStatus)
        assertEquals("PENDING_VERIFICATION", result.status)
        assertTrue(result.gatewayConfigured)
    }

    @Test
    fun offlineMobileMoney_requiresReconciliation() {
        val result = MobileMoneyProviderAdapter(PaymentMethod.MPESA).initiatePayment(
            saleId = "sale-004",
            amountMinor = 10000L,
            reference = "",
            isOffline = true
        )

        assertEquals(PaymentTransactionStatus.PENDING, result.txStatus)
        assertEquals("RECONCILIATION_REQUIRED", result.status)
    }

    @Test
    fun legacyPaymentStatuses_areMappedConservatively() {
        assertEquals(PaymentTransactionStatus.SUCCESS, PaymentTransactionStatus.fromLegacyStatus("CONFIRMED"))
        assertEquals(PaymentTransactionStatus.SUCCESS, PaymentTransactionStatus.fromLegacyStatus("SUCCESS"))
        assertEquals(PaymentTransactionStatus.PROCESSING, PaymentTransactionStatus.fromLegacyStatus("PROCESSING"))
        assertEquals(PaymentTransactionStatus.REVERSED, PaymentTransactionStatus.fromLegacyStatus("REFUNDED"))
        assertEquals(PaymentTransactionStatus.PENDING, PaymentTransactionStatus.fromLegacyStatus("unknown"))
    }
}
