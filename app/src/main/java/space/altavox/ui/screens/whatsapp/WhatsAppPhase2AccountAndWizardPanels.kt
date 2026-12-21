package space.altavox.ui.screens.whatsapp

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import space.altavox.data.remote.WhatsAppCloudClient
import space.altavox.domain.whatsapp.WhatsAppAccountOwnership
import space.altavox.domain.whatsapp.WhatsAppLifecycleAndOperationsEngine
import space.altavox.domain.whatsapp.WhatsAppStepStatus
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@Composable
fun WhatsAppAccountHealthPanel(
    businessId: String,
    isSw: Boolean,
    onNotify: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var healthSnapshot by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var errorText by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.HealthAndSafety, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(if (isSw) "Mzunguko wa Akaunti & Afya ya WABA" else "WABA Lifecycle & Account Health", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Text(
                if (isSw) {
                    "Inakagua umiliki, usajili wa namba, ubora, webhook, na hali ya vizuizi moja kwa moja kutoka kwa seva."
                } else {
                    "Checks ownership class, registration, quality rating, webhook subscription, and restrictions directly from the server."
                },
                style = MaterialTheme.typography.bodySmall
            )
            Button(
                enabled = !busy && businessId.isNotBlank(),
                onClick = {
                    busy = true
                    errorText = ""
                    scope.launch {
                        val res = WhatsAppCloudClient.fetchAccountHealth(businessId)
                        busy = false
                        res.onSuccess {
                            healthSnapshot = it
                            onNotify(if (isSw) "Afya ya akaunti imesasishwa." else "Account health refreshed from server.")
                        }.onFailure {
                            errorText = it.message ?: "Unable to fetch server health snapshot."
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("wa_refresh_health_button")
            ) {
                Text(if (busy) (if (isSw) "Inakagua…" else "Checking…") else (if (isSw) "Kagua Afya ya Akaunti" else "Refresh Account Health"))
            }
            if (errorText.isNotBlank()) {
                Text(errorText, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            if (healthSnapshot.isNotEmpty()) {
                val keys = listOf("ownership", "state", "displayNameStatus", "phoneRegistered", "webhookSubscribed", "qualityRating", "messagingTierLimit", "permissionsHealthy")
                keys.forEach { k ->
                    Surface(shape = RoundedCornerShape(8.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(k, style = MaterialTheme.typography.labelMedium, color = LocalPosColors.current.mutedText)
                            Text(healthSnapshot[k].orEmpty().ifBlank { "UNVERIFIED" }, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else if (errorText.isBlank()) {
                Text(
                    if (isSw) "Hakuna data ya afya iliyopatikana bado. Bonyeza kitufe kukagua seva." else "No verified health snapshot loaded yet. Tap above to query the server.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalPosColors.current.mutedText
                )
            }
        }
    }
}

@Composable
fun WhatsAppOnboardingWizardPanel(isSw: Boolean) {
    var ownership by remember { mutableStateOf<WhatsAppAccountOwnership?>(WhatsAppAccountOwnership.TENANT_OWNED) }
    val steps = remember(ownership) {
        WhatsAppLifecycleAndOperationsEngine.buildOnboardingChecklist(
            ownership = ownership,
            metaBusinessConnected = false,
            oauthCompleted = false,
            wabaSelected = false,
            phoneSelected = false,
            phoneVerified = false,
            phoneRegistered = false,
            displayNameApproved = false,
            webhookSubscribed = false,
            connectionVerified = false,
            testMessageVerified = false
        )
    }

    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(if (isSw) "Mwongozo wa Kuunganisha Meta (Hatua 12)" else "Meta Onboarding Wizard (12 Stages)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Text(
                if (isSw) {
                    "Kamwe usiweke permanent access token kwenye kisanduku cha maandishi. Tumia OAuth rasmi ya Meta pekee."
                } else {
                    "Never paste permanent access tokens into text fields. Connection uses official Meta authorization managed server-side."
                },
                style = MaterialTheme.typography.bodySmall
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WhatsAppAccountOwnership.entries.forEach { mode ->
                    FilterChip(
                        selected = ownership == mode,
                        onClick = { ownership = mode },
                        label = { Text(mode.name.replace("_", " "), style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
            steps.forEach { step ->
                val icon = when (step.status) {
                    WhatsAppStepStatus.COMPLETED -> Icons.Filled.CheckCircle
                    WhatsAppStepStatus.FAILED -> Icons.Filled.ErrorOutline
                    WhatsAppStepStatus.PENDING -> Icons.Filled.PendingActions
                }
                val tint = when (step.status) {
                    WhatsAppStepStatus.COMPLETED -> MaterialTheme.colorScheme.primary
                    WhatsAppStepStatus.FAILED -> MaterialTheme.colorScheme.error
                    WhatsAppStepStatus.PENDING -> LocalPosColors.current.mutedText
                }
                Surface(shape = RoundedCornerShape(8.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                        Icon(icon, contentDescription = step.status.name, tint = tint)
                        Column(Modifier.weight(1f)) {
                            Text("${step.stage.stepNumber}. ${if (isSw) step.stage.titleSw else step.stage.titleEn}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            if (step.requiredPermission.isNotBlank()) {
                                Text("Perm: ${step.requiredPermission}", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall, color = LocalPosColors.current.mutedText)
                            }
                            if (step.recoveryHint.isNotBlank()) {
                                Text(step.recoveryHint, style = MaterialTheme.typography.bodySmall, color = LocalPosColors.current.mutedText)
                            }
                        }
                        Text(step.status.name, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall, color = tint)
                    }
                }
            }
        }
    }
}
