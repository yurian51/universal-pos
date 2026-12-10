package space.altavox.domain.finance

enum class PaymentMethod(val label: String, val isMobileMoney: Boolean = false) {
    CASH("Cash"),
    MPESA("M-Pesa", true),
    AIRTEL_MONEY("Airtel Money", true),
    MIXX_BY_YAS("Mixx by Yas", true),
    HALOPESA("HaloPesa", true),
    AZAMPESA("AzamPesa", true),
    BANK_TRANSFER("Bank Transfer"),
    CARD("Card Terminal"),
    CUSTOMER_CREDIT("Customer Credit")
}

enum class PaymentTransactionStatus {
    PENDING,
    PROCESSING,
    SUCCESS,
    FAILED,
    CANCELLED,
    REVERSED;

    companion object {
        fun fromLegacyStatus(raw: String): PaymentTransactionStatus = when (raw.uppercase()) {
            "CONFIRMED", "SUCCESS" -> SUCCESS
            "PROCESSING" -> PROCESSING
            "FAILED" -> FAILED
            "CANCELLED" -> CANCELLED
            "REVERSED", "REFUNDED" -> REVERSED
            else -> PENDING
        }
    }
}

enum class GatewayConfigStatus {
    LOCAL_MANUAL,
    NOT_CONFIGURED,
    SANDBOX_READY,
    CONFIGURED
}

data class PaymentInitiationResult(
    val method: PaymentMethod,
    val amountMinor: Long,
    val providerRef: String,
    val status: String,
    val txStatus: PaymentTransactionStatus,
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
        txStatus = PaymentTransactionStatus.SUCCESS,
        gatewayConfigured = true,
        message = "Cash tendered at terminal"
    )
}

class MobileMoneyProviderAdapter(
    override val method: PaymentMethod,
    private val apiKeyConfigured: Boolean = false
) : PaymentProviderAdapter {
    override val configStatus: GatewayConfigStatus =
        if (apiKeyConfigured) GatewayConfigStatus.SANDBOX_READY else GatewayConfigStatus.NOT_CONFIGURED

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
                txStatus = PaymentTransactionStatus.PENDING,
                gatewayConfigured = apiKeyConfigured,
                message = "Recorded offline. ${method.label} cannot be verified without network connectivity."
            )
            !apiKeyConfigured -> PaymentInitiationResult(
                method = method,
                amountMinor = amountMinor,
                providerRef = ref,
                status = "PENDING_VERIFICATION",
                txStatus = PaymentTransactionStatus.PENDING,
                gatewayConfigured = false,
                message = "${method.label} merchant gateway NOT CONFIGURED. Marked PENDING for manual reconciliation."
            )
            else -> PaymentInitiationResult(
                method = method,
                amountMinor = amountMinor,
                providerRef = ref,
                status = "PENDING_VERIFICATION",
                txStatus = PaymentTransactionStatus.PROCESSING,
                gatewayConfigured = true,
                message = "Awaiting ${method.label} gateway webhook confirmation."
            )
        }
    }
}

