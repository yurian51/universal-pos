package space.altavox.ui.screens.v4

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import space.altavox.data.local.BusinessRuleEntity
import space.altavox.data.local.RuleExecutionLogEntity
import space.altavox.domain.enterprise.v4.BusinessRulesEngine
import space.altavox.domain.enterprise.v4.RuleActionType
import space.altavox.domain.enterprise.v4.RuleCondition
import space.altavox.domain.enterprise.v4.RuleConflictWarning
import space.altavox.domain.enterprise.v4.RuleOperator
import space.altavox.domain.enterprise.v4.RuleScope
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@Composable
fun BusinessRulesV4Tab(
    rules: List<BusinessRuleEntity>,
    logs: List<RuleExecutionLogEntity>,
    conflicts: List<RuleConflictWarning>,
    isSw: Boolean,
    canConfigure: Boolean,
    onCreateRule: (name: String, desc: String, scope: String, logicMode: String, condition: RuleCondition, actionType: String, priority: Int) -> Unit,
    onToggleRule: (ruleId: String, enabled: Boolean) -> Unit,
    onDryRunRule: (ruleId: String, field: String, value: String, targetRef: String) -> Unit
) {
    val posColors = LocalPosColors.current
    var showCreate by remember { mutableStateOf(false) }
    var dryRunRule by remember { mutableStateOf<BusinessRuleEntity?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V4StatCard(if (isSw) "Sheria Hai" else "Active Rules", "${rules.count { it.enabled }}/${rules.size}", Modifier.weight(1f))
                V4StatCard(if (isSw) "Migongano" else "Conflicts", "${conflicts.size}", Modifier.weight(1f))
                V4StatCard(if (isSw) "Majaribio" else "Runs", "${logs.size}", Modifier.weight(1f))
            }
        }

        if (canConfigure) {
            item {
                Button(
                    onClick = { showCreate = true },
                    modifier = Modifier.fillMaxWidth().testTag("v4_create_rule_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (isSw) "Unda Sheria ya Biashara" else "Create Business Rule")
                }
            }
        }

        if (conflicts.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f))
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.Warning, contentDescription = "Rule conflict warning", tint = MaterialTheme.colorScheme.error)
                            Text(
                                if (isSw) "Mgongano wa Sheria Umegundulika" else "Rule Priority Conflict Detected",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        conflicts.take(3).forEach { c ->
                            Text("• ${c.ruleAName} vs ${c.ruleBName}: ${c.reason}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        if (rules.isEmpty()) {
            item {
                V4EmptyCard(
                    title = if (isSw) "Hakuna sheria bado" else "No custom business rules yet",
                    subtitle = if (isSw) {
                        "Unda sheria za masharti (mfano: punguzo > 15% lihitaji idhini) zenye majaribio ya dry-run bila scripts."
                    } else {
                        "Create structured condition/action rules (e.g., discount > 15% requires approval) with dry-run testing."
                    }
                )
            }
        } else {
            items(rules, key = { it.id }) { rule ->
                val conds = remember(rule.conditionsJson) { BusinessRulesEngine.decodeConditions(rule.conditionsJson) }
                Card(shape = RoundedCornerShape(12.dp)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(rule.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${rule.scope} • ${rule.logicMode} • P${rule.priority} • v${rule.version}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = posColors.mutedText
                                )
                            }
                            Switch(
                                checked = rule.enabled,
                                onCheckedChange = { if (canConfigure) onToggleRule(rule.id, it) },
                                enabled = canConfigure,
                                modifier = Modifier.testTag("v4_rule_switch_${rule.id}")
                            )
                        }
                        Text(
                            conds.joinToString(" ${rule.logicMode} ") { "${it.field} ${it.operator.symbol} ${it.value}" } +
                                " → ${rule.actionType}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = JetBrainsMonoFamily
                        )
                        if (rule.description.isNotBlank()) {
                            Text(rule.description, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                        }
                        OutlinedButton(
                            onClick = { dryRunRule = rule },
                            modifier = Modifier.testTag("v4_rule_dryrun_${rule.id}")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(if (isSw) "Jaribu (Dry-Run)" else "Dry-Run Test")
                        }
                    }
                }
            }
        }

        if (logs.isNotEmpty()) {
            item {
                Text(
                    if (isSw) "Historia ya Utekelezaji" else "Recent Rule Runs",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            items(logs.take(15), key = { it.id }) { log ->
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                ) {
                    Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "${log.ruleName} • ${if (log.matched) "MATCH" else "NO MATCH"} ${if (log.isDryRun) "(DRY)" else ""}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(log.summary, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                    }
                }
            }
        }
    }

    if (showCreate) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var scope by remember { mutableStateOf(RuleScope.SALE) }
        var logicMode by remember { mutableStateOf("ALL") }
        var field by remember { mutableStateOf("discountPct") }
        var operator by remember { mutableStateOf(RuleOperator.GT) }
        var value by remember { mutableStateOf("15") }
        var action by remember { mutableStateOf(RuleActionType.REQUIRE_APPROVAL) }
        var priorityText by remember { mutableStateOf("10") }

        Dialog(
            onDismissRequest = { showCreate = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                tonalElevation = 6.dp,
                modifier = Modifier.fillMaxWidth(0.92f).heightIn(max = 520.dp)
            ) {
                Column(
                    Modifier.padding(16.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        if (isSw) "Sheria Mpya ya Biashara" else "New Business Rule",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(if (isSw) "Jina la Sheria" else "Rule Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("v4_rule_name_input")
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text(if (isSw) "Maelezo (hiari)" else "Description (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RuleScope.entries.forEach { s ->
                            FilterChip(selected = scope == s, onClick = { scope = s }, label = { Text(if (isSw) s.labelSw else s.labelEn) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("ALL", "ANY").forEach { mode ->
                            FilterChip(selected = logicMode == mode, onClick = { logicMode = mode }, label = { Text(mode) })
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = field,
                            onValueChange = { field = it },
                            label = { Text(if (isSw) "Sehemu" else "Field") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = value,
                            onValueChange = { value = it },
                            label = { Text(if (isSw) "Thamani" else "Value") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RuleOperator.entries.forEach { op ->
                            FilterChip(selected = operator == op, onClick = { operator = op }, label = { Text(op.symbol) })
                        }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RuleActionType.entries.forEach { act ->
                            FilterChip(selected = action == act, onClick = { action = act }, label = { Text(if (isSw) act.labelSw else act.labelEn) })
                        }
                    }
                    OutlinedTextField(
                        value = priorityText,
                        onValueChange = { priorityText = it.filter(Char::isDigit) },
                        label = { Text(if (isSw) "Kipaumbele (1=juu)" else "Priority (1=highest)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showCreate = false }) { Text(if (isSw) "Ghairi" else "Cancel") }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                onCreateRule(
                                    name, desc, scope.name, logicMode,
                                    RuleCondition(field, operator, value),
                                    action.name,
                                    priorityText.toIntOrNull() ?: 50
                                )
                                showCreate = false
                            },
                            modifier = Modifier.testTag("v4_save_rule_button")
                        ) { Text(if (isSw) "Hifadhi" else "Save Rule") }
                    }
                }
            }
        }
    }

    dryRunRule?.let { target ->
        val firstCond = remember(target.conditionsJson) { BusinessRulesEngine.decodeConditions(target.conditionsJson).firstOrNull() }
        var sampleField by remember(target.id) { mutableStateOf(firstCond?.field ?: "discountPct") }
        var sampleVal by remember(target.id) { mutableStateOf(firstCond?.value ?: "20") }
        var ref by remember(target.id) { mutableStateOf("SIM-01") }

        Dialog(
            onDismissRequest = { dryRunRule = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                tonalElevation = 6.dp,
                modifier = Modifier.fillMaxWidth(0.9f)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Dry-Run: ${target.name}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = sampleField, onValueChange = { sampleField = it }, label = { Text("Fact Field") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = sampleVal, onValueChange = { sampleVal = it }, label = { Text("Sample Value") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = ref, onValueChange = { ref = it }, label = { Text("Reference") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { dryRunRule = null }) { Text(if (isSw) "Funga" else "Close") }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = {
                            onDryRunRule(target.id, sampleField, sampleVal, ref)
                            dryRunRule = null
                        }) { Text(if (isSw) "Endesha Jaribio" else "Run Test") }
                    }
                }
            }
        }
    }
}
