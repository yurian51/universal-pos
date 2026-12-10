package space.altavox.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import space.altavox.domain.model.Business
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlatformAdminCopilotSection(
    isSw: Boolean,
    isBusy: Boolean,
    responseText: String,
    errorText: String?,
    onAskPrompt: (String) -> Unit
) {
    val posColors = LocalPosColors.current
    var question by remember { mutableStateOf("") }
    val presets = remember(isSw) {
        if (isSw) {
            listOf(
                "Tathmini hali ya wapangaji na ni nani anahitaji kuboreshwa kwenda ENTERPRISE",
                "Andika tangazo fupi kwa Kiswahili kuhusu matengenezo ya saa 22:00",
                "Ni biashara zipi bado hazijawasha HR, Mali za Kudumu au Bom?"
            )
        } else {
            listOf(
                "Summarize tenant tiers and recommend Enterprise ERP rollout candidates",
                "Draft a bilingual maintenance broadcast for TZ tenants at 22:00 EAT",
                "Which active tenants have not enabled HR Payroll, Assets, or Manufacturing?"
            )
        }
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    if (isSw) "Universal Command AI Copilot (Gemini)" else "Universal Command AI Copilot (Gemini)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                if (isSw) {
                    "Inasoma takwimu za wapangaji wa jukwaa pekee kupitia Firebase AI Logic."
                } else {
                    "Grounded in live cross-tenant registry & telemetry via Firebase AI Logic."
                },
                style = MaterialTheme.typography.bodySmall,
                color = posColors.mutedText
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                presets.forEachIndexed { idx, preset ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            question = preset
                            onAskPrompt(preset)
                        },
                        label = { Text(preset.take(42) + if (preset.length > 42) "…" else "") },
                        modifier = Modifier.testTag("admin_ai_preset_$idx")
                    )
                }
            }
            OutlinedTextField(
                value = question,
                onValueChange = { question = it },
                label = { Text(if (isSw) "Uliza AI Copilot..." else "Ask Universal Command AI...") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth().testTag("admin_ai_prompt_input")
            )
            Button(
                onClick = { onAskPrompt(question) },
                enabled = !isBusy && question.isNotBlank(),
                modifier = Modifier.fillMaxWidth().testTag("admin_ai_ask_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.padding(end = 8.dp))
                }
                Text(if (isBusy) (if (isSw) "Inachakata..." else "Analyzing...") else (if (isSw) "Uliza Gemini AI" else "Ask Gemini Copilot"))
            }
            if (!errorText.isNullOrBlank()) {
                Surface(shape = RoundedCornerShape(12.dp), color = posColors.dangerContainer, modifier = Modifier.fillMaxWidth()) {
                    Text(errorText, color = posColors.danger, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                }
            }
            if (responseText.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth().testTag("admin_ai_response_box")
                ) {
                    Text(responseText, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TenantEntitlementDialog(
    business: Business,
    isSw: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        subscriptionTier: String,
        isSuspended: Boolean,
        hr: Boolean,
        assets: Boolean,
        fleet: Boolean,
        projects: Boolean,
        quality: Boolean,
        bom: Boolean
    ) -> Unit
) {
    var tier by remember(business.id) { mutableStateOf(business.subscriptionTier.ifBlank { "STANDARD" }) }
    var suspended by remember(business.id) { mutableStateOf(business.isSuspended) }
    var hr by remember(business.id) { mutableStateOf(business.enableHrPayroll) }
    var assets by remember(business.id) { mutableStateOf(business.enableAssets) }
    var fleet by remember(business.id) { mutableStateOf(business.enableFleet) }
    var projects by remember(business.id) { mutableStateOf(business.enableProjects) }
    var quality by remember(business.id) { mutableStateOf(business.enableQuality) }
    var bom by remember(business.id) { mutableStateOf(business.enableManufacturingBom) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${business.name} · ${if (isSw) "Moduli & Mpango" else "Tier & Entitlements"}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (isSw) "Kiwango cha Usajili" else "Subscription Tier", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("FREE", "STANDARD", "ENTERPRISE").forEach { t ->
                        FilterChip(
                            selected = tier == t,
                            onClick = { tier = t },
                            label = { Text(t) },
                            modifier = Modifier.testTag("tenant_tier_chip_$t")
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isSw) "Simamisha Mpangaji (Suspended)" else "Suspend Workspace", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = suspended, onCheckedChange = { suspended = it })
                }
                EntitlementSwitch("HR & Tanzania Payroll", hr) { hr = it }
                EntitlementSwitch("Fixed Assets & Depreciation", assets) { assets = it }
                EntitlementSwitch("Fleet Management", fleet) { fleet = it }
                EntitlementSwitch("Projects & Costing", projects) { projects = it }
                EntitlementSwitch("Quality Control (QC)", quality) { quality = it }
                EntitlementSwitch("Manufacturing BOM & WIP", bom) { bom = it }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(tier, suspended, hr, assets, fleet, projects, quality, bom)
                    onDismiss()
                },
                modifier = Modifier.testTag("save_tenant_entitlements_button")
            ) { Text(if (isSw) "Hifadhi" else "Apply Changes") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (isSw) "Ghairi" else "Cancel") } }
    )
}

@Composable
private fun EntitlementSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
