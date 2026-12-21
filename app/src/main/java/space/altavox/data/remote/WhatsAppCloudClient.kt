package space.altavox.data.remote

import com.google.firebase.Firebase
import com.google.firebase.functions.functions
import kotlinx.coroutines.tasks.await

data class WhatsAppConfigStatusResult(
    val configured: Boolean,
    val status: String,
    val mode: String = "UNCONFIGURED",
    val apiVersion: String,
    val phoneNumberIdConfigured: Boolean,
    val webhookConfigured: Boolean = false,
    val maskedPhoneNumberId: String = "",
    val maskedToken: String = ""
)

data class WhatsAppSendResult(
    val ok: Boolean,
    val status: String,
    val messageId: String,
    val correlationId: String = "",
    val recipientMasked: String,
    val templateName: String = "",
    val error: String = ""
)

/**
 * Client proxy for Meta WhatsApp Business Cloud API.
 * SECURITY BOUNDARY: Never holds or transmits WHATSAPP_ACCESS_TOKEN on the device.
 * All Graph API requests are executed server-side via authenticated Cloud Functions.
 */
object WhatsAppCloudClient {
    private const val REGION = "us-central1"

    suspend fun checkConfigStatus(businessId: String): Result<WhatsAppConfigStatusResult> {
        if (businessId.isBlank()) {
            return Result.failure(IllegalArgumentException("Active business is required."))
        }
        return runCatching {
            val raw = Firebase.functions(REGION)
                .getHttpsCallable("getWhatsAppConfigStatus")
                .call(mapOf("businessId" to businessId.trim()))
                .await()
                .data as? Map<*, *>
                ?: throw IllegalStateException("Empty response from server.")
            WhatsAppConfigStatusResult(
                configured = raw["configured"] == true,
                status = raw["status"]?.toString().orEmpty().ifBlank { "NEEDS_CONFIGURATION" },
                mode = raw["mode"]?.toString().orEmpty().ifBlank { "UNCONFIGURED" },
                apiVersion = raw["apiVersion"]?.toString().orEmpty(),
                phoneNumberIdConfigured = raw["phoneNumberIdConfigured"] == true,
                webhookConfigured = raw["webhookConfigured"] == true,
                maskedPhoneNumberId = raw["maskedPhoneNumberId"]?.toString().orEmpty(),
                maskedToken = raw["maskedToken"]?.toString().orEmpty()
            )
        }
    }

    suspend fun sendTemplateMessage(
        businessId: String,
        recipientPhone: String,
        templateName: String = "hello_world",
        languageCode: String = "en_US",
        bodyParameters: List<String> = emptyList(),
        headerParameters: List<String> = emptyList()
    ): Result<WhatsAppSendResult> {
        if (businessId.isBlank()) return Result.failure(IllegalArgumentException("Active business is required."))
        if (recipientPhone.isBlank()) return Result.failure(IllegalArgumentException("Recipient phone number is required."))
        return runCatching {
            val payload = mapOf(
                "businessId" to businessId.trim(),
                "to" to recipientPhone.trim(),
                "templateName" to templateName.trim(),
                "languageCode" to languageCode.trim(),
                "bodyParameters" to bodyParameters,
                "headerParameters" to headerParameters
            )
            val raw = Firebase.functions(REGION)
                .getHttpsCallable("sendWhatsAppTemplateMessage")
                .call(payload)
                .await()
                .data as? Map<*, *>
                ?: throw IllegalStateException("Empty response from WhatsApp function.")
            WhatsAppSendResult(
                ok = raw["ok"] == true,
                status = raw["status"]?.toString().orEmpty(),
                messageId = raw["messageId"]?.toString().orEmpty(),
                correlationId = raw["correlationId"]?.toString().orEmpty(),
                recipientMasked = raw["recipientMasked"]?.toString().orEmpty(),
                templateName = raw["templateName"]?.toString().orEmpty(),
                error = raw["error"]?.toString().orEmpty()
            )
        }
    }

    suspend fun sendDirectTextMessage(
        businessId: String,
        recipientPhone: String,
        textBody: String
    ): Result<WhatsAppSendResult> {
        if (businessId.isBlank()) return Result.failure(IllegalArgumentException("Active business is required."))
        if (recipientPhone.isBlank() || textBody.isBlank()) {
            return Result.failure(IllegalArgumentException("Recipient phone and message body are required."))
        }
        return runCatching {
            val raw = Firebase.functions(REGION)
                .getHttpsCallable("sendWhatsAppDirectMessage")
                .call(
                    mapOf(
                        "businessId" to businessId.trim(),
                        "to" to recipientPhone.trim(),
                        "type" to "text",
                        "textBody" to textBody.trim()
                    )
                )
                .await()
                .data as? Map<*, *>
                ?: throw IllegalStateException("Empty response from WhatsApp function.")
            WhatsAppSendResult(
                ok = raw["ok"] == true,
                status = raw["status"]?.toString().orEmpty(),
                messageId = raw["messageId"]?.toString().orEmpty(),
                correlationId = raw["correlationId"]?.toString().orEmpty(),
                recipientMasked = raw["recipientMasked"]?.toString().orEmpty(),
                error = raw["error"]?.toString().orEmpty()
            )
        }
    }

    suspend fun fetchAccountHealth(businessId: String): Result<Map<String, String>> {
        if (businessId.isBlank()) return Result.failure(IllegalArgumentException("Active business is required."))
        return runCatching {
            val raw = Firebase.functions(REGION)
                .getHttpsCallable("getWhatsAppAccountHealth")
                .call(mapOf("businessId" to businessId.trim()))
                .await()
                .data as? Map<*, *>
                ?: throw IllegalStateException("Empty account health response.")
            raw.entries.associate { (k, v) -> k.toString() to (v?.toString().orEmpty()) }
        }
    }

    suspend fun upsertTicket(
        businessId: String,
        subject: String,
        status: String = "OPEN",
        priority: String = "NORMAL",
        category: String = "GENERAL"
    ): Result<String> {
        if (businessId.isBlank() || subject.isBlank()) {
            return Result.failure(IllegalArgumentException("Business ID and ticket subject are required."))
        }
        return runCatching {
            val raw = Firebase.functions(REGION)
                .getHttpsCallable("upsertWhatsAppTicket")
                .call(
                    mapOf(
                        "businessId" to businessId.trim(),
                        "subject" to subject.trim(),
                        "status" to status,
                        "priority" to priority,
                        "category" to category
                    )
                )
                .await()
                .data as? Map<*, *>
                ?: throw IllegalStateException("Empty ticket response.")
            raw["ticketId"]?.toString().orEmpty()
        }
    }
}
