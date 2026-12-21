package space.altavox.ui.screens.v4p1

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import space.altavox.domain.ai.AiOrchestrator
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.PosPermission
import space.altavox.domain.v2.AiClaimBasis
import space.altavox.domain.v2.AiGovernanceAndBriefingEngine
import space.altavox.domain.v2.CommerceMarketplaceEngine
import space.altavox.domain.v2.CustomerProfitAndChurnEngine
import space.altavox.domain.v2.DeveloperEcosystemEngine
import space.altavox.domain.v2.FinanceIntelligenceV2Engine
import space.altavox.domain.v2.PrintJobCostInput
import space.altavox.domain.v2.ProcurementIntelligenceEngine
import space.altavox.domain.v2.ShieldRiskAndDeviceEngine
import space.altavox.domain.v2.StationeryJobQueueEngine
import space.altavox.domain.v2.ThreeWayMatchLine
import space.altavox.domain.whatsapp.WaCatalogItemSnapshot
import space.altavox.ui.PosUiState
import space.altavox.ui.screens.whatsapp.WhatsAppEnterpriseHubPanel
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

private enum class Pos2Section(val labelEn: String, val labelSw: String) {
    AI_BRAIN("AI Brain", "Akili AI"),
    SHIELD("Shield 2.0", "Ulinzi 2.0"),
    FINANCE("Finance v2", "Fedha v2"),
    CUSTOMERS("Customers", "Wateja"),
    PROCUREMENT("3-Way Match", "Manunuzi"),
    MARKETPLACE("B2B Comm.", "Soko B2B"),
    STATIONERY("Print Queue", "Uchapaji"),
    DEV_API("Dev API", "API/Dev"),
    WHATSAPP_API("WhatsApp API", "WhatsApp API")
}

/**
 * Universal POS 2.0 live workbench inside EnterpriseV4StudioScreen (Tab 7).
 * Computes strictly from persisted PosUiState records; zero fabricated data or fake external calls.
 */
