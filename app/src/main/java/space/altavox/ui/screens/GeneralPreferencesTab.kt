package space.altavox.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import space.altavox.data.security.PosLocalPreferences
import space.altavox.data.security.PosPreferencesStore
import space.altavox.domain.i18n.OnDeviceUiTranslator
import space.altavox.domain.model.PosLocalization
import space.altavox.ui.PosUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun GeneralPreferencesTab(
    state: PosUiState,
    prefs: PosLocalPreferences,
    prefsStore: PosPreferencesStore?,
    onLanguageChange: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val supportedLanguages = remember(state.language) { OnDeviceUiTranslator.supportedLanguages(state.language) }
    var selectedLanguage by remember(state.language) { mutableStateOf(state.language) }
    var languageMenuExpanded by remember { mutableStateOf(false) }
    var languageSearch by remember { mutableStateOf("") }
    var isApplyingLanguage by remember { mutableStateOf(false) }
    var languageMessage by remember { mutableStateOf<String?>(null) }
    val selectedLanguageName = supportedLanguages.firstOrNull { it.languageTag.equals(selectedLanguage, true) }
        ?.displayName ?: selectedLanguage

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PreferenceSectionHeading(Icons.Filled.Language, state.strings.applicationLanguage)
                Text(
                    state.strings.languageSelectionHelp,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    state.strings.languageDownloadInfo,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        OutlinedButton(
                            enabled = !isApplyingLanguage,
                            onClick = { languageMenuExpanded = true },
                            modifier = Modifier.testTag("general_language_picker")
                        ) { Text(selectedLanguageName) }
                        DropdownMenu(
                            expanded = languageMenuExpanded,
                            onDismissRequest = { languageMenuExpanded = false },
                            modifier = Modifier.heightIn(max = 360.dp)
                        ) {
                            Column(Modifier.verticalScroll(rememberScrollState())) {
                                OutlinedTextField(
                                    value = languageSearch,
                                    onValueChange = { languageSearch = it },
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).testTag("general_language_search"),
                                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                    placeholder = { Text("English, Kiswahili, Français...") },
                                    singleLine = true
                                )
                                val filteredLanguages = supportedLanguages.filter { language ->
                                    languageSearch.trim().isBlank() ||
                                        language.displayName.contains(languageSearch.trim(), ignoreCase = true) ||
                                        language.languageTag.contains(languageSearch.trim(), ignoreCase = true)
                                }
                                filteredLanguages.forEach { language ->
                                    DropdownMenuItem(
                                        text = { Text("${language.displayName} (${language.languageTag})") },
                                        onClick = {
                                            selectedLanguage = language.languageTag
                                            languageMenuExpanded = false
                                            languageMessage = null
                                        }
                                    )
                                }
                            }
                        }
                    }
                    Button(
                        enabled = !isApplyingLanguage,
                        onClick = {
                            if (selectedLanguage == "en" || selectedLanguage == "sw") {
                                onLanguageChange(selectedLanguage)
                                languageMessage = null
                            } else {
                                scope.launch {
                                    isApplyingLanguage = true
                                    languageMessage = null
                                    try {
                                        val cachedPack = prefsStore?.loadDeviceLocalizationPack(selectedLanguage).orEmpty()
                                        val pack = cachedPack.ifEmpty {
                                            OnDeviceUiTranslator.translateCatalog(
                                                targetLocaleTag = selectedLanguage,
                                                entries = PosLocalization.englishTranslationEntries
                                            )
                                        }
                                        if (cachedPack.isEmpty()) {
                                            prefsStore?.saveDeviceLocalizationPack(selectedLanguage, pack)
                                        }
                                        PosLocalization.registerDeviceTranslationPack(selectedLanguage, pack)
                                        onLanguageChange(selectedLanguage)
                                        languageMessage = state.strings.machineTranslationCaution
                                    } catch (error: Exception) {
                                        if (error is CancellationException) throw error
                                        languageMessage = state.strings.translationUnavailable
                                    } finally {
                                        isApplyingLanguage = false
                                    }
                                }
                            }
                        },
                        modifier = Modifier.testTag("general_language_apply")
                    ) {
                        if (isApplyingLanguage) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(state.strings.translationInProgress)
                        } else {
                            Text(state.strings.useLanguage)
                        }
                    }
                }
                languageMessage?.let { message ->
                    Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PreferenceSectionHeading(Icons.Filled.Palette, state.strings.applicationAppearance)
                Text(
                    state.strings.applicationAppearanceHelp,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = prefs.darkTheme == null,
                        onClick = { scope.launch { prefsStore?.useSystemTheme() } },
                        label = { Text(state.strings.themeSystem) },
                        modifier = Modifier.testTag("general_theme_system")
                    )
                    FilterChip(
                        selected = prefs.darkTheme == false,
                        onClick = { scope.launch { prefsStore?.setDarkTheme(false) } },
                        label = { Text(state.strings.themeLight) },
                        modifier = Modifier.testTag("general_theme_light")
                    )
                    FilterChip(
                        selected = prefs.darkTheme == true,
                        onClick = { scope.launch { prefsStore?.setDarkTheme(true) } },
                        label = { Text(state.strings.themeDark) },
                        modifier = Modifier.testTag("general_theme_dark")
                    )
                }
            }
        }
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PreferenceSectionHeading(Icons.Filled.Business, state.strings.businessSettings)
                Text(
                    state.strings.businessSettingsHelp,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PreferenceSectionHeading(Icons.Filled.Security, state.strings.dataProtection)
                Text(
                    state.strings.dataProtectionHelp,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = if (state.language == "sw") "Takwimu za matumizi (Hiari)" else "Opt-in product telemetry",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (state.language == "sw") {
                                "Zimezimwa kwa chaguo-msingi. Hakuna namba za siri, simu, TIN, au kiasi cha fedha kinachokusanywa."
                            } else {
                                "Off by default. Strictly non-PII session actions; never captures emails, phones, TINs, tokens, or monetary amounts."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = prefs.analyticsConsentEnabled,
                        onCheckedChange = { enabled ->
                            scope.launch { prefsStore?.setAnalyticsConsent(enabled) }
                        },
                        modifier = Modifier.testTag("general_analytics_consent_switch")
                    )
                }
            }
        }
    }
}

@Composable
private fun PreferenceSectionHeading(icon: ImageVector, title: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(40.dp),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}
