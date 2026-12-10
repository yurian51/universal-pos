package space.altavox.domain.telemetry

import java.util.Collections
import java.util.Locale

enum class AnalyticsEventType(val eventName: String) {
    APP_OPENED("app_opened"),
    SALE_COMPLETED("sale_completed"),
    OFFLINE_SALE_QUEUED("offline_sale_queued"),
    SYNC_COMPLETED("sync_completed"),
    RECEIPT_EXPORTED("receipt_exported"),
    DIAGNOSTICS_EXPORTED("diagnostics_exported"),
    FEEDBACK_SUBMITTED("feedback_submitted")
}

data class SanitizedAnalyticsEvent(
    val eventName: String,
    val timestampEpochMs: Long,
    val properties: Map<String, String>
)

/**
 * Redacts PII, credentials, TIN/VAT numbers, and device paths before any diagnostic
 * bundle or telemetry payload leaves the device.
 */
object DiagnosticRedactor {
    private val bearerRegex = Regex("(?i)Bearer\\s+[A-Za-z0-9._~+/=-]{6,}")
    private val googleApiKeyRegex = Regex("AIza[0-9A-Za-z_-]{16,}")
    private val emailRegex = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val phoneRegex = Regex("(?:\\+?\\d[\\d\\s()-]{6,}\\d)")
    private val secretKvRegex = Regex(
        "(?i)\\b(password|passcode|pin|secret|token|api[_-]?key|webhook[_-]?secret|tin|vat|tinNumber|vatNumber|authorization)\\b\\s*[:=]\\s*[^\\s,;\"'}]+"
    )
    private val privatePathRegex = Regex("/(?:data|storage)/[^\\s,;\"')]+")

    fun redactText(raw: String): String {
        if (raw.isEmpty()) return ""
        return raw
            .replace(bearerRegex, "Bearer [REDACTED]")
            .replace(googleApiKeyRegex, "[REDACTED_API_KEY]")
            .replace(secretKvRegex) { match ->
                val key = match.groupValues.getOrElse(1) { "secret" }
                "$key=[REDACTED]"
            }
            .replace(emailRegex, "[REDACTED_EMAIL]")
            .replace(phoneRegex, "[REDACTED_PHONE]")
            .replace(privatePathRegex, "[REDACTED_PATH]")
    }

    fun buildRedactedDiagnosticsBundle(
        appVersionName: String,
        appVersionCode: Int,
        androidSdkInt: Int,
        isOnline: Boolean,
        isOfflineMode: Boolean,
        pendingQueueCount: Int,
        reconciliationCount: Int,
        pendingOutboxCount: Int,
        analyticsConsentEnabled: Boolean,
        preferredPrinterName: String,
        lastSyncError: String?,
        recentAnalyticsEvents: List<SanitizedAnalyticsEvent> = emptyList()
    ): String = buildString {
        appendLine("Universal POS — Redacted Diagnostic Report")
        appendLine("App Version: $appVersionName ($appVersionCode)")
        appendLine("Android API: $androidSdkInt")
        appendLine("Connectivity: online=$isOnline, manualOfflineMode=$isOfflineMode")
        appendLine("Queues: pendingSales=$pendingQueueCount, needsReview=$reconciliationCount, outbox=$pendingOutboxCount")
        appendLine("Analytics Consent: $analyticsConsentEnabled")
        if (preferredPrinterName.isNotBlank()) {
            appendLine("Configured Printer: ${redactText(preferredPrinterName)}")
        }
        val cleanSyncError = lastSyncError?.takeIf { it.isNotBlank() }?.let(::redactText) ?: "none"
        appendLine("Last Sync Note: $cleanSyncError")
        if (analyticsConsentEnabled && recentAnalyticsEvents.isNotEmpty()) {
            appendLine("Recent Session Telemetry (${recentAnalyticsEvents.size}):")
            recentAnalyticsEvents.takeLast(10).forEach { evt ->
                val props = evt.properties.entries.joinToString(", ") { "${it.key}=${it.value}" }
                appendLine("- ${evt.eventName}${if (props.isNotEmpty()) " [$props]" else ""}")
            }
        }
    }
}

/**
 * Privacy-first opt-in product telemetry collector.
 * Strictly drops all events unless the user has explicitly opted in (`analyticsConsentEnabled = true`),
 * rejects non-allowlisted property keys, and sanitizes values through [DiagnosticRedactor].
 */
object PrivacySafeAnalyticsTracker {
    private val allowedPropertyKeys = setOf(
        "payment_method",
        "offline",
        "item_count_bucket",
        "sync_result",
        "export_format",
        "screen"
    )
    private const val MAX_RETAINED_EVENTS = 100
    private val events: MutableList<SanitizedAnalyticsEvent> =
        Collections.synchronizedList(mutableListOf())

    fun record(
        type: AnalyticsEventType,
        consentEnabled: Boolean,
        properties: Map<String, String> = emptyMap(),
        nowEpochMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (!consentEnabled) return false
        val safeProps = buildMap {
            properties.forEach { (k, v) ->
                val normalizedKey = k.trim().lowercase(Locale.ROOT)
                if (normalizedKey in allowedPropertyKeys) {
                    put(normalizedKey, DiagnosticRedactor.redactText(v.trim()).take(48))
                }
            }
        }
        synchronized(events) {
            if (events.size >= MAX_RETAINED_EVENTS) {
                events.removeAt(0)
            }
            events.add(
                SanitizedAnalyticsEvent(
                    eventName = type.eventName,
                    timestampEpochMs = nowEpochMs,
                    properties = safeProps
                )
            )
        }
        return true
    }

    fun snapshotEvents(): List<SanitizedAnalyticsEvent> =
        synchronized(events) { events.toList() }

    fun clear() {
        events.clear()
    }
}
