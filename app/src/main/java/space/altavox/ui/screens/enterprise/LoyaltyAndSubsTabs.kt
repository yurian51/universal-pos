package space.altavox.ui.screens.enterprise

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Redeem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.altavox.data.local.CustomerSubscriptionEntity
import space.altavox.data.local.LoyaltyAccountEntity
import space.altavox.data.local.LoyaltyCouponEntity
import space.altavox.data.local.SubscriptionPlanEntity
import space.altavox.domain.enterprise.LoyaltyRewardsEngine
import space.altavox.domain.enterprise.SubscriptionBillingEngine
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.Customer
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LoyaltyRewardsTab(
    accounts: List<LoyaltyAccountEntity>,
    coupons: List<LoyaltyCouponEntity>,
    customers: List<Customer>,
    currency: String,
    isSw: Boolean,
    canManage: Boolean,
    onAwardPoints: (customerId: String, customerName: String, spendMinor: Long, reference: String) -> Unit,
    onRedeemPoints: (customerId: String, points: Long, reason: String) -> Unit,
    onCreateCoupon: (kind: String, discountMinor: Long, minSpendMinor: Long, maxUses: Int, validDays: Int) -> Unit
) {
    val posColors = LocalPosColors.current
    val liabilityMinor = remember(accounts) { LoyaltyRewardsEngine.computeLiabilityMinor(accounts) }
    val totalPoints = remember(accounts) { accounts.sumOf { it.pointsBalance } }
    var showAwardDialog by remember { mutableStateOf(false) }
    var showCouponDialog by remember { mutableStateOf(false) }
    var redeemTarget by remember { mutableStateOf<LoyaltyAccountEntity?>(null) }

    Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EnterpriseStatCard(
                label = if (isSw) "Jumla ya Pointi" else "Active Points",
                value = "$totalPoints pts",
                modifier = Modifier.weight(1f)
            )
            EnterpriseStatCard(
                label = if (isSw) "Deni la Loyalty" else "Points Liability",
                value = MoneyFormatter.format(liabilityMinor, currency),
                modifier = Modifier.weight(1f)
            )
        }
        if (canManage) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { showAwardDialog = true },
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("loyalty_award_points_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(if (isSw) "Weka Pointi" else "Award Points")
                }
                OutlinedButton(
                    onClick = { showCouponDialog = true },
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("loyalty_create_coupon_btn")
                ) {
                    Icon(Icons.Filled.ConfirmationNumber, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(if (isSw) "Kuponi Mpya" else "New Coupon")
                }
            }
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (accounts.isEmpty() && coupons.isEmpty()) {
                item {
                    EnterpriseEmptyCard(
                        title = if (isSw) "Hakuna akaunti za loyalty bado" else "No loyalty accounts yet",
                        subtitle = if (isSw) "Weka pointi kwa mauzo halisi ya mteja au unda kuponi/gift card." else "Award points from real customer purchases or issue coupons/gift cards."
                    )
                }
            }
            if (accounts.isNotEmpty()) {
                item {
                    Text(
                        if (isSw) "Akaunti za Wateja (${accounts.size})" else "Member Accounts (${accounts.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(accounts, key = { it.accountKey }) { acct ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(acct.customerName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                        Text(
                                            acct.tier,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    "${acct.pointsBalance} pts • ${MoneyFormatter.format(acct.pointsBalance * acct.minorValuePerPoint, currency)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = posColors.success
                                )
                            }
                            if (canManage && acct.pointsBalance > 0L) {
                                TextButton(
                                    onClick = { redeemTarget = acct },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.Redeem, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isSw) "Tumia" else "Redeem")
                                }
                            }
                        }
                    }
                }
            }
            if (coupons.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (isSw) "Kuponi & Gift Cards (${coupons.size})" else "Coupons & Gift Cards (${coupons.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(coupons, key = { it.id }) { cpn ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(cpn.code, style = MaterialTheme.typography.titleSmall, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold)
                                Text(
                                    "${cpn.kind} • ${MoneyFormatter.format(cpn.discountMinor, currency)} • ${cpn.usedCount}/${cpn.maxUses}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText
                                )
                            }
                            Icon(
                                Icons.Filled.CardGiftcard,
                                contentDescription = null,
                                tint = if (cpn.isActive) posColors.success else posColors.mutedText
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAwardDialog) {
        var customerName by remember { mutableStateOf(customers.firstOrNull()?.name.orEmpty()) }
        var spendText by remember { mutableStateOf("") }
        var refText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAwardDialog = false },
            title = { Text(if (isSw) "Weka Pointi kwa Ununuzi" else "Award Purchase Points") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = customerName,
                        onValueChange = { customerName = it },
                        label = { Text(if (isSw) "Jina la Mteja" else "Customer Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = spendText,
                        onValueChange = { spendText = it.filter(Char::isDigit) },
                        label = { Text(if (isSw) "Kiasi cha Ununuzi ($currency)" else "Purchase Amount ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = refText,
                        onValueChange = { refText = it },
                        label = { Text(if (isSw) "Namba ya Risiti / Rejea" else "Receipt / Reference ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = customerName.isNotBlank() && (spendText.toLongOrNull() ?: 0L) > 0L,
                    onClick = {
                        val matched = customers.firstOrNull { it.name.equals(customerName.trim(), true) }
                        onAwardPoints(
                            matched?.id ?: customerName.trim().lowercase(Locale.US).replace(" ", "_"),
                            customerName.trim(),
                            spendText.toLongOrNull() ?: 0L,
                            refText.trim()
                        )
                        showAwardDialog = false
                    }
                ) { Text(if (isSw) "Hifadhi" else "Award") }
            },
            dismissButton = { TextButton(onClick = { showAwardDialog = false }) { Text(if (isSw) "Ghairi" else "Cancel") } }
        )
    }

    if (showCouponDialog) {
        var kind by remember { mutableStateOf("COUPON") }
        var discountText by remember { mutableStateOf("5000") }
        var minSpendText by remember { mutableStateOf("20000") }
        var maxUsesText by remember { mutableStateOf("1") }
        AlertDialog(
            onDismissRequest = { showCouponDialog = false },
            title = { Text(if (isSw) "Unda Kuponi / Gift Card" else "Issue Coupon / Gift Card") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("COUPON", "GIFT_CARD", "VOUCHER").forEach { k ->
                            FilterChip(
                                selected = kind == k,
                                onClick = { kind = k },
                                label = { Text(k.replace('_', ' '), style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }
                    }
                    OutlinedTextField(
                        value = discountText,
                        onValueChange = { discountText = it.filter(Char::isDigit) },
                        label = { Text(if (isSw) "Thamani ya Punguzo ($currency)" else "Discount Value ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = minSpendText,
                        onValueChange = { minSpendText = it.filter(Char::isDigit) },
                        label = { Text(if (isSw) "Kiwango cha Chini ($currency)" else "Min Spend ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = maxUsesText,
                        onValueChange = { maxUsesText = it.filter(Char::isDigit) },
                        label = { Text(if (isSw) "Idadi ya Matumizi" else "Max Uses") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = (discountText.toLongOrNull() ?: 0L) > 0L,
                    onClick = {
                        onCreateCoupon(
                            kind,
                            discountText.toLongOrNull() ?: 0L,
                            minSpendText.toLongOrNull() ?: 0L,
                            maxUsesText.toIntOrNull() ?: 1,
                            30
                        )
                        showCouponDialog = false
                    }
                ) { Text(if (isSw) "Unda" else "Issue") }
            },
            dismissButton = { TextButton(onClick = { showCouponDialog = false }) { Text(if (isSw) "Ghairi" else "Cancel") } }
        )
    }

    redeemTarget?.let { acct ->
        var ptsText by remember { mutableStateOf("") }
        var reason by remember { mutableStateOf("POS checkout discount") }
        AlertDialog(
            onDismissRequest = { redeemTarget = null },
            title = { Text(if (isSw) "Tumia Pointi — ${acct.customerName}" else "Redeem — ${acct.customerName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Available: ${acct.pointsBalance} pts", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = ptsText,
                        onValueChange = { ptsText = it.filter(Char::isDigit) },
                        label = { Text(if (isSw) "Pointi za Kutumia" else "Points to Redeem") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text(if (isSw) "Sababu" else "Reason") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                val qty = ptsText.toLongOrNull() ?: 0L
                Button(
                    enabled = qty in 1..acct.pointsBalance,
                    onClick = {
                        onRedeemPoints(acct.customerId, qty, reason)
                        redeemTarget = null
                    }
                ) { Text(if (isSw) "Thibitisha" else "Redeem") }
            },
            dismissButton = { TextButton(onClick = { redeemTarget = null }) { Text(if (isSw) "Ghairi" else "Cancel") } }
        )
    }
}

@Composable
fun SubscriptionsTab(
    plans: List<SubscriptionPlanEntity>,
    subscriptions: List<CustomerSubscriptionEntity>,
    customers: List<Customer>,
    currency: String,
    isSw: Boolean,
    canManage: Boolean,
    onCreatePlan: (name: String, cycle: String, priceMinor: Long, trialDays: Int) -> Unit,
    onEnroll: (customerId: String, customerName: String, plan: SubscriptionPlanEntity) -> Unit,
    onRecordRetry: (subscriptionId: String) -> Unit,
    onCancel: (subscriptionId: String, reason: String) -> Unit
) {
    val posColors = LocalPosColors.current
    val mrrMinor = remember(subscriptions) { SubscriptionBillingEngine.computeMrrMinor(subscriptions) }
    val activeCount = remember(subscriptions) { subscriptions.count { it.status == "ACTIVE" || it.status == "TRIAL" } }
    var showPlanDialog by remember { mutableStateOf(false) }
    var enrollPlan by remember { mutableStateOf<SubscriptionPlanEntity?>(null) }
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.US) }

    Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EnterpriseStatCard(
                label = "MRR (Active)",
                value = MoneyFormatter.format(mrrMinor, currency),
                modifier = Modifier.weight(1f)
            )
            EnterpriseStatCard(
                label = if (isSw) "Usajili Hai" else "Active / Trial",
                value = "$activeCount",
                modifier = Modifier.weight(1f)
            )
        }
        if (canManage) {
            Button(
                onClick = { showPlanDialog = true },
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("subs_create_plan_btn")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(if (isSw) "Unda Mpango wa Malipo ya Mara kwa Mara" else "Create Subscription Plan")
            }
        }
        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (plans.isEmpty() && subscriptions.isEmpty()) {
                item {
                    EnterpriseEmptyCard(
                        title = if (isSw) "Hakuna mipango ya usajili bado" else "No subscription plans yet",
                        subtitle = if (isSw) "Unda vifurushi vya kila mwezi au mwaka vyenye trial na proration." else "Create monthly or annual recurring plans with trials and proration."
                    )
                }
            }
            if (plans.isNotEmpty()) {
                item { Text(if (isSw) "Mipango (${plans.size})" else "Plans (${plans.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
                items(plans, key = { it.id }) { plan ->
                    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(plan.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${MoneyFormatter.format(plan.priceMinor, plan.currency)} / ${plan.billingCycle}${if (plan.trialDays > 0) " • ${plan.trialDays}d trial" else ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = posColors.mutedText
                                )
                            }
                            if (canManage) {
                                OutlinedButton(onClick = { enrollPlan = plan }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                    Text(if (isSw) "Sajili" else "Enroll")
                                }
                            }
                        }
                    }
                }
            }
            if (subscriptions.isNotEmpty()) {
                item { Text(if (isSw) "Wateja Waliosajiliwa (${subscriptions.size})" else "Subscriptions (${subscriptions.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
                items(subscriptions, key = { it.id }) { sub ->
                    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(sub.customerName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(sub.status, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = if (sub.status == "PAST_DUE" || sub.status == "CANCELLED") posColors.danger else posColors.success)
                            }
                            Text(
                                "${sub.planName} • ${MoneyFormatter.format(sub.priceMinor, currency)} • Next: ${dateFmt.format(Date(sub.nextBillingEpochMs))}",
                                style = MaterialTheme.typography.bodySmall,
                                color = posColors.mutedText
                            )
                            if (canManage && sub.status != "CANCELLED") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = { onRecordRetry(sub.id) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                        Text(if (isSw) "Malipo Yamekwama" else "Log Failed Pay")
                                    }
                                    TextButton(onClick = { onCancel(sub.id, "Cancelled in Enterprise Ops") }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                        Text(if (isSw) "Sitisha" else "Cancel", color = posColors.danger)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPlanDialog) {
        var name by remember { mutableStateOf("") }
        var cycle by remember { mutableStateOf("MONTHLY") }
        var priceText by remember { mutableStateOf("") }
        var trialText by remember { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = { showPlanDialog = false },
            title = { Text(if (isSw) "Mpango Mpya" else "New Subscription Plan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(if (isSw) "Jina la Mpango" else "Plan Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("MONTHLY", "ANNUAL").forEach { c ->
                            FilterChip(selected = cycle == c, onClick = { cycle = c }, label = { Text(c) }, modifier = Modifier.minimumInteractiveComponentSize())
                        }
                    }
                    OutlinedTextField(value = priceText, onValueChange = { priceText = it.filter(Char::isDigit) }, label = { Text(if (isSw) "Bei ($currency)" else "Price ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = trialText, onValueChange = { trialText = it.filter(Char::isDigit) }, label = { Text(if (isSw) "Siku za Trial" else "Trial Days") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = name.trim().length >= 2 && (priceText.toLongOrNull() ?: 0L) > 0L,
                    onClick = {
                        onCreatePlan(name, cycle, priceText.toLongOrNull() ?: 0L, trialText.toIntOrNull() ?: 0)
                        showPlanDialog = false
                    }
                ) { Text(if (isSw) "Hifadhi" else "Save") }
            },
            dismissButton = { TextButton(onClick = { showPlanDialog = false }) { Text(if (isSw) "Ghairi" else "Cancel") } }
        )
    }

    enrollPlan?.let { plan ->
        var custName by remember { mutableStateOf(customers.firstOrNull()?.name.orEmpty()) }
        AlertDialog(
            onDismissRequest = { enrollPlan = null },
            title = { Text(if (isSw) "Sajili Mteja — ${plan.name}" else "Enroll in ${plan.name}") },
            text = {
                OutlinedTextField(value = custName, onValueChange = { custName = it }, label = { Text(if (isSw) "Jina la Mteja" else "Customer Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                Button(
                    enabled = custName.isNotBlank(),
                    onClick = {
                        val matched = customers.firstOrNull { it.name.equals(custName.trim(), true) }
                        onEnroll(matched?.id.orEmpty(), custName.trim(), plan)
                        enrollPlan = null
                    }
                ) { Text(if (isSw) "Sajili" else "Enroll") }
            },
            dismissButton = { TextButton(onClick = { enrollPlan = null }) { Text(if (isSw) "Ghairi" else "Cancel") } }
        )
    }
}
