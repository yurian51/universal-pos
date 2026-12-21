package space.altavox.ui.screens.enterprise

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
import space.altavox.data.enterprise.EnterpriseV3Repository
import space.altavox.data.local.AppDatabase
import space.altavox.domain.model.PosPermission
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnterpriseOpsHubScreen(
    state: PosUiState,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember(context.applicationContext) {
        EnterpriseV3Repository(AppDatabase.getInstance(context.applicationContext).enterpriseV3Dao())
    }
    val businessId = state.activeBusiness?.id.orEmpty()
    val branchId = state.activeBranch?.id.orEmpty()
    val currency = state.activeBusiness?.currency ?: "TZS"
    val isSw = state.language == "sw"
    val actorUid = state.userProfile?.userId.orEmpty()
    val actorName = state.activeMember?.displayName?.ifBlank { state.userProfile?.displayName.orEmpty() }.orEmpty().ifBlank { "Staff" }
    val canManageLoyaltySubs = state.hasPermission(PosPermission.MANAGE_SETTINGS) || state.hasPermission(PosPermission.CREATE_SALES)
    val canManageRiskCash = state.hasPermission(PosPermission.MANAGE_SETTINGS) || state.hasPermission(PosPermission.ACCESS_FINANCIALS)

    val loyaltyAccounts by remember(businessId) { repository.observeLoyaltyAccounts(businessId) }.collectAsStateWithLifecycle(emptyList())
    val coupons by remember(businessId) { repository.observeCoupons(businessId) }.collectAsStateWithLifecycle(emptyList())
    val plans by remember(businessId) { repository.observeSubscriptionPlans(businessId) }.collectAsStateWithLifecycle(emptyList())
    val subscriptions by remember(businessId) { repository.observeCustomerSubscriptions(businessId) }.collectAsStateWithLifecycle(emptyList())
    val riskCases by remember(businessId) { repository.observeRiskCases(businessId) }.collectAsStateWithLifecycle(emptyList())
    val cashCounts by remember(businessId) { repository.observeCashCounts(businessId) }.collectAsStateWithLifecycle(emptyList())

    var activeTab by remember { mutableIntStateOf(0) }
    val tabs = if (isSw) {
        listOf("Loyalty 2.0", "Usajili", "Uchunguzi", "Hesabu Fedha")
    } else {
        listOf("Loyalty 2.0", "Subscriptions", "Risk Cases", "Cash Counts")
    }

    Column(modifier = Modifier.fillMaxSize().testTag("enterprise_ops_hub_screen")) {
        SecondaryScrollableTabRow(selectedTabIndex = activeTab, edgePadding = 12.dp) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = activeTab == idx,
                    onClick = { activeTab = idx },
                    text = { Text(label, maxLines = 1) },
                    modifier = Modifier.testTag("enterprise_ops_tab_$idx")
                )
            }
        }

        when (activeTab) {
            0 -> LoyaltyRewardsTab(
                accounts = loyaltyAccounts,
                coupons = coupons,
                customers = state.customers,
                currency = currency,
                isSw = isSw,
                canManage = canManageLoyaltySubs,
                onAwardPoints = { custId, custName, spendMinor, ref ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.awardPointsForPurchase(
                            businessId, custId, custName, spendMinor, ref, actorUid, actorName
                        )
                        withContext(Dispatchers.Main) {
                            res.onSuccess { onNotify(if (isSw) "+${it.pointsDelta} pointi zimeongezwa." else "Awarded +${it.pointsDelta} pts.") }
                                .onFailure { onNotify(it.message ?: "Failed to award points.") }
                        }
                    }
                },
                onRedeemPoints = { custId, pts, reason ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.redeemPoints(businessId, custId, pts, reason, "", actorUid, actorName)
                        withContext(Dispatchers.Main) {
                            res.onSuccess { onNotify(if (isSw) "Pointi zimetumika." else "Redeemed $pts pts.") }
                                .onFailure { onNotify(it.message ?: "Failed to redeem.") }
                        }
                    }
                },
                onCreateCoupon = { kind, discount, minSpend, maxUses, days ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.createCoupon(businessId, kind, discount, minSpend, maxUses, days, "", actorUid)
                        withContext(Dispatchers.Main) {
                            res.onSuccess { onNotify("Issued ${it.code}") }
                                .onFailure { onNotify(it.message ?: "Failed to issue coupon.") }
                        }
                    }
                }
            )
            1 -> SubscriptionsTab(
                plans = plans,
                subscriptions = subscriptions,
                customers = state.customers,
                currency = currency,
                isSw = isSw,
                canManage = canManageLoyaltySubs,
                onCreatePlan = { name, cycle, price, trialDays ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.createSubscriptionPlan(businessId, name, cycle, price, trialDays, currency)
                        withContext(Dispatchers.Main) {
                            res.onSuccess { onNotify(if (isSw) "Mpango umehifadhiwa." else "Plan created.") }
                                .onFailure { onNotify(it.message ?: "Failed to create plan.") }
                        }
                    }
                },
                onEnroll = { custId, custName, plan ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.enrollCustomer(businessId, custId, custName, plan)
                        withContext(Dispatchers.Main) {
                            res.onSuccess { onNotify(if (isSw) "Mteja amesajiliwa." else "Enrolled ${it.customerName}.") }
                                .onFailure { onNotify(it.message ?: "Failed to enroll.") }
                        }
                    }
                },
                onRecordRetry = { subId ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.recordSubscriptionPaymentFailure(businessId, subId)
                        withContext(Dispatchers.Main) {
                            res.onSuccess { onNotify(if (isSw) "Imesogezwa kwenye jaribio la #${it.retryCount}." else "Scheduled retry #${it.retryCount}.") }
                                .onFailure { onNotify(it.message ?: "Failed to log retry.") }
                        }
                    }
                },
                onCancel = { subId, reason ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.cancelSubscription(businessId, subId, reason)
                        withContext(Dispatchers.Main) {
                            res.onSuccess { onNotify(if (isSw) "Usajili umesitishwa." else "Subscription cancelled.") }
                                .onFailure { onNotify(it.message ?: "Failed to cancel.") }
                        }
                    }
                }
            )
            2 -> RiskCasesTab(
                cases = riskCases,
                isSw = isSw,
                canManage = canManageRiskCash,
                onOpenCase = { title, cat, sev, evidence, action ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.openRiskCase(businessId, branchId, title, cat, sev, evidence, action, createdByName = actorName)
                        withContext(Dispatchers.Main) {
                            res.onSuccess { onNotify(if (isSw) "Kesi imefunguliwa." else "Risk case opened.") }
                                .onFailure { onNotify(it.message ?: "Failed to open case.") }
                        }
                    }
                },
                onTransitionCase = { id, next, reviewer, note ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.transitionRiskCase(businessId, id, next, actorUid, reviewer, note)
                        withContext(Dispatchers.Main) {
                            res.onSuccess { onNotify(if (isSw) "Hali ya kesi imesasishwa." else "Case moved to ${next.labelEn}.") }
                                .onFailure { onNotify(it.message ?: "Invalid transition.") }
                        }
                    }
                }
            )
            else -> CashCountsTab(
                counts = cashCounts,
                currency = currency,
                isSw = isSw,
                canApprove = canManageRiskCash,
                onSaveCount = { drawer, type, map, expected, note ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.saveCashCount(businessId, branchId, drawer, type, currency, map, expected, actorUid, actorName, note)
                        withContext(Dispatchers.Main) {
                            res.onSuccess { onNotify(if (isSw) "Hesabu imehifadhiwa (${it.approvalStatus})." else "Saved (${it.approvalStatus}).") }
                                .onFailure { onNotify(it.message ?: "Failed to save count.") }
                        }
                    }
                },
                onReviewCount = { id, approve, note ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.reviewCashCount(businessId, id, approve, actorName, note)
                        withContext(Dispatchers.Main) {
                            res.onSuccess { onNotify(if (approve) "Count approved." else "Count flagged.") }
                                .onFailure { onNotify(it.message ?: "Failed to review.") }
                        }
                    }
                }
            )
        }
    }
}

@Composable
internal fun EnterpriseStatCard(label: String, value: String, modifier: Modifier = Modifier) {
    val posColors = LocalPosColors.current
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
            Text(value, style = MaterialTheme.typography.titleMedium, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun EnterpriseEmptyCard(title: String, subtitle: String) {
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
