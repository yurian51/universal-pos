package space.altavox.ui.screens.whatsapp

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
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
import space.altavox.data.remote.WhatsAppCloudClient
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.whatsapp.WaCatalogItemSnapshot
import space.altavox.domain.whatsapp.WhatsAppCustomerConsent
import space.altavox.domain.whatsapp.WhatsAppEnterpriseEngine
import space.altavox.domain.whatsapp.WhatsAppPricingRule
import space.altavox.domain.whatsapp.WhatsAppRoutingPolicy
import space.altavox.domain.whatsapp.WhatsAppTemplateCategory
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

private enum class WaHubTab(val labelEn: String, val labelSw: String) {
    CONNECTION("Connect", "Muunganisho"),
    ACCOUNTS("Health", "Afya"),
    WIZARD("Wizard", "Mwongozo"),
    INBOX("Inbox", "Vikasha"),
    TICKETS("Tickets", "Tiketi"),
    TEMPLATES("Templates", "Violezo"),
    COMMERCE_AI("AI & Orders", "AI & Oda"),
    AUTOMATION("Auto", "Otomatiki"),
    CAMPAIGNS("Campaigns", "Kampeni"),
    BILLING("Wallet", "Pochi"),
    ADMIN("Admin", "Admin")
}

/**
 * Native Material 3 WhatsApp Business Cloud API Enterprise Hub (Phase 1 + Phase 2).
 * Zero fake delivery states, zero fake incoming messages, zero plaintext tokens in client code.
 */
@Composable
fun WhatsAppEnterpriseHubPanel(
    businessId: String,
    businessName: String,
    currency: String,
    isSw: Boolean,
    onNotify: (String) -> Unit,
    catalog: List<WaCatalogItemSnapshot> = emptyList()
) {
    var activeTab by remember { mutableStateOf(WaHubTab.CONNECTION) }

    Column(modifier = Modifier.fillMaxWidth().testTag("whatsapp_enterprise_hub")) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            WaHubTab.entries.forEach { tab ->
                FilterChip(
                    selected = activeTab == tab,
                    onClick = { activeTab = tab },
                    label = { Text(if (isSw) tab.labelSw else tab.labelEn, maxLines = 1) },
                    modifier = Modifier.testTag("wa_hub_tab_${tab.name.lowercase()}")
                )
            }
        }

        when (activeTab) {
            WaHubTab.CONNECTION -> ConnectionTab(businessId, isSw, onNotify)
            WaHubTab.ACCOUNTS -> WhatsAppAccountHealthPanel(businessId, isSw, onNotify)
            WaHubTab.WIZARD -> WhatsAppOnboardingWizardPanel(isSw)
            WaHubTab.INBOX -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                WhatsAppMultiAgentInboxPanel(isSw)
                WhatsAppIdentityNormalizerCard(isSw)
            }
            WaHubTab.TICKETS -> WhatsAppSupportTicketsPanel(businessId, isSw, onNotify)
            WaHubTab.TEMPLATES -> TemplatesTab(businessId, isSw, onNotify)
            WaHubTab.COMMERCE_AI -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                WhatsAppCommerceAndAiPanel(businessId, catalog, isSw)
                WhatsAppPaymentSecurityCard(isSw)
            }
            WaHubTab.AUTOMATION -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                WhatsAppAutoTriggerSettingsPanel(businessId, isSw, onNotify)
                AutomationTab(businessName, isSw)
            }
            WaHubTab.CAMPAIGNS -> CampaignsTab(businessId, currency, isSw)
            WaHubTab.BILLING -> BillingTab(currency, isSw)
            WaHubTab.ADMIN -> WhatsAppPlatformAdminCard(isSw)
        }
    }
}

