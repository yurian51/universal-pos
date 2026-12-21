package space.altavox.ui.screens.trust

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddModerator
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import space.altavox.domain.trust.TrustCaseType
import space.altavox.domain.trust.TrustVerificationStatus
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UniversalTrustDashboard(
    posState: PosUiState,
    trustState: UniversalTrustUiState,
    onNavigateSection: (TrustScreenSection) -> Unit,
    onSelectCase: (String, TrustCaseType, TrustScreenSection?) -> Unit
) {
    val isSw = posState.language == "sw"
    val posColors = LocalPosColors.current

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("universal_trust_dashboard"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (isSw) "Muhtasari wa Uhakiki wa Kweli (Real Data)" else "Compliance & Identity Telemetry",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (isSw) "Mauzo ya kawaida ya POS hayazuiwi hata kama mtandao au uhakiki uko nje ya mtandao."
                        else "Standard POS checkout remains uninterrupted even if verification services are offline or pending.",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                }
            }
        }

        item {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = 2
            ) {
                TrustMetricTile(
                    label = if (isSw) "Kesi Zote" else "Total Cases",
                    value = trustState.totalCases.toString(),
                    sub = "${trustState.kycCases.size} KYC • ${trustState.kybCases.size} KYB",
                    modifier = Modifier.weight(1f)
                )
                TrustMetricTile(
                    label = if (isSw) "Zilizothibitishwa" else "Verified",
                    value = trustState.verifiedCount.toString(),
                    sub = if (isSw) "Uthibitisho wa seva" else "Server-confirmed",
                    modifier = Modifier.weight(1f)
                )
                TrustMetricTile(
                    label = if (isSw) "Zinasubiri Ukaguzi" else "Pending Review",
                    value = trustState.pendingReviewCount.toString(),
                    sub = "${trustState.unsyncedDraftCount} local/queued",
                    modifier = Modifier.weight(1f)
                )
                TrustMetricTile(
                    label = if (isSw) "Hatari Kubwa/Juu" else "High / Critical Risk",
                    value = trustState.highCriticalRiskCount.toString(),
                    sub = "${trustState.identityDocuments.size + trustState.businessDocuments.size} encrypted docs",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Text(
                if (isSw) "Vitendo vya Haraka" else "Quick Actions",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onNavigateSection(TrustScreenSection.KYC_REGISTRATION) },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("trust_quick_new_kyc")
                ) {
                    Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                    Text(if (isSw) "Usajili KYC" else "New KYC")
                }
                Button(
                    onClick = { onNavigateSection(TrustScreenSection.KYB_REGISTRATION) },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("trust_quick_new_kyb")
                ) {
                    Icon(Icons.Filled.Business, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                    Text(if (isSw) "Usajili KYB" else "New KYB")
                }
                OutlinedButton(
                    onClick = { onNavigateSection(TrustScreenSection.DOCUMENT_CAPTURE) },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("trust_quick_capture")
                ) {
                    Icon(Icons.Filled.DocumentScanner, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                    Text(if (isSw) "Pakia & OCR" else "Capture & OCR")
                }
                OutlinedButton(
                    onClick = { onNavigateSection(TrustScreenSection.MANUAL_REVIEW) },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("trust_quick_review")
                ) {
                    Icon(Icons.Filled.FactCheck, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                    Text(if (isSw) "Foleni ya Ukaguzi" else "Review Queue")
                }
                OutlinedButton(
                    onClick = { onNavigateSection(TrustScreenSection.DOCUMENT_EXPIRY) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Filled.Schedule, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                    Text(if (isSw) "Muda wa Hati" else "Expiry Alerts")
                }
                OutlinedButton(
                    onClick = { onNavigateSection(TrustScreenSection.COMPLIANCE) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Filled.AddModerator, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                    Text(if (isSw) "PDPA & AML" else "PDPA & AML")
                }
            }
        }

        item {
            Text(
                if (isSw) "Hali ya Watoa Huduma (NIDA / BRELA / TRA)" else "Registry & Verification Adapters",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }
        items(trustState.providerIntegrations, key = { it.id }) { cfg ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, posColors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(cfg.providerKind, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Text(cfg.lastHealthStatus, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = posColors.accentBlueContainer
                    ) {
                        Text(
                            cfg.mode,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        item {
            Text(
                if (isSw) "Kesi za Hivi Karibuni" else "Recent KYC & KYB Cases",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }

        if (trustState.kycCases.isEmpty() && trustState.kybCases.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (isSw) "Hakuna kesi za KYC au KYB bado. Tumia Usajili KYC au KYB kuanza."
                        else "No KYC or KYB cases yet. Start by submitting an Individual KYC or Business KYB registration.",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                }
            }
        }

        items(trustState.kycCases, key = { it.id }) { c ->
            val status = TrustVerificationStatus.fromCode(c.status)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, posColors.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectCase(c.id, TrustCaseType.KYC, TrustScreenSection.VERIFICATION_STATUS) }
            ) {
                Row(
                    Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("KYC • ${c.subjectDisplayName}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${c.subjectScope} • Risk: ${c.riskLevel} (${c.riskScore}) • ${c.syncState}",
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.mutedText
                        )
                    }
                    TrustStatusBadge(status = status, isSw = isSw)
                }
            }
        }

        items(trustState.kybCases, key = { it.id }) { c ->
            val status = TrustVerificationStatus.fromCode(c.status)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, posColors.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectCase(c.id, TrustCaseType.KYB, TrustScreenSection.VERIFICATION_STATUS) }
            ) {
                Row(
                    Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("KYB • ${c.businessDisplayName}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${c.entityStructure} • Risk: ${c.riskLevel} (${c.riskScore}) • ${c.syncState}",
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.mutedText
                        )
                    }
                    TrustStatusBadge(status = status, isSw = isSw)
                }
            }
        }
    }
}

@Composable
fun TrustMetricTile(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    val posColors = LocalPosColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, posColors.border),
        modifier = modifier
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(sub, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
        }
    }
}

@Composable
fun TrustStatusBadge(status: TrustVerificationStatus, isSw: Boolean) {
    val posColors = LocalPosColors.current
    val (bg, fg) = when (status) {
        TrustVerificationStatus.VERIFIED -> posColors.successContainer to posColors.success
        TrustVerificationStatus.REJECTED,
        TrustVerificationStatus.EXPIRED -> posColors.dangerContainer to posColors.danger
        TrustVerificationStatus.REQUIRES_REVIEW,
        TrustVerificationStatus.PENDING_VERIFICATION,
        TrustVerificationStatus.UNDER_REVIEW -> posColors.warningContainer to posColors.warning
        else -> posColors.accentBlueContainer to posColors.accentBlue
    }
    Surface(shape = RoundedCornerShape(8.dp), color = bg) {
        Text(
            text = status.label(isSw),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
