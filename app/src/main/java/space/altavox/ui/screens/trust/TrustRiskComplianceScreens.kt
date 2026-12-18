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
import org.json.JSONArray
import space.altavox.domain.trust.DataSubjectRequestType
import space.altavox.domain.trust.TrustCaseType
import space.altavox.domain.trust.TrustRiskLevel
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.LocalPosColors

@Composable
fun RiskAssessmentScreen(
    posState: PosUiState,
    trustState: UniversalTrustUiState,
    onOverrideSignal: (caseId: String, caseType: TrustCaseType, signalCode: String, reason: String) -> Unit
) {
    val isSw = posState.language == "sw"
    val posColors = LocalPosColors.current
    var overrideReason by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("risk_assessment_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                if (isSw) "Tathmini ya Hatari ya KYC/KYB & AML" else "AML / KYC Risk Assessment Engine",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                if (isSw) "Viashiria vya hatari vina maelezo wazi na vinaweza kurekebishwa na afisa mwenye mamlaka."
                else "Explainable risk scoring (LOW / MEDIUM / HIGH / CRITICAL). OCR mismatches trigger human review, never auto-fraud.",
                style = MaterialTheme.typography.bodySmall,
                color = posColors.mutedText
            )
        }

        item {
            OutlinedTextField(
                value = overrideReason,
                onValueChange = { overrideReason = it },
                label = { Text(if (isSw) "Sababu ya Marekebisho ya Afisa" else "Compliance Override Justification (>= 6 chars)") },
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (trustState.riskAssessments.isEmpty()) {
            item {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        if (isSw) "Hakuna tathmini ya hatari bado." else "No risk assessments recorded yet.",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                }
            }
        }

        items(trustState.riskAssessments, key = { it.id }) { assessment ->
            val level = TrustRiskLevel.entries.firstOrNull { it.name == assessment.riskLevel } ?: TrustRiskLevel.LOW
            val badgeColors = when (level) {
                TrustRiskLevel.CRITICAL, TrustRiskLevel.HIGH -> posColors.dangerContainer to posColors.danger
                TrustRiskLevel.MEDIUM -> posColors.warningContainer to posColors.warning
                TrustRiskLevel.LOW -> posColors.successContainer to posColors.success
            }
            val parsedSignals = remember(assessment.signalsJson) {
                runCatching {
                    val arr = JSONArray(assessment.signalsJson)
                    (0 until arr.length()).map { i -> arr.getJSONObject(i) }
                }.getOrDefault(emptyList())
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, posColors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${assessment.caseType} • ${assessment.caseId}", fontWeight = FontWeight.Bold)
                        Surface(shape = RoundedCornerShape(8.dp), color = badgeColors.first) {
                            Text(
                                "${level.label(isSw)} (${assessment.riskScore}/100)",
                                color = badgeColors.second,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Text(assessment.summary, style = MaterialTheme.typography.bodySmall)
                    parsedSignals.forEach { sig ->
                        val code = sig.optString("code")
                        val title = sig.optString("title")
                        val detail = sig.optString("detail")
                        val overridden = sig.optBoolean("overridden")
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                Modifier.padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(if (overridden) "$title [OVERRIDDEN]" else title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
                                    Text(detail, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                }
                                if (!overridden && code.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = {
                                            val cType = if (assessment.caseType == "KYB") TrustCaseType.KYB else TrustCaseType.KYC
                                            onOverrideSignal(assessment.caseId, cType, code, overrideReason)
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Text("Override", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ComplianceDashboard(
    posState: PosUiState,
    trustState: UniversalTrustUiState,
    onSubmitDsr: (caseId: String, subjectName: String, requestType: DataSubjectRequestType, detail: String) -> Unit
) {
    val isSw = posState.language == "sw"
    val posColors = LocalPosColors.current

    var dsrType by remember { mutableStateOf(DataSubjectRequestType.ACCESS_EXPORT) }
    var dsrCaseId by remember(trustState.selectedCaseId) { mutableStateOf(trustState.selectedCaseId) }
    var dsrSubject by remember { mutableStateOf("") }
    var dsrDetail by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("compliance_dashboard_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                if (isSw) "Uzingatiaji wa PDPA 2022 & AML/CFT" else "PDPA 2022 & AML Compliance Center",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = posColors.accentBlueContainer,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
            ) {
                Text(
                    if (isSw) "Miundombinu hii inaandaa uzingatiaji wa Tanzania PDPA 2022 (ridhaa, haki za mhusika, uhifadhi mdogo) na AML/CFT (uhifadhi wa miaka 5). Haidai cheti rasmi cha mamlaka."
                    else "Compliance Readiness: Implements consent notices, data minimization, 5-year AML retention holds, and DSR workflows aligned with Tanzania PDPA 2022 and BOT/FIU AML expectations (not a legal certification claim).",
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        item {
            Text(if (isSw) "Ombi la Mhusika wa Taarifa (Data Subject Request)" else "Submit Data Subject Request (PDPA)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DataSubjectRequestType.entries.forEach { t ->
                    FilterChip(
                        selected = dsrType == t,
                        onClick = { dsrType = t },
                        label = { Text(if (isSw) t.labelSw else t.labelEn, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )
                }
            }
        }
        item {
            OutlinedTextField(
                value = dsrSubject,
                onValueChange = { dsrSubject = it },
                label = { Text(if (isSw) "Jina la Mhusika" else "Data Subject Name*") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = dsrCaseId,
                    onValueChange = { dsrCaseId = it },
                    label = { Text("Case ID (Optional)") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = dsrDetail,
                    onValueChange = { dsrDetail = it },
                    label = { Text(if (isSw) "Maelezo" else "Request Detail") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
            }
        }
        item {
            Button(
                onClick = { onSubmitDsr(dsrCaseId, dsrSubject, dsrType, dsrDetail) },
                enabled = !trustState.isBusy && dsrSubject.isNotBlank(),
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("compliance_submit_dsr_btn")
            ) {
                Text(if (isSw) "Tekeleza Ombi la PDPA" else "Process DSR Workflow")
            }
        }

        item {
            Text(
                if (isSw) "Matukio ya Uzingatiaji (${trustState.complianceEvents.size})" else "Compliance & Retention Events",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }
        items(trustState.complianceEvents, key = { it.id }) { ev ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, posColors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(10.dp)) {
                    Text("${ev.eventType} • ${ev.status}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                    Text("${ev.subjectName.ifBlank { "Workspace" }} • Basis: ${ev.legalBasis}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                    if (ev.detail.isNotBlank()) Text(ev.detail, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
