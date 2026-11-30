package space.altavox.domain.i18n

import space.altavox.domain.automation.PosDomainEvent
import space.altavox.domain.model.PosLocalization
import java.security.MessageDigest
import java.util.UUID

enum class TranslationTaskStatus {
    MISSING,
    AI_SUGGESTED,
    IN_REVIEW,
    APPROVED,
    REJECTED,
    PUBLISHED
}

data class LanguagePackManifest(
    val organizationId: String,
    val localeCode: String,
    val displayName: String,
    val isRtl: Boolean = false,
    val version: Int = 1,
    val checksumSha256: String,
    val publishedByUid: String,
    val publishedAtIso: String = PosDomainEvent.utcNowIso(),
    val entries: Map<String, String>
)

data class TranslationTask(
    val id: String = "tr_${UUID.randomUUID().toString().replace("-", "").take(12)}",
    val organizationId: String,
    val targetLocale: String,
    val key: String,
    val componentName: String,
    val sourceTextEn: String,
    val proposedText: String = "",
    val status: TranslationTaskStatus = TranslationTaskStatus.MISSING,
    val aiGenerated: Boolean = false,
    val placeholderErrors: List<String> = emptyList(),
    val consistencyWarnings: List<String> = emptyList(),
    val reviewedByUid: String = "",
    val reviewNotes: String = "",
    val updatedAtIso: String = PosDomainEvent.utcNowIso()
)

data class TranslationAuditEntry(
    val id: String = "taud_${UUID.randomUUID().toString().replace("-", "").take(10)}",
    val organizationId: String,
    val localeCode: String,
    val key: String,
    val action: String,
    val actorUid: String,
    val details: String,
    val timestampIso: String = PosDomainEvent.utcNowIso()
)

data class LocalizationGovernancePolicy(
    val organizationId: String,
    val allowAiAutoPublish: Boolean = false,
    val requirePlaceholderCheck: Boolean = true,
    val notifyAdminsOnIncompletePctBelow: Int = 100
)

data class TranslationGapReport(
    val organizationId: String,
    val targetLocale: String,
    val totalKeys: Int,
    val translatedKeys: Int,
    val missingKeys: List<String>,
    val invalidPlaceholderKeys: List<String>,
    val untranslatedComponents: List<String>,
    val completionPct: Double
)

/**
 * Global Internationalization & Localization Engine extending static PosLocalization
 * with dynamic versioned language packs, placeholder & consistency validation,
 * AI-suggestion human-review gates, and cross-device pack sync.
 */
object GlobalLocalizationEngine {
    private val placeholderRegex = Regex("""(\{\{[^{}]+\}\}|\{[a-zA-Z0-9_]+\}|%\d*\$?[sdif])""")

    val baselineEnglishCatalog: Map<String, Pair<String, String>> = linkedMapOf(
        "nav.dashboard" to ("Dashboard" to "PosScaffold"),
        "nav.pos" to ("POS" to "PosScaffold"),
        "nav.inventory" to ("Inventory" to "PosScaffold"),
        "nav.contacts" to ("CRM & Supply" to "PosScaffold"),
        "nav.finance" to ("Finance" to "PosScaffold"),
        "nav.reports" to ("Reports" to "PosScaffold"),
        "nav.automation" to ("Automation" to "AutomationCenterScreen"),
        "nav.settings" to ("Settings" to "PosScaffold"),
        "pos.total_items_notice" to ("Scanned {count} items for {branch}" to "PosTerminalScreen"),
        "pos.receipt_total" to ("Receipt #{receiptNumber} total: {amount}" to "ReceiptDialog"),
        "pos.low_stock_alert" to ("Low stock on {product} ({qty} left)" to "InventoryScreen"),
        "payment.pending_notice" to ("Awaiting {provider} confirmation for %s" to "CheckoutDialog"),
        "sync.offline_queued" to ("Saved offline ({count} pending in queue)" to "SyncStatusBar"),
        "approval.refund_prompt" to ("Refund {amount} on {receiptNumber} requires approval" to "AutomationCenterScreen")
    ).apply {
        PosLocalization.englishTranslationEntries.forEach { (key, text) ->
            putIfAbsent(key, text to "PosStrings")
        }
    }