class DirectSettlementAdapter(
    override val method: PaymentMethod
) : PaymentProviderAdapter {
    override val configStatus = if (method == PaymentMethod.CUSTOMER_CREDIT) {
        GatewayConfigStatus.LOCAL_MANUAL
    } else {
        GatewayConfigStatus.NOT_CONFIGURED
    }

    override fun initiatePayment(
        saleId: String,
        amountMinor: Long,
        reference: String,
        isOffline: Boolean
    ): PaymentInitiationResult {
        val ref = reference.ifBlank { "${method.name}-$saleId" }
        return when (method) {
            PaymentMethod.BANK_TRANSFER,
            PaymentMethod.CARD -> {
                val offline = isOffline
                PaymentInitiationResult(
                    method = method,
                    amountMinor = amountMinor,
                    providerRef = ref,
                    status = if (offline) "RECONCILIATION_REQUIRED" else "PENDING_VERIFICATION",
                    txStatus = PaymentTransactionStatus.PENDING,
                    gatewayConfigured = false,
                    message = when (method) {
                        PaymentMethod.BANK_TRANSFER ->
                            "Bank transfer must be verified against a bank statement or provider callback."
                        PaymentMethod.CARD ->
                            "Card terminal integration is not configured. Confirm the terminal receipt before reconciliation."
                        else -> "External settlement requires verification."
                    }
                )
            }
            PaymentMethod.CUSTOMER_CREDIT -> PaymentInitiationResult(
                method = method,
                amountMinor = amountMinor,
                providerRef = ref,
                status = if (isOffline) "RECONCILIATION_REQUIRED" else "CONFIRMED",
                txStatus = if (isOffline) PaymentTransactionStatus.PENDING else PaymentTransactionStatus.SUCCESS,
                gatewayConfigured = true,
                message = if (isOffline) {
                    "Customer credit requires online account-limit validation."
                } else {
                    "Customer credit recorded as an accounts-receivable obligation, not as cash received."
                }
            )
            else -> PaymentInitiationResult(
                method = method,
                amountMinor = amountMinor,
                providerRef = ref,
                status = "PENDING_VERIFICATION",
                txStatus = PaymentTransactionStatus.PENDING,
                gatewayConfigured = false,
                message = "This settlement method requires an explicit provider integration."
            )
        }
    }
}

object PaymentGatewayRegistry {
    private val processedCallbacks: MutableSet<String> =
        java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<String, Boolean>())

    @Volatile
    private var persistentStore: PaymentCallbackIdempotencyStore? = null

    fun bindPersistentStore(store: PaymentCallbackIdempotencyStore?) {
        persistentStore = store
    }

    fun adapterFor(
        method: PaymentMethod,
        configuredProviders: List<PaymentProviderConfig> = emptyList()
    ): PaymentProviderAdapter {
        val providerType = when (method) {
            PaymentMethod.MPESA -> PaymentProviderType.MPESA_DARAJA
            PaymentMethod.AIRTEL_MONEY -> PaymentProviderType.AIRTEL_MONEY
            PaymentMethod.MIXX_BY_YAS -> PaymentProviderType.MIXX_BY_YAS
            PaymentMethod.HALOPESA -> PaymentProviderType.HALOPESA
            PaymentMethod.AZAMPESA -> PaymentProviderType.AZAMPESA
            PaymentMethod.BANK_TRANSFER -> PaymentProviderType.BANK_INTEGRATION
            else -> null
        }
        val matchingConfig = providerType?.let { pt ->
            configuredProviders.firstOrNull { it.provider == pt && it.isEnabled && it.hasEncryptedCredentials }
        }
        return when (method) {
            PaymentMethod.CASH -> CashPaymentAdapter()
            PaymentMethod.MPESA,
            PaymentMethod.AIRTEL_MONEY,
            PaymentMethod.MIXX_BY_YAS,
            PaymentMethod.HALOPESA,
            PaymentMethod.AZAMPESA -> MobileMoneyProviderAdapter(
                method = method,
                apiKeyConfigured = matchingConfig != null
            )
            PaymentMethod.BANK_TRANSFER,
            PaymentMethod.CARD,
            PaymentMethod.CUSTOMER_CREDIT -> DirectSettlementAdapter(method)
        }
    }

    /**
     * Duplicate callback protection: rejects duplicate provider transaction IDs
     * using the persistent store when bound, falling back to a synchronized in-memory set.
     */
    fun acceptCallbackOnce(
        providerTxId: String,
        organizationId: String = "_global",
        provider: String = "UNSPECIFIED"
    ): Boolean {
        val normalized = providerTxId.trim()
        if (normalized.isEmpty()) return false
        val store = persistentStore
        if (store != null) {
            return store.tryAcquire(
                PaymentCallbackDedupRecord(
                    dedupKey = "$organizationId:$provider:$normalized",
                    organizationId = organizationId,
                    provider = provider,
                    providerTxId = normalized,
                    idempotencyKey = normalized,
                    paymentId = normalized,
                    outcome = "ACCEPTED",
                    processedEpochMs = System.currentTimeMillis()
                )
            )
        }
        return processedCallbacks.add("$organizationId:$provider:$normalized")
    }

    fun resetCallbacksForTest() {
        processedCallbacks.clear()
        persistentStore = null
    }
}