@Composable
fun UniversalPos2Tab(
    state: PosUiState,
    onNotify: (String) -> Unit
) {
    val posColors = LocalPosColors.current
    val scope = rememberCoroutineScope()
    val isSw = state.language == "sw"
    val biz = state.activeBusiness
    val bizId = biz?.id.orEmpty()
    val currency = biz?.currency?.ifBlank { "TZS" } ?: "TZS"
    val grantedPerms = remember(state.activeMember) {
        PosPermission.entries.filter { state.hasPermission(it) }.toSet()
    }
    val isOwnerOrAdmin = state.activeMember?.role in setOf("BUSINESS_OWNER", "ORGANIZATION_OWNER", "ADMIN")

    var activeSection by remember { mutableStateOf(Pos2Section.AI_BRAIN) }
    var aiSummaryResult by remember { mutableStateOf("") }
    var aiRunning by remember { mutableStateOf(false) }

    val briefing = remember(bizId, state.sales, state.expenses, state.products, state.customers, state.suppliers, state.purchases, state.branches, grantedPerms, isOwnerOrAdmin) {
        if (bizId.isBlank()) null else AiGovernanceAndBriefingEngine.buildScopedBriefing(
            activeBusinessId = bizId,
            currency = currency,
            grantedPermissions = grantedPerms,
            isOwnerOrAdmin = isOwnerOrAdmin,
            sales = state.sales,
            expenses = state.expenses,
            products = state.products,
            customers = state.customers,
            suppliers = state.suppliers,
            purchases = state.purchases,
            branches = state.branches
        )
    }

    val shieldAssessment = remember(bizId, state.sales, state.refunds) {
        if (bizId.isBlank()) null else ShieldRiskAndDeviceEngine.assessStaffAndTransactionRisk(
            businessId = bizId,
            sales = state.sales,
            refunds = state.refunds
        )
    }

    Column(modifier = Modifier.fillMaxSize().testTag("universal_pos_2_tab")) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Pos2Section.entries.forEach { sec ->
                FilterChip(
                    selected = activeSection == sec,
                    onClick = { activeSection = sec },
                    label = { Text(if (isSw) sec.labelSw else sec.labelEn, maxLines = 1) },
                    modifier = Modifier.testTag("pos2_chip_${sec.name.lowercase()}")
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                if (bizId.isBlank()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = if (isSw) "Chagua au unda biashara ili kuona takwimu za Universal POS 2.0." else "Select or create an active business to view Universal POS 2.0 intelligence.",
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else {
                    when (activeSection) {
                        Pos2Section.AI_BRAIN -> AiBrainCard(
                            briefing = briefing,
                            isSw = isSw,
                            aiRunning = aiRunning,
                            aiSummaryResult = aiSummaryResult,
                            onAskExecutiveBrief = {
                                val ctx = briefing?.groundedContextForAi ?: return@AiBrainCard
                                aiRunning = true
                                scope.launch {
                                    val res = AiOrchestrator().generateExecutiveBrief(ctx, state.language)
                                    aiRunning = false
                                    aiSummaryResult = res.fold(
                                        onSuccess = { "${it.answer}\n\n${it.calculationNote}" },
                                        onFailure = { AiOrchestrator.toFriendlyUserNotice(it, state.language) }
                                    )
                                }
                            }
                        )
                        Pos2Section.SHIELD -> Shield2Card(shieldAssessment, isSw)
                        Pos2Section.FINANCE -> FinanceV2Card(state, currency, isSw)
                        Pos2Section.CUSTOMERS -> CustomerProfitCard(bizId, state, currency, isSw)
                        Pos2Section.PROCUREMENT -> Procurement3WayCard(currency, isSw)
                        Pos2Section.MARKETPLACE -> MarketplaceCommissionCard(currency, isSw)
                        Pos2Section.STATIONERY -> StationeryPrintQueueCard(bizId, currency, isSw)
                        Pos2Section.DEV_API -> DevApiKeyPreviewCard(bizId, isSw, onNotify)
                        Pos2Section.WHATSAPP_API -> WhatsAppEnterpriseHubPanel(
                            businessId = bizId,
                            businessName = biz?.name.orEmpty(),
                            currency = currency,
                            isSw = isSw,
                            onNotify = onNotify,
                            catalog = state.products
                                .filter { it.businessId == bizId && it.isActive }
                                .map {
                                    WaCatalogItemSnapshot(
                                        productId = it.id,
                                        tenantId = it.businessId,
                                        name = it.name,
                                        sku = it.sku,
                                        unitPriceMinor = it.sellingPriceMinor,
                                        availableStock = it.stockQty.toDouble(),
                                        currency = currency
                                    )
                                }
                        )
                    }
                }
            }
            item {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = if (isSw) {
                        "Kumbuka: Universal POS 2.0 inahesabu kutokana na rekodi halisi za kifaa hiki pekee. Huduma za nje (malipo live, VFD, UpesiSMS, API portal) zinahitaji usajili rasmi."
                    } else {
                        "Note: Universal POS 2.0 computes strictly from persisted tenant records. External gateways (live payments, VFD, UpesiSMS, public API portal) require formal provisioning."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = posColors.mutedText
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun AiBrainCard(
    briefing: space.altavox.domain.v2.AiScopedBriefing?,
    isSw: Boolean,
    aiRunning: Boolean,
    aiSummaryResult: String,
    onAskExecutiveBrief: () -> Unit
) {
    val posColors = LocalPosColors.current
    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    if (isSw) "AI Business Brain (Imedhibitiwa na Ruhusa)" else "AI Business Brain (Permission-Scoped)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            if (briefing != null) {
                if (briefing.redactedSections.isNotEmpty()) {
                    Text(
                        (if (isSw) "Sehemu zilizofichwa kwa cheo chako: " else "Redacted for your role: ") + briefing.redactedSections.joinToString(", "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                briefing.citations.forEach { c ->
                    val tag = when (c.basis) {
                        AiClaimBasis.ACTUAL_FACT -> if (isSw) "HALISI" else "FACT"
                        AiClaimBasis.STATISTICAL_FORECAST -> if (isSw) "UTABIRI" else "FORECAST"
                        AiClaimBasis.INSUFFICIENT_DATA -> if (isSw) "DATA CHACHE" else "LOW DATA"
                    }
                    Surface(shape = RoundedCornerShape(8.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(c.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                Text(tag, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            Text(c.valueFormatted, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(c.calculationNote, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                        }
                    }
                }
                briefing.uncertainties.forEach { u ->
                    Text("• ${if (isSw) u.messageSw else u.messageEn}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                Button(
                    onClick = onAskExecutiveBrief,
                    enabled = !aiRunning,
                    modifier = Modifier.fillMaxWidth().testTag("pos2_ai_brief_button")
                ) {
                    Text(if (aiRunning) (if (isSw) "Inachambua…" else "Analyzing…") else (if (isSw) "Uliza Muhtasari wa Gemini AI" else "Generate Gemini Executive Brief"))
                }
                if (aiSummaryResult.isNotBlank()) {
                    Text(aiSummaryResult, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun Shield2Card(assessment: space.altavox.domain.v2.ShieldRiskAssessment?, isSw: Boolean) {
    val posColors = LocalPosColors.current
    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(if (isSw) "Universal Shield 2.0" else "Universal Shield 2.0 Risk Monitor", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            if (assessment != null) {
                Text(
                    text = "${if (isSw) "Alama ya Hatari" else "Risk Score"}: ${assessment.score0To100}/100 • ${assessment.level.name}",
                    fontFamily = JetBrainsMonoFamily,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${if (isSw) "Uhakika" else "Confidence"}: ${assessment.confidence.name} • ${if (isSw) "Haizuii wateja kiotomatiki" else "Auto-block disabled"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = posColors.mutedText
                )
                if (assessment.signals.isEmpty()) {
                    Text(if (isSw) "Hakuna ishara za hatari zilizogunduliwa kwenye rekodi za sasa." else "No anomaly signals triggered in persisted records.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    assessment.signals.forEach { s ->
                        Surface(shape = RoundedCornerShape(8.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp)) {
                                Text("${s.code} (+${s.weightPoints})", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Text(s.summary, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FinanceV2Card(state: PosUiState, currency: String, isSw: Boolean) {
    val leakage = remember(state.sales, state.refunds) {
        val disc = state.sales.filter { it.status == "COMPLETED" || it.status == "PARTIALLY_REFUNDED" }.sumOf { it.discountMinor.coerceAtLeast(0L) }
        val voids = state.sales.filter { it.status == "VOIDED" || it.status == "CANCELLED" }.sumOf { it.totalMinor.coerceAtLeast(0L) }
        val refs = state.refunds.sumOf { it.amountMinor.coerceAtLeast(0L) }
        FinanceIntelligenceV2Engine.calculateProfitLeakage(disc, voids, refs, 0L)
    }
    val wc = remember(state.products, state.customers, state.suppliers, state.sales) {
        val invVal = state.products.filter { !it.isService && it.isActive }.sumOf { it.stockQty.coerceAtLeast(0L) * it.purchasePriceMinor.coerceAtLeast(0L) }
        val ar = state.customers.sumOf { it.outstandingBalanceMinor.coerceAtLeast(0L) }
        val ap = state.suppliers.sumOf { it.outstandingBalanceMinor.coerceAtLeast(0L) }
        val valid = state.sales.filter { it.status == "COMPLETED" || it.status == "PARTIALLY_REFUNDED" }
        val cogs = valid.sumOf { it.costOfGoodsMinor.coerceAtLeast(0L) }
        val rev = valid.sumOf { (it.totalMinor - it.refundedMinor).coerceAtLeast(0L) }
        FinanceIntelligenceV2Engine.computeWorkingCapitalCycle(invVal, ar, ap, cogs, rev, 30)
    }
    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(if (isSw) "Fedha v2 — Uvujaji & Mtaji Kazi" else "Finance v2 — Leakage & Working Capital", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Text("${if (isSw) "Punguzo" else "Discounts"}: ${MoneyFormatter.format(leakage.discountErosionMinor, currency)}", fontFamily = JetBrainsMonoFamily)
            Text("${if (isSw) "Risiti Zilizofutwa" else "Voided Sales"}: ${MoneyFormatter.format(leakage.voidedSalesMinor, currency)}", fontFamily = JetBrainsMonoFamily)
            Text("${if (isSw) "Marejesho" else "Refunds"}: ${MoneyFormatter.format(leakage.refundedSalesMinor, currency)}", fontFamily = JetBrainsMonoFamily)
            Text("${if (isSw) "Jumla ya Uvujaji" else "Total Leakage"}: ${MoneyFormatter.format(leakage.totalLeakageMinor, currency)}", fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold)
            Text("DIO ${wc.dioDays}d • DSO ${wc.dsoDays}d • DPO ${wc.dpoDays}d • CCC ${wc.cashConversionCycleDays}d", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun CustomerProfitCard(bizId: String, state: PosUiState, currency: String, isSw: Boolean) {
    val rows = remember(bizId, state.customers, state.sales) {
        CustomerProfitAndChurnEngine.analyzeProfitabilityAndChurn(bizId, state.customers, state.sales, optedInCustomerIds = emptySet()).take(5)
    }
    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (isSw) "Faida & Hatari ya Wateja (360)" else "Customer Profitability & Churn Risk", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (rows.isEmpty()) {
                Text(if (isSw) "Hakuna wateja waliorekodiwa bado." else "No customers recorded yet.", style = MaterialTheme.typography.bodyMedium)
            } else {
                rows.forEach { r ->
                    Surface(shape = RoundedCornerShape(8.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp)) {
                            Text("${r.customerName} • ${MoneyFormatter.format(r.grossProfitMinor, currency)} (${r.grossMarginPct}%)", fontWeight = FontWeight.SemiBold)
                            Text("${if (isSw) "Hatari ya Kuacha" else "Churn"}: ${r.churnRiskPct}% — ${r.churnReason}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Procurement3WayCard(currency: String, isSw: Boolean) {
    var poQty by remember { mutableStateOf("10") }
    var grnQty by remember { mutableStateOf("10") }
    var invQty by remember { mutableStateOf("10") }
    var poCost by remember { mutableStateOf("10000") }
    var invCost by remember { mutableStateOf("10000") }
    val result = remember(poQty, grnQty, invQty, poCost, invCost) {
        ProcurementIntelligenceEngine.evaluateThreeWayMatch(
            listOf(
                ThreeWayMatchLine(
                    sku = "CHECK-SKU",
                    poQty = poQty.toLongOrNull() ?: 0L,
                    poUnitCostMinor = poCost.toLongOrNull() ?: 0L,
                    grnQty = grnQty.toLongOrNull() ?: 0L,
                    invoiceQty = invQty.toLongOrNull() ?: 0L,
                    invoiceUnitCostMinor = invCost.toLongOrNull() ?: 0L
                )
            )
        ).first()
    }
    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (isSw) "Uhakiki wa Njia 3 (PO ↔ GRN ↔ Ankara)" else "3-Way Match Calculator (PO ↔ GRN ↔ Invoice)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(poQty, { poQty = it.filter(Char::isDigit) }, label = { Text("PO Qty") }, modifier = Modifier.weight(1f), singleLine = true)
                OutlinedTextField(grnQty, { grnQty = it.filter(Char::isDigit) }, label = { Text("GRN Qty") }, modifier = Modifier.weight(1f), singleLine = true)
                OutlinedTextField(invQty, { invQty = it.filter(Char::isDigit) }, label = { Text("Inv Qty") }, modifier = Modifier.weight(1f), singleLine = true)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(poCost, { poCost = it.filter(Char::isDigit) }, label = { Text("PO Cost") }, modifier = Modifier.weight(1f), singleLine = true)
                OutlinedTextField(invCost, { invCost = it.filter(Char::isDigit) }, label = { Text("Inv Cost") }, modifier = Modifier.weight(1f), singleLine = true)
            }
            Text("${result.status.name} • Var: ${MoneyFormatter.format(result.totalVarianceMinor, currency)}", fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun MarketplaceCommissionCard(currency: String, isSw: Boolean) {
    var grossInput by remember { mutableStateOf("100000") }
    var bpsInput by remember { mutableStateOf("500") }
    val split = remember(grossInput, bpsInput) {
        CommerceMarketplaceEngine.calculateCommission(grossInput.toLongOrNull() ?: 0L, bpsInput.toLongOrNull() ?: 0L)
    }
    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (isSw) "Kamisheni ya Soko B2B" else "Marketplace Commission Split", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(grossInput, { grossInput = it.filter(Char::isDigit) }, label = { Text(if (isSw) "Mauzo" else "Gross") }, modifier = Modifier.weight(1f), singleLine = true)
                OutlinedTextField(bpsInput, { bpsInput = it.filter(Char::isDigit) }, label = { Text("Fee bps (500=5%)") }, modifier = Modifier.weight(1f), singleLine = true)
            }
            Text("${if (isSw) "Kamisheni" else "Fee"}: ${MoneyFormatter.format(split.commissionMinor, currency)} • ${if (isSw) "Malipo ya Muuzaji" else "Seller Payout"}: ${MoneyFormatter.format(split.netSellerPayoutMinor, currency)}", fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun StationeryPrintQueueCard(bizId: String, currency: String, isSw: Boolean) {
    var sheetsPerPack by remember { mutableStateOf("500") }
    var packCost by remember { mutableStateOf("12000") }
    var usedSheets by remember { mutableStateOf("50") }
    var quote by remember { mutableStateOf("10000") }
    var deposit by remember { mutableStateOf("4000") }
    val ticket = remember(bizId, sheetsPerPack, packCost, usedSheets, quote, deposit) {
        StationeryJobQueueEngine.createJobTicket(
            jobId = "CALC",
            businessId = bizId,
            customerName = "Quote",
            input = PrintJobCostInput(
                sheetsPerPack = sheetsPerPack.toIntOrNull() ?: 500,
                packCostMinor = packCost.toLongOrNull() ?: 0L,
                printableSheetsUsed = usedSheets.toLongOrNull() ?: 0L,
                billedImpressions = usedSheets.toLongOrNull() ?: 0L,
                totalQuotedMinor = quote.toLongOrNull() ?: 0L,
                depositPaidMinor = deposit.toLongOrNull() ?: 0L
            )
        )
    }
    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Print, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(if (isSw) "Stationery Pro — Gharama & Amana" else "Stationery Pro — Cost & Pickup Balance", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(sheetsPerPack, { sheetsPerPack = it.filter(Char::isDigit) }, label = { Text("Sheets/Pack") }, modifier = Modifier.weight(1f), singleLine = true)
                OutlinedTextField(packCost, { packCost = it.filter(Char::isDigit) }, label = { Text("Pack Cost") }, modifier = Modifier.weight(1f), singleLine = true)
                OutlinedTextField(usedSheets, { usedSheets = it.filter(Char::isDigit) }, label = { Text("Used") }, modifier = Modifier.weight(1f), singleLine = true)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(quote, { quote = it.filter(Char::isDigit) }, label = { Text("Quote") }, modifier = Modifier.weight(1f), singleLine = true)
                OutlinedTextField(deposit, { deposit = it.filter(Char::isDigit) }, label = { Text("Deposit") }, modifier = Modifier.weight(1f), singleLine = true)
            }
            Text("${if (isSw) "Gharama Karatasi" else "Paper Cost"}: ${MoneyFormatter.format(ticket.paperCostMinor, currency)} • ${if (isSw) "Faida" else "Profit"}: ${MoneyFormatter.format(ticket.estimatedProfitMinor, currency)}", fontFamily = JetBrainsMonoFamily)
            Text("${if (isSw) "Baki ya Kuchukua" else "Pickup Balance"}: ${MoneyFormatter.format(ticket.balanceDueOnPickupMinor, currency)}", fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun DevApiKeyPreviewCard(bizId: String, isSw: Boolean, onNotify: (String) -> Unit) {
    var issuedPrefix by remember { mutableStateOf("") }
    var issuedHash by remember { mutableStateOf("") }
    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(if (isSw) "API Keys (SHA-256 pekee)" else "Scoped API Keys (Hashed Storage Only)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Text(
                if (isSw) "Mfumo hauhifadhi ufunguo halisi (plaintext). Hifadhi ni SHA-256 hash pekee." else "Keys are never stored in plaintext — only prefix + SHA-256 hash. Live public REST hosting requires server deployment.",
                style = MaterialTheme.typography.bodySmall
            )
            Button(
                onClick = {
                    val (_, rec) = DeveloperEcosystemEngine.issueScopedApiKey("key_demo", bizId, setOf("SALES_READ", "INVENTORY_READ"))
                    issuedPrefix = rec.keyPrefix
                    issuedHash = rec.keySha256Hex.take(24) + "…"
                    onNotify(if (isSw) "Ufunguo wa majaribio umetolewa (hash pekee)." else "Sample scoped key hash generated locally.")
                },
                modifier = Modifier.testTag("pos2_generate_key_preview")
            ) {
                Text(if (isSw) "Tengeneza Hash ya API Key" else "Generate Scoped Key Hash Preview")
            }
            if (issuedPrefix.isNotBlank()) {
                Text("Prefix: $issuedPrefix\nSHA-256: $issuedHash", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

