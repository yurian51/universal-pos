package space.altavox.domain.i18n

import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class TranslationLanguage(
    val languageTag: String,
    val displayName: String,
    val mlKitLanguageCode: String
)

object OnDeviceUiTranslator {
    fun supportedLanguages(displayLocaleTag: String = "en"): List<TranslationLanguage> {
        val displayLocale = Locale.forLanguageTag(displayLocaleTag)
        val languageTags = Locale.getISOLanguages().toMutableSet().apply {
            addAll(listOf("en-US", "en-GB", "pt-BR", "pt-PT", "es-ES", "es-MX", "fr-CA", "zh-Hans", "zh-Hant"))
        }
        return languageTags
            .mapNotNull { languageTag ->
                val mlKitCode = TranslateLanguage.fromLanguageTag(languageTag) ?: return@mapNotNull null
                val locale = Locale.forLanguageTag(languageTag)
                TranslationLanguage(
                    languageTag = languageTag,
                    displayName = locale.getDisplayName(displayLocale).replaceFirstChar { it.titlecase(displayLocale) },
                    mlKitLanguageCode = mlKitCode
                )
            }
            .distinctBy { it.languageTag }
            .sortedBy { it.displayName.lowercase(displayLocale) }
    }

    suspend fun translateCatalog(
        targetLocaleTag: String,
        entries: Map<String, String>
    ): Map<String, String> {
        val targetLanguage = TranslateLanguage.fromLanguageTag(targetLocaleTag)
            ?: throw IllegalArgumentException("On-device translation is not available for $targetLocaleTag")
        if (targetLanguage == TranslateLanguage.ENGLISH) return entries

        val translator = Translation.getClient(
            TranslatorOptions.Builder()
                .setSourceLanguage(TranslateLanguage.ENGLISH)
                .setTargetLanguage(targetLanguage)
                .build()
        )
        try {
            translator.downloadModelIfNeeded(DownloadConditions.Builder().requireWifi().build()).await()
            return buildMap(entries.size) {
                entries.forEach { (key, sourceText) ->
                    if (requiresReviewedTranslation(key)) {
                        put(key, sourceText)
                        return@forEach
                    }
                    val translatedText = translator.translate(sourceText).await().trim()
                    val placeholderErrors = GlobalLocalizationEngine.validatePlaceholders(sourceText, translatedText)
                    put(key, translatedText.takeIf { it.isNotEmpty() && placeholderErrors.isEmpty() } ?: sourceText)
                }
            }
        } finally {
            translator.close()
        }
    }

    private fun requiresReviewedTranslation(key: String): Boolean =
        key.startsWith("finance.") ||
            key.startsWith("documents.") ||
            key in setOf(
                "pos.subtotal", "pos.discount", "pos.tax_vat", "pos.total", "pos.paid",
                "pos.balance_change", "pos.complete_sale", "pos.receipt", "pos.print_a4"
            )
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { result ->
        if (continuation.isActive) continuation.resume(result)
    }
    addOnFailureListener { error ->
        if (continuation.isActive) continuation.resumeWithException(error)
    }
    addOnCanceledListener {
        if (continuation.isActive) continuation.cancel()
    }
}
