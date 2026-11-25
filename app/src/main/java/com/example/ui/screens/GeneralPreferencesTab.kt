package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.data.security.PosLocalPreferences
import com.example.data.security.PosPreferencesStore
import com.example.ui.PosUiState
import kotlinx.coroutines.launch

@Composable
internal fun GeneralPreferencesTab(
    state: PosUiState,
    prefs: PosLocalPreferences,
    prefsStore: PosPreferencesStore?,
    onLanguageChange: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val isSw = state.language == "sw"
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PreferenceSectionHeading(Icons.Filled.Language, if (isSw) "Lugha ya programu" else "Application language")
                Text(
                    if (isSw) "Lugha hii huhifadhiwa kwenye wasifu wako na hutumika kwenye sehemu kuu za programu." else "Your language is saved to your user profile and used throughout the application.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.language == "en",
                        onClick = { if (state.language != "en") onLanguageChange("en") },
                        label = { Text("English") },
                        modifier = Modifier.testTag("general_language_english")
                    )
                    FilterChip(
                        selected = state.language == "sw",
                        onClick = { if (state.language != "sw") onLanguageChange("sw") },
                        label = { Text("Kiswahili") },
                        modifier = Modifier.testTag("general_language_swahili")
                    )
                }
            }
        }
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PreferenceSectionHeading(Icons.Filled.Palette, if (isSw) "Muonekano wa programu" else "Application appearance")
                Text(
                    if (isSw) "Chagua mandhari ya kifaa hiki. Mfumo (System) hufuata mwanga au giza la kifaa." else "Choose the appearance for this device. System follows the device light or dark setting.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = prefs.darkTheme == null,
                        onClick = { scope.launch { prefsStore?.useSystemTheme() } },
                        label = { Text(if (isSw) "Mfumo" else "System") },
                        modifier = Modifier.testTag("general_theme_system")
                    )
                    FilterChip(
                        selected = prefs.darkTheme == false,
                        onClick = { scope.launch { prefsStore?.setDarkTheme(false) } },
                        label = { Text(if (isSw) "Mwanga" else "Light") },
                        modifier = Modifier.testTag("general_theme_light")
                    )
                    FilterChip(
                        selected = prefs.darkTheme == true,
                        onClick = { scope.launch { prefsStore?.setDarkTheme(true) } },
                        label = { Text(if (isSw) "Giza" else "Dark") },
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
                PreferenceSectionHeading(Icons.Filled.Business, if (isSw) "Mipangilio ya biashara" else "Business-specific settings")
                Text(
                    if (isSw) "Sarafu, saa za eneo, muundo wa tarehe, usahihi wa desimali, kodi na tabia ya stock husanidiwa kwa kila biashara kwenye kichupo cha Biashara. Hii huzuia mapendeleo ya biashara moja kuathiri nyingine." else "Currency, timezone, date format, decimal precision, tax and stock behaviour are configured per business in the Business OS tab. This keeps one business from changing another business's settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PreferenceSectionHeading(Icons.Filled.Security, if (isSw) "Hali ya data" else "Data protection")
                Text(
                    if (isSw) "Hifadhi ya ndani na foleni ya usawazishaji huendelea kufanya kazi bila intaneti. Tumia kichupo cha Usalama na Vifaa kusimamia nakala rudufu na urejeshaji." else "Local data and the synchronization outbox continue working without internet. Use Security & Devices to manage backups and restore.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