    val baselineSwahiliEntries: Map<String, String> = mapOf(
        "nav.dashboard" to "Dashibodi",
        "nav.pos" to "Mauzo (POS)",
        "nav.inventory" to "Stoo & Bidhaa",
        "nav.contacts" to "Wateja & Wasambazaji",
        "nav.finance" to "Fedha",
        "nav.reports" to "Ripoti",
        "nav.automation" to "Otomatiki (n8n)",
        "nav.settings" to "Mipangilio",
        "pos.total_items_notice" to "Bidhaa {count} zimeskaniwa kwa {branch}",
        "pos.receipt_total" to "Risiti #{receiptNumber} jumla: {amount}",
        "pos.low_stock_alert" to "Stoo ndogo kwa {product} (zimebaki {qty})",
        "payment.pending_notice" to "Inasubiri uthibitisho wa {provider} kwa %s",
        "sync.offline_queued" to "Imehifadhiwa nje ya mtandao ({count} zinangoja)",
        "approval.refund_prompt" to "Marejesho {amount} ya {receiptNumber} yanahitaji idhini"
    ) + PosLocalization.swahiliTranslationEntries

    fun extractPlaceholders(text: String): List<String> =
        placeholderRegex.findAll(text).map { it.value }.sorted().toList()

    fun validatePlaceholders(sourceText: String, translatedText: String): List<String> {
        val expected = extractPlaceholders(sourceText)
        val actual = extractPlaceholders(translatedText)
        if (expected == actual) return emptyList()
        val missing = expected - actual.toSet()
        val unexpected = actual - expected.toSet()
        return buildList {
            if (missing.isNotEmpty()) add("Missing placeholders: ${missing.joinToString(", ")}")
            if (unexpected.isNotEmpty()) add("Unexpected placeholders: ${unexpected.joinToString(", ")}")
        }
    }

    fun checkConsistency(
        sourceText: String,
        translatedText: String,
        targetLocale: String
    ): List<String> {
        val warnings = mutableListOf<String>()
        val trimmed = translatedText.trim()
        if (trimmed.isEmpty()) {
            warnings += "Translation cannot be blank"
        } else if (!targetLocale.equals("en", ignoreCase = true) && trimmed == sourceText.trim()) {
            warnings += "Translation matches English source verbatim"
        }
        if (trimmed.length > (sourceText.length * 2.5 + 24)) {
            warnings += "Translation length may overflow compact POS buttons/labels"
        }
        return warnings
    }

    fun detectGaps(
        organizationId: String,
        targetLocale: String,
        currentEntries: Map<String, String>
    ): TranslationGapReport {
        val missing = mutableListOf<String>()
        val invalidPlaceholders = mutableListOf<String>()
        val untranslatedComponents = linkedSetOf<String>()

        baselineEnglishCatalog.forEach { (key, pair) ->
            val (sourceText, componentName) = pair
            val translated = currentEntries[key].orEmpty().trim()
            if (translated.isEmpty()) {
                missing += key
                untranslatedComponents += componentName
            } else {
                val phErrors = validatePlaceholders(sourceText, translated)
                if (phErrors.isNotEmpty()) {
                    invalidPlaceholders += key
                    untranslatedComponents += componentName
                }
            }
        }
        val total = baselineEnglishCatalog.size.coerceAtLeast(1)
        val validTranslated = (total - missing.size - invalidPlaceholders.size).coerceAtLeast(0)
        val pct = (validTranslated.toDouble() / total.toDouble()) * 100.0
        return TranslationGapReport(
            organizationId = organizationId,
            targetLocale = targetLocale,
            totalKeys = total,
            translatedKeys = validTranslated,
            missingKeys = missing,
            invalidPlaceholderKeys = invalidPlaceholders,
            untranslatedComponents = untranslatedComponents.toList(),
            completionPct = pct
        )
    }

    fun computePackChecksum(entries: Map<String, String>): String {
        val canonical = entries.toSortedMap().entries.joinToString("\n") { "${it.key}=${it.value}" }
        val bytes = MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun canPublishTask(task: TranslationTask, policy: LocalizationGovernancePolicy): Result<Unit> {
        if (policy.requirePlaceholderCheck && task.placeholderErrors.isNotEmpty()) {
            return Result.failure(
                IllegalArgumentException("Cannot publish '${task.key}': ${task.placeholderErrors.joinToString("; ")}")
            )
        }
        if (task.status == TranslationTaskStatus.APPROVED || task.status == TranslationTaskStatus.PUBLISHED) {
            return Result.success(Unit)
        }
        if (task.aiGenerated && !policy.allowAiAutoPublish) {
            return Result.failure(
                SecurityException("AI-assisted translation '${task.key}' requires human approval before publishing")
            )
        }
        return Result.failure(
            IllegalStateException("Translation '${task.key}' is in status ${task.status} and not approved")
        )
    }
}
