package space.altavox.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.PosPermission
import space.altavox.domain.settings.CloudReadinessDiagnostics
import space.altavox.domain.settings.IntegrationConnection
import space.altavox.domain.settings.IntegrationStatus
import space.altavox.ui.PosUiState
import space.altavox.ui.screens.CloudChecklistRow
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@Composable
internal fun SettingsIntegrationsTab(
    state: PosUiState,
    onOpenSmsCenter: () -> Unit,
    onOpenFimiPayHub: () -> Unit = {},
    onAddProvider: () -> Unit,
    onEditProvider: (IntegrationConnection) -> Unit,
    onDeleteProvider: (IntegrationConnection) -> Unit
) {
    val context = LocalContext.current
    val posColors = LocalPosColors.current
    val isSwahili = state.language == "sw"
    val queuedSalesCount = remember(state.offlineQueue) {
        state.offlineQueue.count { it.syncStatus in setOf("PENDING", "QUEUED", "FAILED_RETRYABLE", "UPLOADING") }
    }
    val readiness = remember(context, queuedSalesCount, state.isOfflineMode) {
        CloudReadinessDiagnostics.inspectRuntime(
            context = context,
            queuedSalesCount = queuedSalesCount,
            hasInternet = !state.isOfflineMode
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Offline-First & Cloud Readiness Diagnostics Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth().testTag("settings_cloud_readiness_card")
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.CloudDone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        if (isSwahili) "Hali ya Offline-First & Wingu" else "Offline-First & Cloud Readiness",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                readiness.firebaseChecklist.forEach { step ->
                    CloudChecklistRow(item = step, isSwahili = isSwahili)
                }
            }
        }

        // UPESI SMS Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Sms, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        if (isSwahili) "UPESI SMS (Lango la Cloud Run)" else "UPESI SMS (Cloud Run Gateway)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    if (isSwahili) {
                        "Tuma risiti za SMS, vikumbusho vya madeni, ankara na kampeni kwa wengi. Ufunguo wa API huhifadhiwa kwenye seva ya Cloud Run pekee."
                    } else {
                        "Send automated receipts, debt reminders, invoice notices, and bulk campaigns. API keys are encrypted server-side on Cloud Run."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = posColors.mutedText
                )
                Button(
                    enabled = state.activeBusiness != null &&
                        (state.hasPermission(PosPermission.MANAGE_SETTINGS) || state.hasPermission(PosPermission.USE_COMMAND_CENTER)),
                    onClick = onOpenSmsCenter,
                    modifier = Modifier.testTag("open_upesi_sms_setup_button")
                ) {
                    Text(if (isSwahili) "Fungua Mipangilio ya UPESI SMS" else "Open UPESI SMS Setup")
                }
            }
        }

        // FimiPay Payment Gateway Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f))
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Payments, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        if (isSwahili) "FimiPay (Lango la Malipo)" else "FimiPay Payment Gateway",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    if (isSwahili) {
                        "Pokea malipo ya M-Pesa, Airtel Money, Mixx by Yas, HaloPesa, Benki & Kadi. Uthibitishaji hufanywa kwenye seva pekee."
                    } else {
                        "Collect M-Pesa, Airtel Money, Mixx by Yas, HaloPesa, Bank & Card payments. Secret keys stay strictly server-side with HMAC webhook verification."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = posColors.mutedText
                )
                Button(
                    enabled = state.activeBusiness != null &&
                        (state.hasPermission(PosPermission.FIMIPAY_MANAGE_SETTINGS) || state.hasPermission(PosPermission.FIMIPAY_VIEW)),
                    onClick = onOpenFimiPayHub,
                    modifier = Modifier.testTag("open_fimipay_settings_button")
                ) {
                    Text(if (isSwahili) "Fungua FimiPay Hub" else "Open FimiPay Settings")
                }
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                Text("Integration Registry", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Manage provider references without storing raw API secrets in Firestore.", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
            }
            Button(
                enabled = state.activeBusiness != null && state.hasPermission(PosPermission.MANAGE_SETTINGS),
                onClick = onAddProvider,
                modifier = Modifier.testTag("add_integration")
            ) { Text("Add Provider") }
        }
        if (state.integrationConnections.isEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (isSwahili) "Hakuna miunganisho iliyosanidiwa" else "No integrations configured", fontWeight = FontWeight.SemiBold)
                    Text(
                        if (isSwahili) "Ongeza mtoa huduma na hifadhi rejea ya siri kwenye vault pekee. Uthibitishaji wa muunganisho unahitaji huduma salama ya upande wa seva." else "Add a provider and save only its vault reference. Connection verification requires a server-side provider adapter.",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                }
            }
        }
        state.integrationConnections.forEach { connection ->
            val statusLabel = when (connection.status) {
                IntegrationStatus.CONNECTED -> "Connected • provider evidence recorded"
                IntegrationStatus.DEGRADED -> "Degraded • provider check failed"
                IntegrationStatus.UNVERIFIED -> "Unverified • awaiting provider check"
                IntegrationStatus.NEEDS_CONFIGURATION -> "Needs configuration"
                IntegrationStatus.DISABLED -> "Disabled"
            }
            val statusColor = when (connection.status) {
                IntegrationStatus.CONNECTED -> posColors.success
                IntegrationStatus.DEGRADED, IntegrationStatus.NEEDS_CONFIGURATION -> posColors.warning
                else -> posColors.mutedText
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(connection.providerCode.replace('_', ' '), fontWeight = FontWeight.SemiBold)
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = statusColor.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    statusLabel,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Text(if (connection.isActive) "ACTIVE" else "INACTIVE", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                    }
                    Text(
                        "Credential reference: ${connection.credentialReference.ifBlank { "Not configured" }}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFamily,
                        color = posColors.mutedText
                    )
                    connection.lastVerifiedAtEpochMs?.let { verifiedAt ->
                        Text(
                            "Last provider check: ${MoneyFormatter.formatEpochMillis(verifiedAt, state.activeBusiness?.timezone ?: "Africa/Dar_es_Salaam", state.activeBusiness?.dateFormat ?: "DD/MM/YYYY")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.mutedText
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            enabled = state.hasPermission(PosPermission.MANAGE_SETTINGS),
                            onClick = { onEditProvider(connection) }
                        ) { Icon(Icons.Filled.Edit, contentDescription = null); Text("Edit") }
                        OutlinedButton(
                            enabled = state.hasPermission(PosPermission.MANAGE_SETTINGS),
                            onClick = { onDeleteProvider(connection) }
                        ) { Icon(Icons.Filled.DeleteForever, contentDescription = null); Text("Remove") }
                    }
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Verification security", fontWeight = FontWeight.SemiBold)
                Text(
                    "The Android client cannot mark an integration CONNECTED. A trusted server-side adapter must test the provider using vault-held credentials and write a timestamp plus provider evidence reference. Until then, status stays UNVERIFIED or NEEDS_CONFIGURATION.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
