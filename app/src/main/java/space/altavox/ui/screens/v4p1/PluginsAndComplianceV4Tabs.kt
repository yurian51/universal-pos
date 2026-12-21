package space.altavox.ui.screens.v4p1

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import space.altavox.data.local.ComplianceRecordEntity
import space.altavox.data.local.InstalledPluginEntity
import space.altavox.data.local.PdpcDataRequestEntity
import space.altavox.data.local.PluginAuditEventEntity
import space.altavox.domain.enterprise.v4.ComplianceCenterEngine
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@Composable
fun PluginMarketplaceV4Tab(
    plugins: List<InstalledPluginEntity>,
    auditEvents: List<PluginAuditEventEntity>,
    isSw: Boolean,
    canManage: Boolean,
    onInstallManifest: (String) -> Unit,
    onTogglePlugin: (id: String, enabled: Boolean) -> Unit,
    onUninstall: (id: String) -> Unit
) {
    val posColors = LocalPosColors.current
    var showInstall by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        if (isSw) "Plugin SDK Salama (Bila Dynamic Code Loading)" else "Declarative Plugin SDK (Zero DCL)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (isSw) "Viongezi hutumia manifest ya JSON yenye SHA-256, ruhusa zilizodhibitiwa na HTTPS webhook pekee (hakuna .dex/.jar/.so au SSRF)."
                        else "Extensions are SHA-256 fingerprinted JSON manifests with strict scope allowlists, version compatibility & HTTPS-only SSRF-guarded webhooks.",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                }
            }
        }
        if (canManage) {
            item {
                Button(onClick = { showInstall = true }, modifier = Modifier.fillMaxWidth().testTag("v4_install_plugin_button")) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (isSw) "Weka Manifest ya Plugin" else "Install Plugin Manifest")
                }
            }
        }

        items(plugins, key = { it.id }) { plg ->
            Card(shape = RoundedCornerShape(12.dp)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${plg.name} v${plg.version}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text("${plg.pluginId} • ${plg.category} • ${plg.trustStatus}", style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, color = posColors.mutedText)
                        }
                        Switch(checked = plg.enabled, onCheckedChange = { if (canManage) onTogglePlugin(plg.id, it) }, enabled = canManage)
                    }
                    Text("Scopes: ${plg.scopesJson} • Hooks: ${plg.hooksJson}", style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, color = posColors.mutedText)
                    Text(plg.lastCheckNote, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                    if (canManage) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { onUninstall(plg.id) }) { Text(if (isSw) "Ondoa" else "Uninstall") }
                        }
                    }
                }
            }
        }

        if (auditEvents.isNotEmpty()) {
            item {
                Text(if (isSw) "Kumbukumbu za Ukaguzi wa Plugins" else "Plugin Security Audit Trail", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            items(auditEvents.take(15), key = { it.id }) { ev ->
                Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))) {
                    Column(Modifier.fillMaxWidth().padding(10.dp)) {
                        Text("${ev.action} • ${ev.pluginId}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFamily)
                        Text("${ev.detail} (${ev.actorName})", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                    }
                }
            }
        }
    }

    if (showInstall) {
        var json by remember {
            mutableStateOf(
                """
                {
                  "pluginId": "tz.receipt.webhook",
                  "name": "Receipt Sync Hook",
                  "version": "1.0.0",
                  "minPosVersion": 1,
                  "author": "Merchant Ops",
                  "category": "FISCAL",
                  "scopes": ["READ_SALES", "WEBHOOK_RECEIPT"],
                  "hooks": ["ON_SALE_COMPLETED"],
                  "webhookUrl": "https://example.org/pos/receipt-hook"
                }
                """.trimIndent()
            )
        }
        Dialog(onDismissRequest = { showInstall = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 6.dp, modifier = Modifier.fillMaxWidth(0.92f)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (isSw) "Manifest ya JSON ya Plugin" else "Install Declarative Plugin JSON", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = json, onValueChange = { json = it }, minLines = 6, maxLines = 12, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showInstall = false }) { Text(if (isSw) "Ghairi" else "Cancel") }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = { onInstallManifest(json); showInstall = false }) { Text(if (isSw) "Thibitisha & Weka" else "Validate & Install") }
                    }
                }
            }
        }
    }
}

