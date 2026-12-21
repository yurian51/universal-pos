package space.altavox.data.whatsapp

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import space.altavox.data.remote.WhatsAppCloudClient
import space.altavox.domain.whatsapp.WhatsAppAutoTriggerEngine
import space.altavox.domain.whatsapp.WhatsAppEnterpriseEngine
import space.altavox.domain.whatsapp.WhatsAppSuppressionEntry
import space.altavox.domain.whatsapp.WhatsAppSuppressionReason
import space.altavox.domain.whatsapp.WhatsAppTriggerDecision
import space.altavox.domain.whatsapp.WhatsAppTriggerEventType
import space.altavox.domain.whatsapp.WhatsAppTriggerInput
import space.altavox.domain.whatsapp.WhatsAppTriggerLogRecord

/**
 * Tenant-scoped persistence for WhatsApp suppression lists, per-event auto-trigger toggles,
 * idempotency keys, and honest trigger outcome logs. Never stores tokens or secrets.
 */
object WhatsAppNotificationTriggerCoordinator {
    private const val PREFS_NAME = "upos_whatsapp_auto_triggers"
    private const val MAX_LOG_ITEMS = 60
    private const val MAX_SEEN_KEYS = 400

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isEventEnabled(context: Context, businessId: String, eventType: WhatsAppTriggerEventType): Boolean {
        return prefs(context).getBoolean("enabled_${businessId}_${eventType.name}", true)
    }

    fun setEventEnabled(context: Context, businessId: String, eventType: WhatsAppTriggerEventType, enabled: Boolean) {
        prefs(context).edit().putBoolean("enabled_${businessId}_${eventType.name}", enabled).apply()
    }

    fun getSuppressionList(context: Context, businessId: String): List<WhatsAppSuppressionEntry> {
        val raw = prefs(context).getString("suppressed_$businessId", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val reason = runCatching {
                        WhatsAppSuppressionReason.valueOf(obj.optString("reason"))
                    }.getOrDefault(WhatsAppSuppressionReason.MANUAL_SUPPRESS)
                    add(
                        WhatsAppSuppressionEntry(
                            tenantId = businessId,
                            normalizedPhoneDigits = obj.optString("phone"),
                            reason = reason,
                            updatedEpochMs = obj.optLong("ts")
                        )
                    )
                }
            }.filter { it.normalizedPhoneDigits.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    fun addSuppression(
        context: Context,
        businessId: String,
        rawPhone: String,
        reason: WhatsAppSuppressionReason = WhatsAppSuppressionReason.MANUAL_SUPPRESS
    ): Result<WhatsAppSuppressionEntry> {
        val normalized = WhatsAppEnterpriseEngine.normalizePhoneToE164Digits(rawPhone)
            ?: return Result.failure(IllegalArgumentException("Enter a valid phone number (e.g. 0754123456 or +255754123456)."))
        val updated = (getSuppressionList(context, businessId)
            .filterNot { it.normalizedPhoneDigits == normalized } +
            WhatsAppSuppressionEntry(businessId, normalized, reason, System.currentTimeMillis()))
        saveSuppressionList(context, businessId, updated)
        return Result.success(updated.last())
    }

    fun removeSuppression(context: Context, businessId: String, normalizedPhoneDigits: String) {
        val updated = getSuppressionList(context, businessId)
            .filterNot { it.normalizedPhoneDigits == normalizedPhoneDigits }
        saveSuppressionList(context, businessId, updated)
    }

    private fun saveSuppressionList(context: Context, businessId: String, list: List<WhatsAppSuppressionEntry>) {
        val arr = JSONArray()
        list.forEach { entry ->
            arr.put(
                JSONObject()
                    .put("phone", entry.normalizedPhoneDigits)
                    .put("reason", entry.reason.name)
                    .put("ts", entry.updatedEpochMs)
            )
        }
        prefs(context).edit().putString("suppressed_$businessId", arr.toString()).apply()
    }

    fun getSeenKeys(context: Context, businessId: String): Set<String> {
        val raw = prefs(context).getString("seen_$businessId", null) ?: return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            buildSet { for (i in 0 until arr.length()) add(arr.getString(i)) }
        }.getOrDefault(emptySet())
    }

