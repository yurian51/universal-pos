package space.altavox.ui.screens.trust

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import space.altavox.domain.trust.TrustDocumentCategory
import space.altavox.domain.trust.TrustProviderConfig
import space.altavox.domain.trust.TrustProviderKind
import space.altavox.domain.trust.TrustProviderMode
import space.altavox.domain.trust.TrustVerificationStatus
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.LocalPosColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AuditHistoryScreen(
    posState: PosUiState,
    trustState: UniversalTrustUiState
) {
    val isSw = posState.language == "sw"
    val posColors = LocalPosColors.current
    var query by remember { mutableStateOf("") }
    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }

    val filtered = remember(trustState.auditEvents, query) {
        val q = query.trim()
        if (q.isBlank()) trustState.auditEvents
        else trustState.auditEvents.filter {
            it.action.contains(q, true) ||
                it.detail.contains(q, true) ||
                it.targetCaseId.contains(q, true) ||
                it.actorName.contains(q, true)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("audit_history_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text(
                if (isSw) "Kumbukumbu Zisizobadilika (Audit Trail)" else "Immutable Verification Audit Trail",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(if (isSw) "Tafuta kitendo, kesi au afisa" else "Search action, case ID, or actor") },
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                singleLine = true
            )
        }

        items(filtered, key = { it.id }) { ev ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, posColors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${ev.entityType} • ${ev.action}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                        Text(dateFmt.format(Date(ev.createdEpochMs)), style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                    }
                    if (ev.previousState.isNotBlank() || ev.newState.isNotBlank()) {
                        Text("State: ${ev.previousState.ifBlank { "—" }} → ${ev.newState}", style = MaterialTheme.typography.labelSmall, color = posColors.accentBlue)
                    }
                    Text(ev.detail, style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Actor: ${ev.actorName.ifBlank { ev.actorUid }} • Case: ${ev.targetCaseId.ifBlank { "Global" }} • ${ev.syncState}",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
                }
            }
        }
    }
}

@Composable
fun DocumentExpiryScreen(
    posState: PosUiState,
    trustState: UniversalTrustUiState,
    onRunSweep: () -> Unit
) {
    val isSw = posState.language == "sw"
    val posColors = LocalPosColors.current
    val now = System.currentTimeMillis()
    val warnMs = (trustState.retentionPolicies.firstOrNull()?.expiryWarningDays ?: 30) * 86_400_000L

    val expiringIdDocs = remember(trustState.identityDocuments, now) {
        trustState.identityDocuments.filter { it.expiryEpochMs > 0L && it.expiryEpochMs <= now + warnMs }
    }
    val expiringBizDocs = remember(trustState.businessDocuments, now) {
        trustState.businessDocuments.filter { it.expiryEpochMs > 0L && it.expiryEpochMs <= now + warnMs }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("document_expiry_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (isSw) "Ufuatiliaji wa Muda wa Nyaraka" else "Document Expiry Monitoring",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (isSw) "Nyaraka zinazokaribia kuisha au zilizokwisha muda huwekwa EXPIRED."
                        else "Flags expired or expiring IDs/licences and triggers re-verification workflows.",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                }
                Button(
                    onClick = onRunSweep,
                    enabled = !trustState.isBusy,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("run_expiry_sweep_btn")
                ) {
                    Text(if (isSw) "Kagua Sasa" else "Run Scan")
                }
            }
        }

        if (expiringIdDocs.isEmpty() && expiringBizDocs.isEmpty()) {
            item {
                Surface(shape = RoundedCornerShape(12.dp), color = posColors.successContainer, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        if (isSw) "Hakuna nyaraka zilizokwisha muda au zinazoisha hivi karibuni."
                        else "All dated identity and business documents are currently within validity window.",
                        modifier = Modifier.padding(14.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.success
                    )
                }
            }
        }

        items(expiringIdDocs, key = { it.id }) { d ->
            val expired = d.expiryEpochMs < now
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (expired) posColors.dangerContainer else posColors.warningContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("KYC ${d.documentType} (${d.documentNumberMasked})", fontWeight = FontWeight.Bold)
                        Text("Expiry: ${d.expiryDateIso} • Case ${d.kycCaseId}", style = MaterialTheme.typography.labelSmall)
                    }
                    TrustStatusBadge(TrustVerificationStatus.fromCode(d.status), isSw)
                }
            }
        }

        items(expiringBizDocs, key = { it.id }) { d ->
            val expired = d.expiryEpochMs < now
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (expired) posColors.dangerContainer else posColors.warningContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("KYB ${d.documentType} (${d.documentNumberMasked})", fontWeight = FontWeight.Bold)
                        Text("Expiry: ${d.expiryDateIso} • Case ${d.kybCaseId}", style = MaterialTheme.typography.labelSmall)
                    }
                    TrustStatusBadge(TrustVerificationStatus.fromCode(d.status), isSw)
                }
            }
        }
    }
}