@Composable
fun ComplianceCenterV4Tab(
    records: List<ComplianceRecordEntity>,
    pdpcRequests: List<PdpcDataRequestEntity>,
    isSw: Boolean,
    canManage: Boolean,
    onUpdateControl: (code: String, status: String, evidenceRef: String, expiryIso: String, note: String) -> Unit,
    onCreatePdpcRequest: (type: String, subject: String, summary: String, legalHold: Boolean) -> Unit,
    onUpdatePdpcStatus: (id: String, status: String, note: String) -> Unit
) {
    val posColors = LocalPosColors.current
    val score = remember(records) { ComplianceCenterEngine.evaluateReadinessScorePct(records.map { it.status }) }
    var editing by remember { mutableStateOf<ComplianceRecordEntity?>(null) }
    var showNewPdpc by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(if (isSw) "Utiifu wa Kikanuni (Readiness — Ushahidi wa Mfanyabiashara)" else "Regulatory Readiness Score (Merchant-Evidenced)", style = MaterialTheme.typography.labelLarge)
                    Text("$score%", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFamily)
                    Text(
                        "${records.count { it.status == "COMPLIANT" }}/${records.size} controls evidenced (TRA, PDPA No. 11/2022, Audit, Pharmacy)",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                    Text(
                        if (isSw) "Kumbuka: Hiki si cheti rasmi cha TRA au PDPC. Uthibitisho wa kisheria unahitaji usajili na EFD/VFD iliyoidhinishwa."
                        else "Note: Internal readiness tracker only — not an official TRA EFD/VFD or PDPC certification.",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
                }
            }
        }

        if (canManage) {
            item {
                OutlinedButton(
                    onClick = { showNewPdpc = true },
                    modifier = Modifier.fillMaxWidth().testTag("v4_new_pdpc_request_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (isSw) "Sajili Ombi la PDPC / Breach / Transfer" else "Log PDPC Request / Breach / Transfer")
                }
            }
        }

        if (pdpcRequests.isNotEmpty()) {
            item {
                Text(if (isSw) "Rejista ya Tanzania PDPA / PDPC" else "Tanzania PDPA / PDPC Register", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            items(pdpcRequests, key = { it.id }) { req ->
                Card(shape = RoundedCornerShape(10.dp)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(req.requestType, style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, color = MaterialTheme.colorScheme.primary)
                            Text(req.status, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                        Text(req.subjectName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(req.summary, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                        if (req.legalRetentionHold) {
                            Text("Legal Retention Hold ACTIVE (cannot erase ledger records)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                        }
                        if (canManage && req.status != "CLOSED") {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = { onUpdatePdpcStatus(req.id, "CLOSED", "Reviewed & closed in Compliance Center") }) {
                                    Text(if (isSw) "Funga" else "Close Case")
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(if (isSw) "Udhibiti wa Kikanuni (Controls)" else "Regulatory Controls", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        items(records, key = { it.id }) { rec ->
            Card(shape = RoundedCornerShape(12.dp)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${rec.controlCode} • ${rec.framework}", style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, color = posColors.mutedText)
                        Text(rec.status, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                    Text(rec.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    if (rec.evidenceRef.isNotBlank()) Text("Evidence: ${rec.evidenceRef}", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                    if (rec.expiryDateIso.isNotBlank()) Text("Review/Expiry: ${rec.expiryDateIso}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                    if (canManage) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            OutlinedButton(onClick = { editing = rec }) {
                                Text(if (isSw) "Sasisha Ushahidi" else "Update Evidence")
                            }
                        }
                    }
                }
            }
        }
    }

    editing?.let { rec ->
        var status by remember(rec.id) { mutableStateOf(rec.status) }
        var evidence by remember(rec.id) { mutableStateOf(rec.evidenceRef) }
        var expiry by remember(rec.id) { mutableStateOf(rec.expiryDateIso) }
        var note by remember(rec.id) { mutableStateOf(rec.notes) }

        Dialog(onDismissRequest = { editing = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 6.dp, modifier = Modifier.fillMaxWidth(0.92f)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${rec.controlCode}: ${rec.title}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("COMPLIANT", "PARTIAL", "NON_COMPLIANT", "NEEDS_EVIDENCE").forEach { s ->
                            FilterChip(selected = status == s, onClick = { status = s }, label = { Text(s) })
                        }
                    }
                    OutlinedTextField(value = evidence, onValueChange = { evidence = it }, label = { Text("Evidence Ref (TIN/Cert/Doc ID)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = expiry, onValueChange = { expiry = it }, label = { Text("Expiry / Next Review (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Reviewer Note") }, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { editing = null }) { Text(if (isSw) "Ghairi" else "Cancel") }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = { onUpdateControl(rec.controlCode, status, evidence, expiry, note); editing = null }) { Text(if (isSw) "Hifadhi" else "Save") }
                    }
                }
            }
        }
    }

    if (showNewPdpc) {
        var reqType by remember { mutableStateOf("ACCESS") }
        var subject by remember { mutableStateOf("") }
        var summary by remember { mutableStateOf("") }
        var hold by remember { mutableStateOf(false) }

        Dialog(onDismissRequest = { showNewPdpc = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 6.dp, modifier = Modifier.fillMaxWidth(0.92f)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (isSw) "Ombi la PDPC / Tukio la Faragha" else "New PDPC Request / Privacy Event", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ComplianceCenterEngine.ALLOWED_PDPC_REQUEST_TYPES.forEach { t ->
                            FilterChip(selected = reqType == t, onClick = { reqType = t }, label = { Text(t) })
                        }
                    }
                    OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Data Subject / Incident Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = summary, onValueChange = { summary = it }, label = { Text("Factual Summary / Permit Ref") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = hold, onCheckedChange = { hold = it })
                        Text(if (isSw) "Legal Retention Hold (Usifute rekodi za fedha)" else "Apply Legal Retention Hold", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showNewPdpc = false }) { Text(if (isSw) "Ghairi" else "Cancel") }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = {
                            onCreatePdpcRequest(reqType, subject, summary, hold)
                            showNewPdpc = false
                        }) { Text(if (isSw) "Sajili" else "Submit") }
                    }
                }
            }
        }
    }
}
