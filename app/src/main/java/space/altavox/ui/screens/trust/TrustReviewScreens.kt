package space.altavox.ui.screens.trust

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.RolePermissionMatrix
import space.altavox.domain.trust.TrustCaseType
import space.altavox.domain.trust.TrustProviderKind
import space.altavox.domain.trust.TrustVerificationStatus
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VerificationStatusScreen(
    posState: PosUiState,
    trustState: UniversalTrustUiState,
    onSelectCase: (String, TrustCaseType) -> Unit,
    onRunProviderCheck: (String, TrustCaseType, TrustProviderKind) -> Unit
) {
    val isSw = posState.language == "sw"
    val posColors = LocalPosColors.current

    val selectedKyc = trustState.kycCases.firstOrNull { it.id == trustState.selectedCaseId }
    val selectedKyb = trustState.kybCases.firstOrNull { it.id == trustState.selectedCaseId }
    val activeCaseId = selectedKyc?.id ?: selectedKyb?.id ?: trustState.kycCases.firstOrNull()?.id ?: trustState.kybCases.firstOrNull()?.id.orEmpty()
    val activeCaseType = when {
        selectedKyb != null -> TrustCaseType.KYB
        selectedKyc != null -> TrustCaseType.KYC
        trustState.kycCases.isNotEmpty() -> TrustCaseType.KYC
        else -> TrustCaseType.KYB
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("verification_status_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                if (isSw) "Hali ya Uhakiki & Mtoa Huduma" else "Verification Status & Evidence Timeline",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                if (isSw) "Hali 8 rasmi zinaonyeshwa wazi bila kubahatisha uthibitisho wa NIDA/BRELA/TRA."
                else "All 8 official states distinguish clearly between OCR/Sandbox checks and verified approvals.",
                style = MaterialTheme.typography.bodySmall,
                color = posColors.mutedText
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                trustState.kycCases.forEach { c ->
                    FilterChip(
                        selected = activeCaseId == c.id,
                        onClick = { onSelectCase(c.id, TrustCaseType.KYC) },
                        label = { Text("KYC: ${c.subjectDisplayName}") },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )
                }
                trustState.kybCases.forEach { c ->
                    FilterChip(
                        selected = activeCaseId == c.id,
                        onClick = { onSelectCase(c.id, TrustCaseType.KYB) },
                        label = { Text("KYB: ${c.businessDisplayName}") },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )
                }
            }
        }

        if (activeCaseId.isNotBlank()) {
            val statusStr = selectedKyc?.status ?: selectedKyb?.status
                ?: trustState.kycCases.firstOrNull { it.id == activeCaseId }?.status
                ?: trustState.kybCases.firstOrNull { it.id == activeCaseId }?.status
                ?: TrustVerificationStatus.DOCUMENT_UPLOADED.name
            val curStatus = TrustVerificationStatus.fromCode(statusStr)

            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, posColors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Case $activeCaseId ($activeCaseType)", fontWeight = FontWeight.Bold)
                            TrustStatusBadge(curStatus, isSw)
                        }
                        Text(
                            if (isSw) "Endesha Uhakiki wa Mfumo / Mtoa Huduma:" else "Run Registry / Provider Adapter Check:",
                            style = MaterialTheme.typography.labelMedium
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            TrustProviderKind.entries.forEach { pk ->
                                OutlinedButton(
                                    onClick = { onRunProviderCheck(activeCaseId, activeCaseType, pk) },
                                    enabled = !trustState.isBusy,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text(pk.name.replace('_', ' '), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                if (isSw) "Ukaguzi wa Watoa Huduma (${trustState.verificationChecks.size})" else "Verification Checks Ledger",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }
        items(trustState.verificationChecks.filter { activeCaseId.isBlank() || it.caseId == activeCaseId }, key = { it.id }) { chk ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, posColors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("${chk.providerKind} • ${chk.outcome} (${chk.providerMode})", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                    Text(chk.summary, style = MaterialTheme.typography.bodySmall)
                    Text("Ref: ${chk.referenceId} • Official Verify: ${chk.grantsOfficialVerification}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                }
            }
        }

        item {
            Text(
                if (isSw) "Ushahidi Uliokusanywa (${trustState.verificationEvidence.size})" else "Verification Evidence",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }
        items(trustState.verificationEvidence.filter { activeCaseId.isBlank() || it.caseId == activeCaseId }, key = { it.id }) { ev ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(10.dp)) {
                    Text("${ev.evidenceKind} • ${ev.caseId}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
                    Text(ev.summary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
fun ManualReviewScreen(
    posState: PosUiState,
    trustState: UniversalTrustUiState,
    onDecide: (caseId: String, caseType: TrustCaseType, targetStatus: TrustVerificationStatus, reason: String) -> Unit
) {
    val isSw = posState.language == "sw"
    val posColors = LocalPosColors.current
    val member = posState.activeMember
    val actorUid = posState.userProfile?.userId.orEmpty()
    val canApprove = RolePermissionMatrix.hasPermission(member, PosPermission.TRUST_APPROVE_CASES)
    val requireMakerChecker = trustState.retentionPolicies.firstOrNull()?.requireMakerChecker ?: true

    var reasonInput by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("QUEUE") }

    val combined = remember(trustState.kycCases, trustState.kybCases, filterMode) {
        buildList {
            trustState.kycCases.forEach { c ->
                add(ReviewCaseRow(c.id, TrustCaseType.KYC, c.subjectDisplayName, c.status, c.riskLevel, c.riskScore, c.submittedByUid, c.syncState))
            }
            trustState.kybCases.forEach { c ->
                add(ReviewCaseRow(c.id, TrustCaseType.KYB, c.businessDisplayName, c.status, c.riskLevel, c.riskScore, c.submittedByUid, c.syncState))
            }
        }.filter { row ->
            if (filterMode == "QUEUE") row.status != TrustVerificationStatus.VERIFIED.name else true
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("manual_review_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                if (isSw) "Foleni ya Ukaguzi wa Afisa (Maker-Checker)" else "Manual Compliance Review Queue",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                if (!canApprove) "Read-only queue: TRUST_APPROVE_CASES permission required to approve or reject."
                else if (requireMakerChecker) "Maker-Checker active: submitter cannot self-approve VERIFIED status."
                else "Maker-Checker relaxed by business policy; all decisions are logged server-side.",
                style = MaterialTheme.typography.bodySmall,
                color = posColors.mutedText
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = filterMode == "QUEUE",
                    onClick = { filterMode = "QUEUE" },
                    label = { Text(if (isSw) "Zinazosubiri" else "Action Queue") },
                    modifier = Modifier.minimumInteractiveComponentSize()
                )
                FilterChip(
                    selected = filterMode == "ALL",
                    onClick = { filterMode = "ALL" },
                    label = { Text(if (isSw) "Zote" else "All Cases") },
                    modifier = Modifier.minimumInteractiveComponentSize()
                )
            }
        }

        item {
            OutlinedTextField(
                value = reasonInput,
                onValueChange = { reasonInput = it },
                label = { Text(if (isSw) "Sababu / Maelezo ya Ukaguzi (Lazima ukikataa)" else "Reviewer Reason / Notes (Required on Reject)") },
                modifier = Modifier.fillMaxWidth().testTag("manual_review_reason_input")
            )
        }

        items(combined, key = { it.id }) { row ->
            val st = TrustVerificationStatus.fromCode(row.status)
            val isSelfSubmit = requireMakerChecker && row.submittedByUid == actorUid
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, posColors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${row.caseType.name} • ${row.displayName}", fontWeight = FontWeight.Bold)
                            Text(
                                "Risk: ${row.riskLevel} (${row.riskScore}) • Sync: ${row.syncState}",
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.mutedText
                            )
                        }
                        TrustStatusBadge(st, isSw)
                    }
                    if (isSelfSubmit) {
                        Text(
                            if (isSw) "Maker-Checker: Afisa mwingine anahitajika kuidhinisha kesi uliyoanzisha."
                            else "Maker-Checker guard: a second authorized reviewer must approve this self-submitted case.",
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.warning
                        )
                    }
                    if (canApprove) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    onDecide(row.id, row.caseType, TrustVerificationStatus.UNDER_REVIEW, reasonInput.ifBlank { "Assigned for detailed compliance review" })
                                },
                                enabled = !trustState.isBusy,
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                            ) {
                                Text("Review", style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = {
                                    onDecide(row.id, row.caseType, TrustVerificationStatus.REJECTED, reasonInput)
                                },
                                enabled = !trustState.isBusy,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = posColors.danger),
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("review_reject_${row.id}")
                            ) {
                                Text("Reject", style = MaterialTheme.typography.labelSmall)
                            }
                            Button(
                                onClick = {
                                    onDecide(row.id, row.caseType, TrustVerificationStatus.VERIFIED, reasonInput.ifBlank { "Verified by authorized reviewer" })
                                },
                                enabled = !trustState.isBusy && !isSelfSubmit && !posState.isOfflineMode,
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("review_approve_${row.id}")
                            ) {
                                Text("Verify", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class ReviewCaseRow(
    val id: String,
    val caseType: TrustCaseType,
    val displayName: String,
    val status: String,
    val riskLevel: String,
    val riskScore: Int,
    val submittedByUid: String,
    val syncState: String
)