@Composable
private fun ConnectionTab(businessId: String, isSw: Boolean, onNotify: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var routingPolicy by remember { mutableStateOf(WhatsAppRoutingPolicy.TENANT_FIRST) }
    var statusText by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(if (isSw) "Muunganisho wa Meta Cloud API" else "Meta Cloud API Connection & Routing", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Text(
                if (isSw) "Funguo za siri (ACCESS_TOKEN, APP_SECRET) ziko salama kwenye Cloud Functions pekee." else "Secrets (ACCESS_TOKEN, APP_SECRET, VERIFY_TOKEN) remain strictly server-side in Cloud Functions.",
                style = MaterialTheme.typography.bodySmall
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WhatsAppRoutingPolicy.entries.forEach { policy ->
                    FilterChip(
                        selected = routingPolicy == policy,
                        onClick = { routingPolicy = policy },
                        label = { Text(policy.name, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
            Button(
                enabled = !busy && businessId.isNotBlank(),
                onClick = {
                    busy = true
                    scope.launch {
                        val res = WhatsAppCloudClient.checkConfigStatus(businessId)
                        busy = false
                        val msg = res.fold(
                            onSuccess = {
                                "Status: ${it.status} • Mode: ${it.mode} • API: ${it.apiVersion}\nPhoneID: ${it.maskedPhoneNumberId.ifBlank { "unconfigured" }} • Webhook: ${if (it.webhookConfigured) "READY" else "NEEDS_SETUP"}"
                            },
                            onFailure = { it.message ?: "Unable to verify server WhatsApp configuration." }
                        )
                        statusText = msg
                        onNotify(if (isSw) "Hali ya WhatsApp imekaguliwa." else "WhatsApp server status checked.")
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("wa_check_connection_button")
            ) {
                Text(if (busy) (if (isSw) "Inakagua…" else "Checking…") else (if (isSw) "Kagua Hali ya Seva" else "Verify Server Connection"))
            }
            if (statusText.isNotBlank()) {
                Text(statusText, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.bodySmall)
            }
            Text(
                "Project: space-altavox-universalp-c28ef • DB: ai-studio-android-universa-…",
                fontFamily = JetBrainsMonoFamily,
                style = MaterialTheme.typography.labelSmall,
                color = LocalPosColors.current.mutedText
            )
        }
    }
}

@Composable
private fun TemplatesTab(businessId: String, isSw: Boolean, onNotify: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var phone by remember { mutableStateOf("") }
    var templateName by remember { mutableStateOf("hello_world") }
    var languageCode by remember { mutableStateOf("en_US") }
    var resultText by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(if (isSw) "Violezo vya WhatsApp & Jaribio" else "Template Manager & Live Test", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Text(
                if (isSw) "Violezo vilivyoidhinishwa na Meta pekee ndivyo vinavyoweza kutumwa." else "Only Meta-approved templates in the server allowlist can be dispatched.",
                style = MaterialTheme.typography.bodySmall
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("hello_world", "pos_receipt_tz_v1", "payment_confirmation_tz_v1", "debt_summary_tz_v1").forEach { tpl ->
                    FilterChip(selected = templateName == tpl, onClick = { templateName = tpl }, label = { Text(tpl, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall) })
                }
            }
            OutlinedTextField(phone, { phone = it }, label = { Text(if (isSw) "Namba (+2557...)" else "Recipient (+2557...)") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("wa_template_phone"))
            OutlinedTextField(languageCode, { languageCode = it }, label = { Text(if (isSw) "Lugha (en_US / sw)" else "Language (en_US / sw)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Button(
                enabled = !busy && phone.isNotBlank() && businessId.isNotBlank(),
                onClick = {
                    busy = true
                    scope.launch {
                        val res = WhatsAppCloudClient.sendTemplateMessage(businessId, phone, templateName, languageCode)
                        busy = false
                        val msg = res.fold(
                            onSuccess = { "${it.status} • MetaID: ${it.messageId.ifBlank { "-" }} • ${it.recipientMasked}" },
                            onFailure = { it.message ?: "Template send failed." }
                        )
                        resultText = msg
                        onNotify(msg)
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("wa_template_send_button")
            ) {
                Text(if (busy) (if (isSw) "Inatuma…" else "Sending…") else (if (isSw) "Tuma Template kupitia Seva" else "Dispatch Approved Template"))
            }
            if (resultText.isNotBlank()) {
                Text(resultText, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun AutomationTab(businessName: String, isSw: Boolean) {
    val sampleDebt = remember(businessName) {
        WhatsAppEnterpriseEngine.formatCombinedDebtReminder(
            customerName = "Customer",
            businessName = businessName.ifBlank { "Universal POS" },
            invoiceBalances = listOf("INV-01" to "TZS 10,000", "INV-02" to "TZS 5,000"),
            totalFormatted = "TZS 15,000",
            language = "hybrid",
            supportFooter = if (isSw) "Asante kwa biashara!" else "Thank you for your business!"
        )
    }
    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(if (isSw) "Otomatiki ya POS & Sheria za Madeni" else "POS Automation & Debt Rules", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            WhatsAppEnterpriseEngine.DEFAULT_AUTOMATION_RULES.forEach { rule ->
                Surface(shape = RoundedCornerShape(8.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (isSw) rule.titleSw else rule.titleEn, fontWeight = FontWeight.SemiBold)
                            Text("${rule.templateName} • max ${rule.maxRetries} retries", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall)
                        }
                        Text(if (rule.enabled) "ON" else "OFF", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(if (isSw) "Mfano wa Kumbusho (Lugha Mseto):" else "Combined Debt Preview (Hybrid):", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Text(sampleDebt, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun CampaignsTab(businessId: String, currency: String, isSw: Boolean) {
    var phoneListInput by remember { mutableStateOf("") }
    var unitPriceInput by remember { mutableStateOf("0") }
    val check = remember(businessId, phoneListInput, unitPriceInput) {
        val raw = phoneListInput.split(",", "\n", ";").map { it.trim() }.filter { it.isNotBlank() }
        val consents = emptyMap<String, WhatsAppCustomerConsent>() // No synthetic opt-ins
        WhatsAppEnterpriseEngine.validateCampaignRecipients(
            tenantId = businessId,
            rawPhones = raw,
            consentsByPhone = consents,
            category = WhatsAppTemplateCategory.MARKETING,
            pricing = WhatsAppPricingRule(WhatsAppTemplateCategory.MARKETING, 0L, unitPriceInput.toLongOrNull() ?: 0L)
        )
    }
    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Campaign, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(if (isSw) "Kampeni za WhatsApp & Udhibiti wa Idhini" else "Campaign Validator & Consent Gate", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            OutlinedTextField(
                value = phoneListInput,
                onValueChange = { phoneListInput = it },
                label = { Text(if (isSw) "Namba (tenganisha kwa koma)" else "Recipient phones (comma separated)") },
                modifier = Modifier.fillMaxWidth().testTag("wa_campaign_phones_input")
            )
            OutlinedTextField(
                value = unitPriceInput,
                onValueChange = { unitPriceInput = it.filter(Char::isDigit) },
                label = { Text(if (isSw) "Bei kwa ujumbe ($currency)" else "Configured unit price ($currency)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                "Valid w/ opt-in: ${check.validUniqueRecipients.size} • Duplicates: ${check.duplicateCount} • Invalid: ${check.invalidPhoneCount} • Blocked (no consent): ${check.blockedNoConsentCount}",
                fontFamily = JetBrainsMonoFamily,
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                "${if (isSw) "Makadirio" else "Estimated Cost"}: ${MoneyFormatter.format(check.estimatedCostMinor, currency)}",
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun BillingTab(currency: String, isSw: Boolean) {
    var providerCostInput by remember { mutableStateOf("") }
    var sellingPriceInput by remember { mutableStateOf("") }
    var volumeInput by remember { mutableStateOf("100") }
    val cost = providerCostInput.toLongOrNull() ?: 0L
    val sell = sellingPriceInput.toLongOrNull() ?: 0L
    val vol = volumeInput.toLongOrNull() ?: 0L
    val totalCost = cost * vol
    val totalRev = sell * vol
    val spread = totalRev - totalCost

    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(if (isSw) "Pochi & Bei za WhatsApp (Bila Bei za Kubuni)" else "Messaging Wallet & Configurable Pricing", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Text(
                if (isSw) "Weka gharama halisi ya mtoa huduma na bei yako ya kuuza. Hakuna bei ya Meta iliyokaririwa." else "Enter actual Meta provider cost basis and your configured tenant price. No hardcoded provider rates are assumed.",
                style = MaterialTheme.typography.bodySmall
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(providerCostInput, { providerCostInput = it.filter(Char::isDigit) }, label = { Text("Cost") }, modifier = Modifier.weight(1f), singleLine = true)
                OutlinedTextField(sellingPriceInput, { sellingPriceInput = it.filter(Char::isDigit) }, label = { Text("Sell") }, modifier = Modifier.weight(1f), singleLine = true)
                OutlinedTextField(volumeInput, { volumeInput = it.filter(Char::isDigit) }, label = { Text("Qty") }, modifier = Modifier.weight(1f), singleLine = true)
            }
            Text(
                "${if (isSw) "Gharama" else "Cost"}: ${MoneyFormatter.format(totalCost, currency)} • ${if (isSw) "Mapato" else "Revenue"}: ${MoneyFormatter.format(totalRev, currency)} • ${if (isSw) "Faida Ghafi" else "Spread"}: ${MoneyFormatter.format(spread, currency)}",
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
