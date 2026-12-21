package space.altavox.ui.screens.fimipay

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Security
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
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.finance.fimipay.FimiPayAnalyticsEngine
import space.altavox.domain.finance.fimipay.FimiPayCapabilityMatrix
import space.altavox.domain.finance.fimipay.FimiPayDocsSpec
import space.altavox.domain.finance.fimipay.FimiPayRoutingAndRecoveryEngine
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@Composable
fun FimiPayReconciliationPanel(
    uiState: FimiPayUiState,
    currency: String,
    canManageSettlements: Boolean,
    isSwahili: Boolean = false,
    onRecordSettlement: (ref: String, gross: Long, fees: Long, bankHint: String) -> Unit
) {
    val posColors = LocalPosColors.current
    var settlementRef by remember { mutableStateOf("") }
    var grossText by remember { mutableStateOf("") }
    var feesText by remember { mutableStateOf("0") }
    var bankHint by remember { mutableStateOf("") }
    val reconAnalytics = remember(uiState.transactions, uiState.settlements) {
        FimiPayAnalyticsEngine.compute(uiState.transactions, uiState.settlements)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.AccountBalance, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        if (isSwahili) "Ulinganisho wa Akaunti ya Clearing (1022)" else "Clearing Account Reconciliation (1022)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text("Verified Collected: ${MoneyFormatter.format(uiState.summary.collectedMinor, currency)}", style = MaterialTheme.typography.bodySmall)
                Text("Processing Fees (6050): -${MoneyFormatter.format(uiState.summary.feesMinor, currency)}", style = MaterialTheme.typography.bodySmall)
                Text("Refunds Posted: -${MoneyFormatter.format(uiState.summary.refundedMinor, currency)}", style = MaterialTheme.typography.bodySmall)
                Text("Settled to Bank (1020): -${MoneyFormatter.format(uiState.summary.settledGrossMinor, currency)}", style = MaterialTheme.typography.bodySmall)
                Text(
                    "Clearing Balance (1022): ${MoneyFormatter.format(uiState.summary.clearingBalanceMinor, currency)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        // Automated Reconciliation Discrepancy Audit
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (reconAnalytics.isReconciledClean) {
                    posColors.success.copy(alpha = 0.08f)
                } else {
                    posColors.danger.copy(alpha = 0.08f)
                }
            ),
            border = BorderStroke(
                1.dp,
                if (reconAnalytics.isReconciledClean) posColors.success.copy(alpha = 0.35f) else posColors.danger.copy(alpha = 0.35f)
            ),
            modifier = Modifier.fillMaxWidth().testTag("fimipay_recon_discrepancy_card")
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        if (reconAnalytics.isReconciledClean) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                        contentDescription = null,
                        tint = if (reconAnalytics.isReconciledClean) posColors.success else posColors.danger
                    )
                    Text(
                        if (reconAnalytics.isReconciledClean) {
                            if (isSwahili) "Ukaguzi wa Ulinganisho: Hakuna Dosari Kuu" else "Discrepancy Check: No Blocking Issues"
                        } else {
                            if (isSwahili) "Tahadhari za Ulinganisho Zimegunduliwa" else "Reconciliation Discrepancies Detected"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (reconAnalytics.discrepancies.isEmpty()) {
                    Text(
                        if (isSwahili) "Miamala yote imelinganishwa bila salio lililosalia." else "All recorded transactions reconcile cleanly with zero pending discrepancy.",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                } else {
                    reconAnalytics.discrepancies.forEach { d ->
                        val tint = when (d.severity) {
                            "HIGH" -> posColors.danger
                            "MEDIUM" -> posColors.warning
                            else -> MaterialTheme.colorScheme.primary
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                Modifier.padding(10.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(if (isSwahili) d.titleSw else d.titleEn, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = tint)
                                    Text(d.code, style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, color = posColors.mutedText)
                                }
                                if (d.amountMinor > 0L) {
                                    Text(MoneyFormatter.format(d.amountMinor, currency), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Payment Recovery Center
        val recoveryQueue = remember(uiState.transactions) {
            FimiPayRoutingAndRecoveryEngine.buildRecoveryQueue(uiState.transactions)
        }
        if (recoveryQueue.isNotEmpty()) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth().testTag("fimipay_recovery_center_card")
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (isSwahili) {
                            "Kituo cha Uokoaji wa Malipo (${recoveryQueue.size})"
                        } else {
                            "Payment Recovery Center (${recoveryQueue.size})"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    recoveryQueue.take(10).forEach { item ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                Modifier.padding(10.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        item.transaction.internalReference,
                                        fontFamily = JetBrainsMonoFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        if (isSwahili) item.bucket.labelSw else item.bucket.labelEn,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = posColors.warning
                                    )
                                    Text(
                                        if (isSwahili) item.bucket.actionHintSw else item.bucket.actionHintEn,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = posColors.mutedText
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        MoneyFormatter.format(item.transaction.amountMinor, item.transaction.currency),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "${item.ageMinutes}m",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = posColors.mutedText
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (canManageSettlements) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Record Settlement Payout", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = settlementRef,
                        onValueChange = { settlementRef = it },
                        label = { Text("Settlement Reference *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("fimipay_settlement_ref_input")
                    )
                    OutlinedTextField(
                        value = grossText,
                        onValueChange = { if (it.all(Char::isDigit)) grossText = it },
                        label = { Text("Gross Amount ($currency)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = feesText,
                        onValueChange = { if (it.all(Char::isDigit)) feesText = it },
                        label = { Text("Payout Fees ($currency)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = bankHint,
                        onValueChange = { bankHint = it },
                        label = { Text("Destination Bank / Wallet Hint") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val grossVal = grossText.toLongOrNull() ?: 0L
                    val feesVal = feesText.toLongOrNull() ?: 0L
                    Button(
                        enabled = settlementRef.isNotBlank() && grossVal > 0L && feesVal in 0L..grossVal,
                        onClick = {
                            onRecordSettlement(settlementRef.trim(), grossVal, feesVal, bankHint.trim())
                            settlementRef = ""
                            grossText = ""
                            feesText = "0"
                            bankHint = ""
                        },
                        modifier = Modifier.fillMaxWidth().testTag("fimipay_record_settlement_button")
                    ) {
                        Text("Record Settlement & Reconcile")
                    }
                }
            }
        }

        if (uiState.settlements.isNotEmpty()) {
            Text("Settlement History", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            uiState.settlements.forEach { s ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(s.settlementReference, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Text("Net: ${MoneyFormatter.format(s.netAmountMinor, s.currency)} (Gross ${MoneyFormatter.format(s.grossAmountMinor, s.currency)} − Fees ${MoneyFormatter.format(s.feesMinor, s.currency)})", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
fun FimiPaySettingsAndSpecPanel(
    uiState: FimiPayUiState,
    defaultCurrency: String,
    canManageSettings: Boolean,
    onSaveConfig: (
        enabled: Boolean,
        environment: String,
        backendBaseUrl: String,
        merchantDisplayName: String,
        defaultCurrency: String,
        capabilities: FimiPayCapabilityMatrix,
        newSecretKey: String?,
        newWebhookSecret: String?
    ) -> Unit,
    onTestConnection: () -> Unit
) {
    val cfg = uiState.config
    var enabled by remember(cfg) { mutableStateOf(cfg?.enabled ?: false) }
    var env by remember(cfg) { mutableStateOf(cfg?.environment ?: "sandbox") }
    var backendUrl by remember(cfg) { mutableStateOf(cfg?.backendBaseUrl.orEmpty()) }
    var merchantName by remember(cfg) { mutableStateOf(cfg?.merchantDisplayName.orEmpty()) }
    var currency by remember(cfg) { mutableStateOf(cfg?.defaultCurrency ?: defaultCurrency) }
    var caps by remember(cfg) {
        mutableStateOf(
            FimiPayCapabilityMatrix(
                mobileMoneyPushEnabled = cfg?.mobileMoneyPushEnabled ?: false,
                hostedCheckoutEnabled = cfg?.hostedCheckoutEnabled ?: false,
                paymentLinksEnabled = cfg?.paymentLinksEnabled ?: false,
                bankTransferEnabled = cfg?.bankTransferEnabled ?: false,
                cardEnabled = cfg?.cardEnabled ?: false,
                refundEnabled = cfg?.refundEnabled ?: false,
                payoutEnabled = cfg?.payoutEnabled ?: false,
                settlementReportingEnabled = cfg?.settlementReportingEnabled ?: false
            )
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                Modifier.padding(14.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Filled.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    "Security Policy: Production secret keys (sk_live_...) and webhook secrets MUST live only in your backend Secret Manager — never stored inside Android APKs.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Enable FimiPay Gateway", fontWeight = FontWeight.Bold)
                    Switch(
                        checked = enabled,
                        onCheckedChange = { enabled = it },
                        enabled = canManageSettings,
                        modifier = Modifier.testTag("fimipay_enable_switch")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = env == "sandbox", onClick = { if (canManageSettings) env = "sandbox" }, label = { Text("Sandbox (sk_test_)") })
                    FilterChip(selected = env == "production", onClick = { if (canManageSettings) env = "production" }, label = { Text("Production (sk_live_)") })
                }
                OutlinedTextField(
                    value = backendUrl,
                    onValueChange = { backendUrl = it },
                    enabled = canManageSettings,
                    label = { Text("Universal POS Backend HTTPS URL") },
                    placeholder = { Text("https://pos-backend.run.app") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("fimipay_backend_url_input")
                )
                OutlinedTextField(
                    value = merchantName,
                    onValueChange = { merchantName = it },
                    enabled = canManageSettings,
                    label = { Text("Merchant Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = currency,
                    onValueChange = { currency = it.uppercase().take(3) },
                    enabled = canManageSettings,
                    label = { Text("Default Currency (ISO 4217)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (cfg != null && cfg.maskedSecretKey.isNotBlank()) {
                    Text("Backend Key Status: ${cfg.maskedSecretKey}", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall)
                }

                Text("Capability Matrix (Enable only after merchant verification)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                CapabilityToggle("Mobile Money Push", caps.mobileMoneyPushEnabled, canManageSettings) { caps = caps.copy(mobileMoneyPushEnabled = it) }
                CapabilityToggle("Hosted Checkout", caps.hostedCheckoutEnabled, canManageSettings) { caps = caps.copy(hostedCheckoutEnabled = it) }
                CapabilityToggle("Payment Links", caps.paymentLinksEnabled, canManageSettings) { caps = caps.copy(paymentLinksEnabled = it) }
                CapabilityToggle("Bank Transfer", caps.bankTransferEnabled, canManageSettings) { caps = caps.copy(bankTransferEnabled = it) }
                CapabilityToggle("Local Cards", caps.cardEnabled, canManageSettings) { caps = caps.copy(cardEnabled = it) }
                CapabilityToggle("Programmatic Refund API", caps.refundEnabled, canManageSettings) { caps = caps.copy(refundEnabled = it) }
                CapabilityToggle("Payout API", caps.payoutEnabled, canManageSettings) { caps = caps.copy(payoutEnabled = it) }
                CapabilityToggle("Settlement Reporting API", caps.settlementReportingEnabled, canManageSettings) { caps = caps.copy(settlementReportingEnabled = it) }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        enabled = canManageSettings && backendUrl.isNotBlank(),
                        onClick = onTestConnection,
                        modifier = Modifier.weight(1f).testTag("fimipay_test_connection_button")
                    ) { Text("Test Connection") }
                    Button(
                        enabled = canManageSettings,
                        onClick = { onSaveConfig(enabled, env, backendUrl, merchantName, currency, caps, null, null) },
                        modifier = Modifier.weight(1f).testTag("fimipay_save_config_button")
                    ) { Text("Save Config") }
                }
            }
        }

        // Verified vs Unverified Documentation Spec Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("API Spec Audit (Verified vs Unverified)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Text("Source: ${FimiPayDocsSpec.DOCS_URL}", style = MaterialTheme.typography.labelSmall, color = LocalPosColors.current.mutedText)
                FimiPayDocsSpec.ITEMS.forEach { item ->
                    Surface(
                        color = if (item.verified) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                        else MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.padding(10.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                if (item.verified) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                                contentDescription = if (item.verified) "Verified" else "Unverified",
                                tint = if (item.verified) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                            )
                            Column {
                                Text("${item.capability} — ${if (item.verified) "VERIFIED" else "UNVERIFIED"}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Text(item.methodAndPath, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall)
                                Text(item.note, style = MaterialTheme.typography.bodySmall, color = LocalPosColors.current.mutedText)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CapabilityToggle(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}
