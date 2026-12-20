package space.altavox.domain.finance.fimipay

enum class FimiPayEnvironment(val wireValue: String, val displayLabel: String) {
    SANDBOX("sandbox", "Sandbox (sk_test_)"),
    PRODUCTION("production", "Production (sk_live_)")
}

enum class FimiPayTransactionStatus(val displayLabel: String, val isTerminal: Boolean) {
    DRAFT("Draft", false),
    PENDING_INITIATION("Pending Initiation", false),
    INITIATED("Initiated", false),
    AWAITING_CUSTOMER_ACTION("Awaiting Customer", false),
    PROCESSING("Processing", false),
    SUCCEEDED("Succeeded", false),
    FAILED("Failed", true),
    CANCELLED("Cancelled", true),
    EXPIRED("Expired", true),
    REQUIRES_REVIEW("Requires Review", false),
    PARTIALLY_REFUNDED("Partially Refunded", false),
    REFUNDED("Refunded", true);

    val isConfirmedPaid: Boolean
        get() = this == SUCCEEDED || this == PARTIALLY_REFUNDED || this == REFUNDED

    val isRefundable: Boolean
        get() = this == SUCCEEDED || this == PARTIALLY_REFUNDED

    val needsPolling: Boolean
        get() = this == PENDING_INITIATION || this == INITIATED ||
            this == AWAITING_CUSTOMER_ACTION || this == PROCESSING

    companion object {
        fun fromWire(value: String?): FimiPayTransactionStatus =
            entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) } ?: REQUIRES_REVIEW
    }
}

enum class FimiPayChannel(val displayLabel: String, val requiresPhone: Boolean) {
    MPESA("M-Pesa", true),
    AIRTEL_MONEY("Airtel Money", true),
    MIXX_BY_YAS("Mixx by Yas", true),
    HALOPESA("HaloPesa", true),
    BANK_TRANSFER("Bank Transfer", false),
    CARD("Local Card", false),
    HOSTED_CHECKOUT("Hosted Checkout", false),
    PAYMENT_LINK("Payment Link", false);

    companion object {
        fun fromWire(value: String?): FimiPayChannel =
            entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) } ?: HOSTED_CHECKOUT
    }
}

enum class FimiPayPurpose(val displayLabel: String) {
    SALE_PAYMENT("Sale Payment"),
    DEBT_REPAYMENT("Debt Repayment"),
    INVOICE_PAYMENT("Invoice Payment"),
    DEPOSIT("Deposit")
}

data class FimiPayCapabilityMatrix(
    val mobileMoneyPushEnabled: Boolean = false,
    val hostedCheckoutEnabled: Boolean = false,
    val paymentLinksEnabled: Boolean = false,
    val bankTransferEnabled: Boolean = false,
    val cardEnabled: Boolean = false,
    val refundEnabled: Boolean = false,
    val payoutEnabled: Boolean = false,
    val settlementReportingEnabled: Boolean = false
) {
    fun isChannelEnabled(channel: FimiPayChannel): Boolean = when (channel) {
        FimiPayChannel.MPESA,
        FimiPayChannel.AIRTEL_MONEY,
        FimiPayChannel.MIXX_BY_YAS,
        FimiPayChannel.HALOPESA -> mobileMoneyPushEnabled
        FimiPayChannel.BANK_TRANSFER -> bankTransferEnabled
        FimiPayChannel.CARD -> cardEnabled
        FimiPayChannel.HOSTED_CHECKOUT -> hostedCheckoutEnabled
        FimiPayChannel.PAYMENT_LINK -> paymentLinksEnabled
    }
}

data class FimiPayApiSpecItem(
    val capability: String,
    val methodAndPath: String,
    val verified: Boolean,
    val note: String
)

object FimiPayDocsSpec {
    const val DOCS_URL = "https://docs.fimipay.com/docs/#getting-started"
    const val UNIFIED_BASE_URL = "https://fimipay.com/api/v1"

    val ITEMS: List<FimiPayApiSpecItem> = listOf(
        FimiPayApiSpecItem("Unified Base URL", "https://fimipay.com/api/v1", true, "API v1 shared by sandbox & production"),
        FimiPayApiSpecItem("Key-Driven Environment", "sk_test_... / sk_live_...", true, "Server-side only; never stored on Android"),
        FimiPayApiSpecItem("Sandbox Outcomes", "test_outcome: pending|success|failed", true, "Blocked automatically in production"),
        FimiPayApiSpecItem("Create Payment Path", "POST /payments (overrideable)", false, "Confirm exact route in authenticated portal"),
        FimiPayApiSpecItem("Hosted Checkout Path", "POST /checkout/sessions (overrideable)", false, "Confirm exact route in authenticated portal"),
        FimiPayApiSpecItem("Order Status Path", "GET /payments/{reference} (overrideable)", false, "Authoritative verification before settlement"),
        FimiPayApiSpecItem("Auth & Webhook Headers", "Bearer / x-fimipay-signature", false, "Configurable via backend env vars"),
        FimiPayApiSpecItem("Refund API", "POST /payments/{reference}/refunds", false, "Disabled by default; manual evidence fallback active"),
        FimiPayApiSpecItem("Payout & Settlement API", "GET /settlements, POST /payouts", false, "Disabled by default; manual ledger entry active")
    )
}

data class FimiPayDashboardSummary(
    val collectedMinor: Long = 0L,
    val feesMinor: Long = 0L,
    val refundedMinor: Long = 0L,
    val settledGrossMinor: Long = 0L,
    val clearingBalanceMinor: Long = 0L,
    val succeededCount: Int = 0,
    val pendingCount: Int = 0,
    val failedCount: Int = 0,
    val reviewCount: Int = 0
)

data class FimiPayInitiationRequest(
    val businessId: String,
    val branchId: String,
    val idempotencyKey: String,
    val purpose: FimiPayPurpose,
    val channel: FimiPayChannel,
    val amountMinor: Long,
    val currency: String = "TZS",
    val customerId: String? = null,
    val customerName: String? = null,
    val customerPhone: String? = null,
    val saleId: String? = null,
    val invoiceId: String? = null,
    val description: String = "Universal POS payment",
    val testOutcome: String? = null
)

data class TzOperatorInfo(
    val operatorName: String,
    val suggestedChannel: FimiPayChannel,
    val normalizedMsisdn: String
)

object TzPhoneHelper {
    fun normalizeAndDetectOperator(rawPhone: String): TzOperatorInfo? {
        val digits = rawPhone.filter(Char::isDigit)
        val msisdn = when {
            digits.startsWith("255") && digits.length == 12 -> digits
            digits.startsWith("0") && digits.length == 10 -> "255${digits.drop(1)}"
            digits.length == 9 && (digits.startsWith("6") || digits.startsWith("7")) -> "255$digits"
            else -> return null
        }
        val prefix = msisdn.substring(3, 5)
        val (name, channel) = when (prefix) {
            "74", "75", "76" -> "Vodacom M-Pesa" to FimiPayChannel.MPESA
            "68", "69", "78" -> "Airtel Money" to FimiPayChannel.AIRTEL_MONEY
            "65", "67", "71", "77" -> "Mixx by Yas" to FimiPayChannel.MIXX_BY_YAS
            "61", "62" -> "HaloPesa" to FimiPayChannel.HALOPESA
            else -> "Tanzania Mobile" to FimiPayChannel.MPESA
        }
        return TzOperatorInfo(name, channel, msisdn)
    }
}
