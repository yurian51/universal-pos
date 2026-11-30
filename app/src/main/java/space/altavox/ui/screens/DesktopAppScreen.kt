package space.altavox.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import space.altavox.ui.PosUiState
import space.altavox.ui.PosViewModel
import space.altavox.ui.export.ReceiptAndExportHelper
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopAppScreen(
    state: PosUiState,
    hasInternet: Boolean,
    pendingOutboxCount: Int,
    viewModel: PosViewModel
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val posColors = LocalPosColors.current
    val biz = state.activeBusiness
    val currentCode = biz?.syncShareCode.orEmpty()
    var joinCodeInput by remember { mutableStateOf("") }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val pendingOfflineSales = state.offlineQueue.count {
        it.syncStatus != "SYNCHRONIZED" && it.syncStatus != "VERIFIED"
    }
    val pendingOfflineExpenses = state.offlineExpenses.count { it.syncStatus != "SYNCHRONIZED" }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("desktop_app_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Filled.DesktopWindows, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("Universal POS Desktop & Multi-Device Sync", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Windows, macOS, Linux & Web terminals sync live with this Android register via Cloud Sync ID.", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Workspace Sync ID (${biz?.name ?: "Business"})", style = MaterialTheme.typography.labelMedium, color = posColors.mutedText)
                            Text(
                                text = currentCode.ifBlank { "NOT GENERATED YET" },
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("desktop_sync_code_text")
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Button(
                                    onClick = {
                                        viewModel.ensureWorkspaceSyncCode { res ->
                                            res.onSuccess { statusBanner = "Workspace Sync ID ready: $it" }
                                                .onFailure { statusBanner = it.message }
                                        }
                                    },
                                    modifier = Modifier.testTag("desktop_generate_sync_code_button")
                                ) {
                                    Text(if (currentCode.isBlank()) "Generate Sync ID" else "Refresh Code")
                                }
                                if (currentCode.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(currentCode))
                                            statusBanner = "Copied Sync ID $currentCode"
                                        }
                                    ) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Copy")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val msg = "Connect to Universal POS Desktop/Companion for ${biz?.name ?: "Business"} using Sync ID: $currentCode"
                                            ReceiptAndExportHelper.shareWhatsAppOrReminder(context, "", "Universal POS Sync ID", msg)
                                        }
                                    ) {
                                        Icon(Icons.Filled.Share, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Invite")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        statusBanner?.let { msg ->
            item {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, posColors.border)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Join Another Workspace by Sync ID", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "Enter the 8+ character Sync ID from your Desktop or primary cashier terminal to link this device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                    OutlinedTextField(
                        value = joinCodeInput,
                        onValueChange = { joinCodeInput = it.uppercase().filter { ch -> ch.isLetterOrDigit() } },
                        label = { Text("Enter Sync ID (e.g. UPOS8429)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("desktop_join_sync_code_input")
                    )
                    Button(
                        enabled = joinCodeInput.length >= 6,
                        onClick = {
                            viewModel.joinWorkspaceBySyncCode(joinCodeInput) { res ->
                                res.onSuccess {
                                    joinCodeInput = ""
                                    statusBanner = "Connected to workspace!"
                                }.onFailure {
                                    statusBanner = it.message ?: "Sync ID not found"
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("desktop_join_workspace_button")
                    ) {
                        Text("Connect Workspace")
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, posColors.border)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(
                                if (hasInternet && !state.isOfflineMode) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                                contentDescription = null,
                                tint = if (hasInternet && !state.isOfflineMode) posColors.success else posColors.warning
                            )
                            Text("Sync Queue & Companion Health", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { viewModel.syncOfflineQueueNow() },
                            modifier = Modifier.testTag("desktop_sync_now_button")
                        ) {
                            Icon(Icons.Filled.Sync, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Sync Now")
                        }
                    }
                    Text("Pending offline sales: $pendingOfflineSales", style = MaterialTheme.typography.bodySmall)
                    Text("Pending offline expenses: $pendingOfflineExpenses", style = MaterialTheme.typography.bodySmall)
                    Text("Pending n8n / webhook outbox events: $pendingOutboxCount", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Companion Endpoints: Firestore Real-Time Stream + Automated n8n Webhook Dispatcher.",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
                }
            }
        }
    }
}