    private fun markSeenKey(context: Context, businessId: String, key: String) {
        val current = getSeenKeys(context, businessId).toMutableList()
        if (key !in current) current.add(key)
        val trimmed = current.takeLast(MAX_SEEN_KEYS)
        val arr = JSONArray()
        trimmed.forEach { arr.put(it) }
        prefs(context).edit().putString("seen_$businessId", arr.toString()).apply()
    }

    fun getTriggerLogs(context: Context, businessId: String): List<WhatsAppTriggerLogRecord> {
        val raw = prefs(context).getString("logs_$businessId", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val ev = runCatching { WhatsAppTriggerEventType.valueOf(o.optString("eventType")) }
                        .getOrDefault(WhatsAppTriggerEventType.SALE_COMPLETED)
                    add(
                        WhatsAppTriggerLogRecord(
                            idempotencyKey = o.optString("idempotencyKey"),
                            tenantId = businessId,
                            eventType = ev,
                            recipientMasked = o.optString("recipientMasked"),
                            templateName = o.optString("templateName"),
                            status = o.optString("status"),
                            detail = o.optString("detail"),
                            timestampEpochMs = o.optLong("ts")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun appendLog(context: Context, record: WhatsAppTriggerLogRecord) {
        val updated = (listOf(record) + getTriggerLogs(context, record.tenantId)).take(MAX_LOG_ITEMS)
        val arr = JSONArray()
        updated.forEach { rec ->
            arr.put(
                JSONObject()
                    .put("idempotencyKey", rec.idempotencyKey)
                    .put("eventType", rec.eventType.name)
                    .put("recipientMasked", rec.recipientMasked)
                    .put("templateName", rec.templateName)
                    .put("status", rec.status)
                    .put("detail", rec.detail)
                    .put("ts", rec.timestampEpochMs)
            )
        }
        prefs(context).edit().putString("logs_${record.tenantId}", arr.toString()).apply()
    }

    suspend fun evaluateAndDispatch(
        context: Context,
        input: WhatsAppTriggerInput
    ): WhatsAppTriggerDecision {
        val decision = WhatsAppAutoTriggerEngine.evaluateTrigger(
            input = input,
            suppressionEntries = getSuppressionList(context, input.businessId),
            seenIdempotencyKeys = getSeenKeys(context, input.businessId),
            eventEnabled = isEventEnabled(context, input.businessId, input.eventType)
        )
        val masked = if (decision.recipientNormalized.length >= 6) {
            "${decision.recipientNormalized.take(4)}****${decision.recipientNormalized.takeLast(2)}"
        } else "****"

        if (!decision.allowed) {
            appendLog(
                context,
                WhatsAppTriggerLogRecord(
                    idempotencyKey = decision.idempotencyKey,
                    tenantId = input.businessId,
                    eventType = input.eventType,
                    recipientMasked = masked,
                    templateName = decision.templateName,
                    status = "SKIPPED",
                    detail = decision.skipReason,
                    timestampEpochMs = System.currentTimeMillis()
                )
            )
            return decision
        }

        val sendResult = WhatsAppCloudClient.sendTemplateMessage(
            businessId = input.businessId,
            recipientPhone = decision.recipientNormalized,
            templateName = decision.templateName,
            languageCode = decision.languageCode,
            bodyParameters = decision.bodyParameters
        )
        sendResult.onSuccess { res ->
            if (res.ok) markSeenKey(context, input.businessId, decision.idempotencyKey)
            appendLog(
                context,
                WhatsAppTriggerLogRecord(
                    idempotencyKey = decision.idempotencyKey,
                    tenantId = input.businessId,
                    eventType = input.eventType,
                    recipientMasked = res.recipientMasked.ifBlank { masked },
                    templateName = decision.templateName,
                    status = res.status.ifBlank { if (res.ok) "ACCEPTED" else "FAILED" },
                    detail = res.messageId.ifBlank { res.error },
                    timestampEpochMs = System.currentTimeMillis()
                )
            )
        }.onFailure { err ->
            appendLog(
                context,
                WhatsAppTriggerLogRecord(
                    idempotencyKey = decision.idempotencyKey,
                    tenantId = input.businessId,
                    eventType = input.eventType,
                    recipientMasked = masked,
                    templateName = decision.templateName,
                    status = "NOT_SENT",
                    detail = (err.message ?: "Server configuration required").take(140),
                    timestampEpochMs = System.currentTimeMillis()
                )
            )
        }
        return decision
    }
}
