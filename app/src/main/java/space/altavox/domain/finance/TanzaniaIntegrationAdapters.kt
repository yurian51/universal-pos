package space.altavox.domain.finance

/**
 * Tanzania Mobile Money, Messaging (WhatsApp Cloud / SMS) & Telecom Classification Adapters.
 * Enforces strict readiness checks and NEVER fabricates CONNECTED states when credentials are absent.
 */
enum class TanzaniaTelecomOperator(val displayName: String, val gatewayProvider: PaymentProviderType?) {
    VODACOM_MPESA("Vodacom M-Pesa", PaymentProviderType.MPESA_DARAJA),
    AIRTEL_MONEY("Airtel Money", PaymentProviderType.AIRTEL_MONEY),
    MIXX_BY_YAS("Mixx by Yas (Tigo)", PaymentProviderType.MIXX_BY_YAS),
    HALOPESA("HaloPesa (Halotel)", PaymentProviderType.HALOPESA),
    TTCL_PESA("TTCL P-Pesa", null),
    UNKNOWN("Other / International", null)
}

enum class AdapterReadinessStatus {
    NEEDS_CONFIGURATION,
    INVALID_ENDPOINT,
    SANDBOX_READY,
    PRODUCTION_READY
}

data class GatewayDispatchCheck(
    val providerName: String,
    val status: AdapterReadinessStatus,
    val diagnosticMessage: String,
    val endpointHost: String
)

data class MessagingDispatchEnvelope(
    val channel: String, // WHATSAPP, SMS
    val recipientE164: String,
    val templateCode: String,
    val bodyPreview: String,
    val status: AdapterReadinessStatus
)

object TanzaniaIntegrationAdapters {

    /**
     * Normalizes local TZ numbers (07xxxxxxxx, 06xxxxxxxx, +255..., 255...) into canonical 255XXXXXXXXX.
     * Returns null if not a valid 9-digit Tanzania subscriber number.
     */
    fun normalizeTanzaniaMsisdn(rawPhone: String): String? {
        val digits = rawPhone.filter { it.isDigit() }
        val local9 = when {
            digits.length == 12 && digits.startsWith("255") -> digits.drop(3)
            digits.length == 10 && digits.startsWith("0") -> digits.drop(1)
            digits.length == 9 && (digits.startsWith("6") || digits.startsWith("7")) -> digits
            else -> return null
        }
        return if (local9.length == 9 && (local9.startsWith("6") || local9.startsWith("7"))) {
            "255$local9"
        } else {
            null
        }
    }

    fun detectOperator(rawPhone: String): TanzaniaTelecomOperator {
        val normalized = normalizeTanzaniaMsisdn(rawPhone) ?: return TanzaniaTelecomOperator.UNKNOWN
        val prefix = normalized.substring(3, 5)
        return when (prefix) {
            "74", "75", "76", "79" -> TanzaniaTelecomOperator.VODACOM_MPESA
            "68", "69", "78" -> TanzaniaTelecomOperator.AIRTEL_MONEY
            "65", "67", "71", "77" -> TanzaniaTelecomOperator.MIXX_BY_YAS
            "62" -> TanzaniaTelecomOperator.HALOPESA
            "73" -> TanzaniaTelecomOperator.TTCL_PESA
            else -> TanzaniaTelecomOperator.UNKNOWN
        }
    }

    fun validateGatewayReadiness(config: PaymentProviderConfig): GatewayDispatchCheck {
        val trimmedUrl = config.endpointBaseUrl.trim()
        if (!config.isEnabled || !config.hasEncryptedCredentials || config.merchantShortCode.isBlank()) {
            return GatewayDispatchCheck(
                providerName = config.provider.displayName,
                status = AdapterReadinessStatus.NEEDS_CONFIGURATION,
                diagnosticMessage = "${config.provider.displayName}: Merchant short code and encrypted credentials required.",
                endpointHost = ""
            )
        }
        if (!trimmedUrl.startsWith("https://", ignoreCase = true) || trimmedUrl.length < 12) {
            return GatewayDispatchCheck(
                providerName = config.provider.displayName,
                status = AdapterReadinessStatus.INVALID_ENDPOINT,
                diagnosticMessage = "${config.provider.displayName}: HTTPS TLS endpoint URL required.",
                endpointHost = ""
            )
        }
        val host = trimmedUrl.removePrefix("https://").substringBefore("/")
        val readiness = if (config.environment.equals("PRODUCTION", ignoreCase = true)) {
            AdapterReadinessStatus.PRODUCTION_READY
        } else {
            AdapterReadinessStatus.SANDBOX_READY
        }
        return GatewayDispatchCheck(
            providerName = config.provider.displayName,
            status = readiness,
            diagnosticMessage = "${config.provider.displayName} (${config.environment}) validated for host $host",
            endpointHost = host
        )
    }

    fun prepareWhatsAppReceiptMessage(
        recipientPhone: String,
        businessName: String,
        receiptNumber: String,
        totalFormatted: String,
        hasCredentials: Boolean
    ): Result<MessagingDispatchEnvelope> {
        val msisdn = normalizeTanzaniaMsisdn(recipientPhone)
            ?: return Result.failure(IllegalArgumentException("Enter a valid Tanzania phone number (+255 / 07xx / 06xx)."))
        val preview = "$businessName Receipt $receiptNumber: Total $totalFormatted. Asante kwa biashara!"
        return Result.success(
            MessagingDispatchEnvelope(
                channel = "WHATSAPP",
                recipientE164 = "+$msisdn",
                templateCode = "pos_receipt_tz_v1",
                bodyPreview = preview.take(320),
                status = if (hasCredentials) AdapterReadinessStatus.PRODUCTION_READY else AdapterReadinessStatus.NEEDS_CONFIGURATION
            )
        )
    }
}
