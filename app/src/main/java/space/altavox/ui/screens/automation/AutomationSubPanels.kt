package space.altavox.ui.screens.automation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import space.altavox.domain.automation.MultiCountryAutomationEngine
import space.altavox.domain.automation.N8nDeploymentMode
import space.altavox.domain.automation.N8nTemplateSpec
import space.altavox.domain.automation.N8nWebhookEnvironment
import space.altavox.domain.finance.PaymentProviderType
import space.altavox.domain.i18n.TranslationTaskStatus
import space.altavox.domain.model.BusinessMember
import space.altavox.ui.automation.AutomationUiState
import space.altavox.ui.automation.AutomationViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutomationCredentialsPanel(
    state: AutomationUiState,
    actor: BusinessMember?,
    viewModel: AutomationViewModel
) {
    var mode by remember(state.connectionConfig.mode) { mutableStateOf(state.connectionConfig.mode) }
    var baseUrl by remember(state.connectionConfig.baseUrl) { mutableStateOf(state.connectionConfig.baseUrl) }
    var allowLocalHttp by remember(state.connectionConfig.allowInsecureLocalHttp) {
        mutableStateOf(state.connectionConfig.allowInsecureLocalHttp)
    }
    var env by remember(state.connectionConfig.webhookEnvironment) {
        mutableStateOf(state.connectionConfig.webhookEnvironment)
    }
    var apiKey by remember { mutableStateOf("") }
    var webhookSecret by remember { mutableStateOf("") }
    var maxRetries by remember { mutableStateOf(state.connectionConfig.maxRetries.toString()) }
    var retentionDays by remember { mutableStateOf(state.connectionConfig.executionRetentionDays.toString()) }

    var selectedProvider by remember { mutableStateOf(PaymentProviderType.MPESA_DARAJA) }
    var providerUrl by remember { mutableStateOf("") }
    var providerShortCode by remember { mutableStateOf("") }
    var providerSecret by remember { mutableStateOf("") }
    var providerEnabled by remember { mutableStateOf(true) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("n8n Connection & Encrypted Credentials", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Status: ${if (state.connectionConfig.isConnected) "CONNECTED" else "DISCONNECTED"} • " +
                        "API Key Stored=${state.connectionConfig.hasEncryptedApiKey} • " +
                        "HMAC Secret Stored=${state.connectionConfig.hasEncryptedWebhookSecret}",
                    style = MaterialTheme.typography.bodySmall
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    N8nDeploymentMode.entries.forEach { m ->
                        FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m.label) })
                    }
                    N8nWebhookEnvironment.entries.forEach { e ->
                        FilterChip(selected = env == e, onClick = { env = e }, label = { Text(e.label) })
                    }
                }
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("n8n Base URL (https://n8n.example.com)") },
                    modifier = Modifier.fillMaxWidth().testTag("n8n_base_url_input"),
                    singleLine = true
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("n8n API Key (encrypted via AndroidKeystore)") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("n8n_api_key_input"),
                    singleLine = true
                )
                OutlinedTextField(
                    value = webhookSecret,
                    onValueChange = { webhookSecret = it },
                    label = { Text("Webhook HMAC-SHA256 Signing Secret") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("n8n_webhook_secret_input"),
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = allowLocalHttp, onCheckedChange = { allowLocalHttp = it })
                    Text("Allow http://localhost or 10.0.2.2 for local self-hosted Docker dev", style = MaterialTheme.typography.bodySmall)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = maxRetries,
                        onValueChange = { maxRetries = it.filter(Char::isDigit) },
                        label = { Text("Max Retries") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = retentionDays,
                        onValueChange = { retentionDays = it.filter(Char::isDigit) },
                        label = { Text("Retention Days") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }
                Button(
                    onClick = {
                        viewModel.saveAndTestConnection(
                            actor = actor,
                            mode = mode,
                            baseUrl = baseUrl,
                            allowLocalHttp = allowLocalHttp,
                            env = env,
                            apiKey = apiKey,
                            webhookSecret = webhookSecret,
                            maxRetries = maxRetries.toIntOrNull() ?: 5,
                            retentionDays = retentionDays.toIntOrNull() ?: 30
                        )
                    },
                    modifier = Modifier.testTag("n8n_test_connection_button")
                ) {
                    Text("Save Encrypted Credentials & Test Connection")
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Payment Provider Callback & API Adapters", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PaymentProviderType.entries.forEach { p ->
                        FilterChip(
                            selected = selectedProvider == p,
                            onClick = { selectedProvider = p },
                            label = { Text(p.displayName) }
                        )
                    }
                }
                state.paymentConfigs.forEach { cfg ->
                    Text(
                        "${cfg.provider.displayName}: ${if (cfg.isEnabled && cfg.hasEncryptedCredentials) "CONFIGURED (${cfg.environment})" else "NOT CONFIGURED"} • Auth: ${cfg.provider.authScheme}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                OutlinedTextField(
                    value = providerUrl,
                    onValueChange = { providerUrl = it },
                    label = { Text("Provider Base Endpoint / Callback URL") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = providerShortCode,
                    onValueChange = { providerShortCode = it },
                    label = { Text("Merchant ShortCode / Paybill / Account") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = providerSecret,
                    onValueChange = { providerSecret = it },
                    label = { Text("Callback HMAC Secret / API Credential") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Switch(checked = providerEnabled, onCheckedChange = { providerEnabled = it })
                    Text("Enable ${selectedProvider.displayName} verified callbacks")
                }
                OutlinedButton(
                    onClick = {
                        viewModel.savePaymentProvider(
                            actor = actor,
                            provider = selectedProvider,
                            env = "PRODUCTION",
                            baseUrl = providerUrl,
                            shortCode = providerShortCode,
                            secret = providerSecret,
                            enabled = providerEnabled
                        )
                    }
                ) {
                    Text("Save ${selectedProvider.displayName} Adapter")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutomationTemplatesPanel(
    templates: List<N8nTemplateSpec>,
    actor: BusinessMember?,
    viewModel: AutomationViewModel,
    onPreviewJson: (String) -> Unit
) {
    var domainFilter by remember { mutableStateOf("ALL") }
    var customNamePrefix by remember { mutableStateOf("") }
    val domains = listOf("ALL", "SALES", "PAYMENTS", "INVENTORY", "CUSTOMERS", "ACCOUNTING", "LOCALIZATION", "AI_AND_MONITORING")
    val filtered = templates.filter { domainFilter == "ALL" || it.domain == domainFilter }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = customNamePrefix,
            onValueChange = { customNamePrefix = it },
            label = { Text("Custom Workflow Name Prefix (optional)") },
            supportingText = { Text("Each n8n deploy automatically appends a unique tenant & instance ID.") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("n8n_custom_workflow_name_input")
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            domains.forEach { d ->
                FilterChip(selected = domainFilter == d, onClick = { domainFilter = d }, label = { Text(d) })
            }
        }
        filtered.forEach { tpl ->
            Card(modifier = Modifier.fillMaxWidth(), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${tpl.name}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("Domain: ${tpl.domain} • Event: ${tpl.eventType} • Trigger: ${tpl.triggerType}", style = MaterialTheme.typography.labelMedium)
                    Text("Retry: ${tpl.retryStrategy}", style = MaterialTheme.typography.bodySmall)
                    Text("Security: ${tpl.securityRequirement}", style = MaterialTheme.typography.bodySmall)
                    Text("Output: ${tpl.outputContract}", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val resolvedName = customNamePrefix.trim().takeIf { it.isNotBlank() }?.let { "$it - ${tpl.code}" }
                                viewModel.deployTemplate(actor, tpl, customName = resolvedName)
                            },
                            modifier = Modifier.testTag("deploy_tpl_${tpl.code}")
                        ) {
                            Text("Deploy to n8n")
                        }
                        OutlinedButton(onClick = { onPreviewJson(tpl.workflowJson) }) {
                            Text("View JSON")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocalizationAndCountryPanel(
    state: AutomationUiState,
    actor: BusinessMember?,
    viewModel: AutomationViewModel
) {
    val locales = listOf("sw" to "Swahili", "fr" to "French", "ar" to "Arabic (RTL)", "es" to "Spanish")
    var proposalKey by remember { mutableStateOf("pos.total_items_notice") }
    var proposalText by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Global i18n / l10n n8n Automation", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    locales.forEach { (code, name) ->
                        FilterChip(
                            selected = state.targetLocale == code,
                            onClick = { viewModel.setTargetLocale(code) },
                            label = { Text("$name ($code)") }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Switch(
                        checked = state.localizationPolicy.allowAiAutoPublish,
                        onCheckedChange = { viewModel.toggleAiAutoPublish(actor, it) }
                    )
                    Text("Allow AI auto-publish (OFF by default — requires human approval)", style = MaterialTheme.typography.bodySmall)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.scanLocalizationGaps() },
                        modifier = Modifier.testTag("i18n_scan_button")
                    ) {
                        Text("Scan Missing Keys")
                    }
                    OutlinedButton(
                        onClick = {
                            val label = locales.firstOrNull { it.first == state.targetLocale }?.second ?: state.targetLocale.uppercase()
                            viewModel.publishPack(actor, label)
                        },
                        modifier = Modifier.testTag("i18n_publish_button")
                    ) {
                        Text("Publish Pack")
                    }
                }
                state.gapReport?.let { gap ->
                    Text(
                        "Coverage: ${gap.translatedKeys}/${gap.totalKeys} (${"%.1f".format(gap.completionPct)}%) • " +
                            "Missing: ${gap.missingKeys.size} • Placeholder Errors: ${gap.invalidPlaceholderKeys.size}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                state.publishedPack?.let { pack ->
                    Text(
                        "Active Pack: ${pack.localeCode} v${pack.version} • SHA-256: ${pack.checksumSha256.take(16)}...",
                        style = MaterialTheme.typography.labelMedium
                    )
                }

                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = proposalKey,
                    onValueChange = { proposalKey = it },
                    label = { Text("Translation Key") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = proposalText,
                    onValueChange = { proposalText = it },
                    label = { Text("Proposed Translation (must preserve placeholders like {count})") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            viewModel.submitTranslationProposal(proposalKey, proposalText, aiGenerated = false, actorUid = actor?.userId ?: "admin")
                        }
                    ) {
                        Text("Submit for Review")
                    }
                    TextButton(
                        onClick = {
                            viewModel.submitTranslationProposal(proposalKey, proposalText, aiGenerated = true, actorUid = "ai-assistant")
                        }
                    ) {
                        Text("Submit AI Draft")
                    }
                }

                state.translationTasks.filter { it.targetLocale == state.targetLocale }.take(12).forEach { task ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${task.key} [${task.status}] (${task.componentName})", style = MaterialTheme.typography.labelLarge)
                            Text("EN: ${task.sourceTextEn}", style = MaterialTheme.typography.bodySmall)
                            if (task.proposedText.isNotBlank()) {
                                Text("Proposed: ${task.proposedText}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (task.placeholderErrors.isNotEmpty()) {
                                Text("Errors: ${task.placeholderErrors.joinToString()}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                            }
                            if (task.status == TranslationTaskStatus.AI_SUGGESTED || task.status == TranslationTaskStatus.IN_REVIEW) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { viewModel.reviewTranslation(actor, task.id, true) }) { Text("Approve") }
                                    OutlinedButton(onClick = { viewModel.reviewTranslation(actor, task.id, false) }) { Text("Reject") }
                                }
                            }
                        }
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Multi-Country Compliance & Onboarding", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Active Profile: ${state.activeCountryProfile.countryName} (${state.activeCountryProfile.countryCode}) • " +
                        "Currency=${state.activeCountryProfile.currencyCode} • VAT=${state.activeCountryProfile.standardVatBps / 100.0}% • " +
                        "Fiscal=${state.activeCountryProfile.fiscalAuthorityName}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text("Receipt Spec: ${state.activeCountryProfile.receiptFormatSpec}", style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MultiCountryAutomationEngine.profiles.forEach { profile ->
                        FilterChip(
                            selected = state.activeCountryProfile.countryCode == profile.countryCode,
                            onClick = { viewModel.onboardCountry(actor, profile.countryCode) },
                            label = { Text("${profile.countryCode} (${profile.currencyCode})") }
                        )
                    }
                }
            }
        }
    }
}
