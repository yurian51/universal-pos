package space.altavox.ui.screens.v4

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import space.altavox.data.enterprise.EnterpriseV4Repository
import space.altavox.data.local.AppDatabase
import space.altavox.domain.enterprise.v4.BusinessRulesEngine
import space.altavox.domain.enterprise.v4.FinancialPeriodStatus
import space.altavox.domain.enterprise.v4.RecordAndFeatureIntelligenceEngine
import space.altavox.domain.inventory.DataIntegrityEngine
import space.altavox.domain.model.PosPermission
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnterpriseControlV4Screen(
    state: PosUiState,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember(context.applicationContext) {
        EnterpriseV4Repository(AppDatabase.getInstance(context.applicationContext).enterpriseV4Dao())
    }
    val businessId = state.activeBusiness?.id.orEmpty()
    val branchId = state.activeBranch?.id.orEmpty()
    val currency = state.activeBusiness?.currency ?: "TZS"
    val isSw = state.language == "sw"
    val actorUid = state.userProfile?.userId.orEmpty()
    val actorName = state.activeMember?.displayName?.ifBlank { state.userProfile?.displayName.orEmpty() }.orEmpty().ifBlank { "Staff" }
    val canManageSettings = state.hasPermission(PosPermission.MANAGE_SETTINGS)
    val canManageFinance = canManageSettings || state.hasPermission(PosPermission.ACCESS_FINANCIALS)

    val rules by remember(businessId) { repository.observeRules(businessId) }.collectAsStateWithLifecycle(emptyList())
    val ruleLogs by remember(businessId) { repository.observeRuleLogs(businessId) }.collectAsStateWithLifecycle(emptyList())
    val periods by remember(businessId) { repository.observePeriods(businessId) }.collectAsStateWithLifecycle(emptyList())
    val recons by remember(businessId) { repository.observeReconciliationRuns(businessId) }.collectAsStateWithLifecycle(emptyList())
    val exceptions by remember(businessId) { repository.observeExceptions(businessId) }.collectAsStateWithLifecycle(emptyList())
    val approvals by remember(businessId) { repository.observeApprovals(businessId) }.collectAsStateWithLifecycle(emptyList())

    val conflicts = remember(rules) { BusinessRulesEngine.detectConflicts(rules) }
    val integrityReport = remember(state.products, state.sales, state.purchases, state.customers, state.suppliers, state.journalEntries) {
        DataIntegrityEngine.inspect(
            products = state.products,
            sales = state.sales,
            purchases = state.purchases,
            customers = state.customers,
            suppliers = state.suppliers,
            journals = state.journalEntries
        )
    }
    val featureSnapshot = remember(
        state.activeBusiness, state.products, state.sales, state.customers, state.expenses,
        rules, conflicts, exceptions, approvals, periods, integrityReport
    ) {
        RecordAndFeatureIntelligenceEngine.buildFeatureIntelligence(
            business = state.activeBusiness,
            products = state.products,
            sales = state.sales,
            customers = state.customers,
            expenses = state.expenses,
            activeRulesCount = rules.count { it.enabled },
            ruleConflictsCount = conflicts.size,
            openExceptionsCount = exceptions.count { it.status == "OPEN" || it.status == "ACKNOWLEDGED" || it.status == "RETRYING" },
            criticalExceptionsCount = exceptions.count { it.severity == "CRITICAL" && it.status != "RESOLVED" && it.status != "IGNORED" },
            pendingApprovalsCount = approvals.count { it.status == "PENDING" },
            lockedPeriodsCount = periods.count { FinancialPeriodStatus.fromStored(it.status).blocksPosting },
            integrityCriticalCount = integrityReport.criticalCount,
            integrityWarningCount = integrityReport.warningCount
        )
    }

    var activeTab by remember { mutableIntStateOf(0) }
    val tabs = if (isSw) {
        listOf("Sheria", "Funga & Recon", "Hitilafu", "Idhini", "Afya V4")
    } else {
        listOf("Rules", "Close & Recon", "Exceptions", "Approvals", "Health V4")
    }

    Column(modifier = Modifier.fillMaxSize().testTag("enterprise_control_v4_screen")) {
        SecondaryScrollableTabRow(selectedTabIndex = activeTab, edgePadding = 12.dp) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = activeTab == idx,
                    onClick = { activeTab = idx },
                    text = { Text(label, maxLines = 1) },
                    modifier = Modifier.testTag("v4_control_tab_$idx")
                )
            }
        }

        when (activeTab) {
            0 -> BusinessRulesV4Tab(
                rules = rules,
                logs = ruleLogs,
                conflicts = conflicts,
                isSw = isSw,
                canConfigure = canManageSettings,
                onCreateRule = { name, desc, scopeName, logicMode, cond, actionType, priority ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.saveRule(
                            businessId, name, desc, scopeName, logicMode, listOf(cond), actionType, priority, actorUid, actorName
                        )
                        withContext(Dispatchers.Main) {
                            res.onSuccess { onNotify(if (isSw) "Sheria imehifadhiwa." else "Rule saved.") }
                                .onFailure { onNotify(it.message ?: "Failed to save rule.") }
                        }
                    }
                },
                onToggleRule = { ruleId, enabled ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.toggleRule(businessId, ruleId, enabled)
                        withContext(Dispatchers.Main) {
                            res.onFailure { onNotify(it.message ?: "Failed to update rule.") }
                        }
                    }
                },
                onDryRunRule = { ruleId, field, value, ref ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.dryRunRule(businessId, ruleId, mapOf(field to value), ref, actorUid, actorName)
                        withContext(Dispatchers.Main) {
                            res.onSuccess { onNotify(it.summary) }
                                .onFailure { onNotify(it.message ?: "Dry-run failed.") }
                        }
                    }
                }
            )
            1 -> CloseAndReconV4Tab(
                periods = periods,
                reconciliations = recons,
                currency = currency,
                isSw = isSw,
                canManage = canManageFinance,
                onCreatePeriod = { key, type, startMs, endMs ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.createPeriod(businessId, key, type, startMs, endMs)
                        withContext(Dispatchers.Main) {
                            res.onSuccess { onNotify(if (isSw) "Kipindi kimeundwa." else "Period created.") }
                                .onFailure { onNotify(it.message ?: "Failed to create period.") }
                        }
                    }
                },
                onTransitionPeriod = { id, target, reason ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.transitionPeriod(businessId, id, target, actorUid, actorName, reason, hasReopenPermission = canManageSettings)
                        withContext(Dispatchers.Main) {
                            res.onSuccess { onNotify(if (isSw) "Hali imesasishwa: ${target.labelSw}" else "Period → ${target.labelEn}") }
                                .onFailure { onNotify(it.message ?: "Transition denied.") }
                        }
                    }
                },
                onRecordRecon = { periodId, channel, expectedMinor, actualMinor, evidence, note ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.recordReconciliationRun(
                            businessId, branchId, periodId, channel, expectedMinor, actualMinor, 1, evidence, note, actorUid, actorName
                        )
                        withContext(Dispatchers.Main) {
                            res.onSuccess { onNotify("Recon saved (${it.status}).") }
                                .onFailure { onNotify(it.message ?: "Failed to save recon.") }
                        }
                    }
                }
            )
            2 -> ExceptionsV4Tab(
                exceptions = exceptions,
                isSw = isSw,
                canManage = canManageFinance,
                onLogException = { module, sev, title, cause, retry ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.logException(businessId, branchId, module, sev, title, cause, retryEligible = retry)
                        withContext(Dispatchers.Main) {
                            res.onSuccess { onNotify(if (isSw) "Hitilafu imesajiliwa." else "Exception logged.") }
                                .onFailure { onNotify(it.message ?: "Failed to log exception.") }
                        }
                    }
                },
                onTransition = { id, target, note ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.transitionException(businessId, id, target, actorUid, actorName, note)
                        withContext(Dispatchers.Main) {
                            res.onSuccess { onNotify("Exception → ${target.labelEn}") }
                                .onFailure { onNotify(it.message ?: "Invalid transition.") }
                        }
                    }
                }
            )
            3 -> ApprovalsV4Tab(
                requests = approvals,
                members = state.members,
                actorUid = actorUid,
                currency = currency,
                isSw = isSw,
                canApprove = canManageFinance,
                onSubmitRequest = { type, title, desc, amt ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.submitApprovalRequest(
                            businessId, branchId, type, title, desc, amt, currency, actorUid, actorName
                        )
                        withContext(Dispatchers.Main) {
                            res.onSuccess { onNotify(if (isSw) "Ombi limetumwa (L${it.requiredLevels})." else "Submitted (${it.requiredLevels}-level approval).") }
                                .onFailure { onNotify(it.message ?: "Failed to submit request.") }
                        }
                    }
                },
                onDecision = { id, dec, reason, delUid, delName ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.processApprovalDecision(
                            businessId, id, dec, actorUid, actorName, canManageFinance, reason, delUid, delName
                        )
                        withContext(Dispatchers.Main) {
                            res.onSuccess { onNotify("Status → ${it.status}") }
                                .onFailure { onNotify(it.message ?: "Decision blocked.") }
                        }
                    }
                }
            )
            else -> FeatureHealthV4Tab(
                snapshot = featureSnapshot,
                products = state.products,
                customers = state.customers,
                sales = state.sales,
                purchases = state.purchases,
                stockMovements = state.stockMovements,
                currency = currency,
                isSw = isSw
            )
        }
    }
}

@Composable
internal fun V4StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    val posColors = LocalPosColors.current
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText, maxLines = 1)
            Text(value, style = MaterialTheme.typography.titleMedium, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun V4EmptyCard(title: String, subtitle: String) {
    val posColors = LocalPosColors.current
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
        }
    }
}
