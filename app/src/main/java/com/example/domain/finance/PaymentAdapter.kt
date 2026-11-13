package com.example.domain.finance

enum class PaymentMethod(val label: String, val isMobileMoney: Boolean = false) {
    CASH("Cash"),
    MPESA("M-Pesa", true),
    AIRTEL_MONEY("Airtel Money", true),
    MIXX_BY_YAS("Mixx by Yas", true),
    HALOPESA("HaloPesa", true),
    BANK_TRANSFER("Bank Transfer"),
    CARD("Card Terminal"),
    CUSTOMER_CREDIT("Customer Credit")
}

enum class GatewayConfigStatus {
    LOCAL_MANUAL,
    NOT_CONFIGURED,
    CONFIGURED
}

data class PaymentInitiationResult(
    val method: PaymentMethod,
    val amountMinor: Long,
    val providerRef: String,
    val status: String,
    val gatewayConfigured: Boolean,
    val message: String
)

interface PaymentProviderAdapter {
    val method: PaymentMethod
    val configStatus: GatewayConfigStatus
    fun initiatePayment(
        saleId: String,
        amountMinor: Long,
        reference: String,
        isOffline: Boolean
    ): PaymentInitiationResult
}

class CashPaymentAdapter : PaymentProviderAdapter {
    override val method = PaymentMethod.CASH
    override val configStatus = GatewayConfigStatus.LOCAL_MANUAL

    override fun initiatePayment(
        saleId: String,
        amountMinor: Long,
        reference: String,
        isOffline: Boolean
    ): PaymentInitiationResult = PaymentInitiationResult(
        method = method,
        amountMinor = amountMinor,
        providerRef = reference.ifBlank { "CASH-$saleId" },
        status = "CONFIRMED",
        gatewayConfigured = true,
        message = "Cash tendered at terminal"
    )
}

class MobileMoneyProviderAdapter(
    override val method: PaymentMethod,
    private val apiKeyConfigured: Boolean = false
) : PaymentProviderAdapter {
    override val configStatus: GatewayConfigStatus =
        if (apiKeyConfigured) GatewayConfigStatus.CONFIGURED else GatewayConfigStatus.NOT_CONFIGURED

    override fun initiatePayment(
        saleId: String,
        amountMinor: Long,
        reference: String,
        isOffline: Boolean
    ): PaymentInitiationResult {
        val ref = reference.ifBlank { "${method.name}-$saleId" }
        // CRITICAL: Never fabricate mobile money confirmation when offline or when gateway is not configured
        return when {
            isOffline -> PaymentInitiationResult(
                method = method,
                amountMinor = amountMinor,
                providerRef = ref,
                status = "RECONCILIATION_REQUIRED",
                gatewayConfigured = apiKeyConfigured,
                message = "Recorded offline. Mobile money cannot be verified without network connectivity."
            )
            !apiKeyConfigured -> PaymentInitiationResult(
                method = method,
                amountMinor = amountMinor,
                providerRef = ref,
                status = "PENDING_VERIFICATION",
                gatewayConfigured = false,
                message = "${method.label} API gateway NOT CONFIGURED. Marked pending manual reconciliation."
            )
            else -> PaymentInitiationResult(
                method = method,
                amountMinor = amountMinor,
                providerRef = ref,
                status = "PENDING_VERIFICATION",
                gatewayConfigured = true,
                message = "Awaiting server callback confirmation."
            )
        }
    }
}

class DirectSettlementAdapter(
    override val method: PaymentMethod
) : PaymentProviderAdapter {
    override val configStatus = GatewayConfigStatus.LOCAL_MANUAL

    override fun initiatePayment(
        saleId: String,
        amountMinor: Long,
        reference: String,
        isOffline: Boolean
    ): PaymentInitiationResult {
        val ref = reference.ifBlank { "${method.name}-$saleId" }
        val status = if (method == PaymentMethod.BANK_TRANSFER && isOffline) {
            "RECONCILIATION_REQUIRED"
        } else if (method == PaymentMethod.BANK_TRANSFER) {
            "PENDING_VERIFICATION"
        } else {
            "CONFIRMED"
        }
        return PaymentInitiationResult(
            method = method,
            amountMinor = amountMinor,
            providerRef = ref,
            status = status,
            gatewayConfigured = true,
            message = "Recorded via ${method.label}"
        )
    }
}

object PaymentGatewayRegistry {
    private val processedCallbacks = mutableSetOf<String>()

    fun adapterFor(method: PaymentMethod): PaymentProviderAdapter = when (method) {
        PaymentMethod.CASH -> CashPaymentAdapter()
        PaymentMethod.MPESA,
        PaymentMethod.AIRTEL_MONEY,
        PaymentMethod.MIXX_BY_YAS,
        PaymentMethod.HALOPESA -> MobileMoneyProviderAdapter(method, apiKeyConfigured = false)
        PaymentMethod.BANK_TRANSFER,
        PaymentMethod.CARD,
        PaymentMethod.CUSTOMER_CREDIT -> DirectSettlementAdapter(method)
    }

    /**
     * Duplicate callback protection: rejects duplicate provider transaction IDs.
     */
    fun acceptCallbackOnce(providerTxId: String): Boolean {
        val normalized = providerTxId.trim()
        if (normalized.isEmpty()) return false
        return processedCallbacks.add(normalized)
    }

    fun resetCallbacksForTest() {
        processedCallbacks.clear()
    }
}