@Composable
fun TrustSettingsScreen(
    posState: PosUiState,
    trustState: UniversalTrustUiState,
    onSaveProvider: (TrustProviderConfig) -> Unit,
    onSavePolicy: (
        category: TrustDocumentCategory,
        retentionDays: Int,
        requireMakerChecker: Boolean,
        gateCreditAboveMinor: Long,
        expiryWarningDays: Int
    ) -> Unit
) {
    val isSw = posState.language == "sw"
    val posColors = LocalPosColors.current

    val currentPolicy = trustState.retentionPolicies.firstOrNull()
    var makerChecker by remember(currentPolicy?.updatedEpochMs) { mutableStateOf(currentPolicy?.requireMakerChecker ?: true) }
    var warnDaysStr by remember(currentPolicy?.updatedEpochMs) { mutableStateOf((currentPolicy?.expiryWarningDays ?: 30).toString()) }
    var retentionDaysStr by remember(currentPolicy?.updatedEpochMs) { mutableStateOf((currentPolicy?.retentionDays ?: 1825).toString()) }
    var creditGateStr by remember(currentPolicy?.updatedEpochMs) { mutableStateOf((currentPolicy?.gateCustomerCreditAboveMinor ?: 0L).toString()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("trust_settings_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                if (isSw) "Mipangilio ya Universal Trust & Watoa Huduma" else "Trust Policies & Provider Integrations",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, posColors.border),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (isSw) "Lazimisha Maker-Checker (Wakaguzi 2)" else "Require Maker-Checker Approval", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = makerChecker, onCheckedChange = { makerChecker = it }, modifier = Modifier.minimumInteractiveComponentSize())
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = retentionDaysStr,
                            onValueChange = { retentionDaysStr = it },
                            label = { Text("AML Retention (days)") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = warnDaysStr,
                            onValueChange = { warnDaysStr = it },
                            label = { Text("Expiry Warn (days)") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }
                    OutlinedTextField(
                        value = creditGateStr,
                        onValueChange = { creditGateStr = it },
                        label = { Text("Credit Sale KYC Threshold Minor (0 = Off)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Button(
                        onClick = {
                            onSavePolicy(
                                TrustDocumentCategory.IDENTITY,
                                retentionDaysStr.toIntOrNull() ?: 1825,
                                makerChecker,
                                creditGateStr.toLongOrNull() ?: 0L,
                                warnDaysStr.toIntOrNull() ?: 30
                            )
                        },
                        enabled = !trustState.isBusy,
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                    ) {
                        Text(if (isSw) "Hifadhi Sera ya Uzingatiaji" else "Save Compliance Policy")
                    }
                }
            }
        }

        item {
            Text(
                if (isSw) "Mifumo ya Nje (NIDA / BRELA / TRA / KYC)" else "External Verification Adapters",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                if (isSw) "Siri/funguo za API zinawekwa kwenye seva ya Cloud Functions pekee, kamwe si kwenye programu."
                else "Institutional API credentials live exclusively on the backend secret store (never stored client-side).",
                style = MaterialTheme.typography.labelSmall,
                color = posColors.mutedText
            )
        }

        items(trustState.providerIntegrations, key = { it.id }) { item ->
            val kind = TrustProviderKind.entries.firstOrNull { it.name == item.providerKind } ?: TrustProviderKind.IDENTITY_PROVIDER
            var selectedMode by remember(item.updatedEpochMs) {
                mutableStateOf(TrustProviderMode.entries.firstOrNull { it.name == item.mode } ?: TrustProviderMode.MANUAL_VERIFICATION)
            }
            var credRef by remember(item.updatedEpochMs) { mutableStateOf(item.credentialReference) }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, posColors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(kind.displayName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TrustProviderMode.entries.forEach { m ->
                            FilterChip(
                                selected = selectedMode == m,
                                onClick = { selectedMode = m },
                                label = { Text(m.name.replace('_', ' '), style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }
                    }
                    if (selectedMode == TrustProviderMode.PRODUCTION) {
                        OutlinedTextField(
                            value = credRef,
                            onValueChange = { credRef = it },
                            label = { Text("Server Secret / Credential Ref Name") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            onSaveProvider(
                                TrustProviderConfig(
                                    providerKind = kind,
                                    mode = selectedMode,
                                    endpointUrl = if (selectedMode == TrustProviderMode.PRODUCTION) "https://functions.cloud.altavox.space/trust" else "",
                                    credentialReference = credRef,
                                    isEnabled = selectedMode != TrustProviderMode.DISABLED,
                                    lastHealthStatus = "${selectedMode.labelEn} configured"
                                )
                            )
                        },
                        enabled = !trustState.isBusy,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text(if (isSw) "Hifadhi Mipangilio" else "Save Adapter")
                    }
                }
            }
        }
    }
}
