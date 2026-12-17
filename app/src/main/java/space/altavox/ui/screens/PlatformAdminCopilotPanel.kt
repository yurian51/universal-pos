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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.style.TextOverflow
import space.altavox.BuildConfig
import space.altavox.domain.model.AppReleaseInfo
import space.altavox.domain.model.Business
import space.altavox.ui.theme.JetBrainsMonoFamily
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
                "Tathmini hali ya wapangaji na matumizi ya moduli za biashara",
                "Andika tangazo fupi kwa Kiswahili kuhusu matengenezo ya saa 22:00",
                "Ni biashara zipi bado hazijakamilisha setup ya awali?"
            )
        } else {
            listOf(
                "Summarize tenant health and workspace module adoption",
                "Draft a bilingual maintenance broadcast for TZ tenants at 22:00 EAT",
                "Which active tenants still need initial setup or BOM enabled?"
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
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("admin_ai_ask_button")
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
fun PlatformReleasesSection(
    releases: List<AppReleaseInfo>,
    isSw: Boolean,
    onPublishRelease: (
        platformId: String,
        latestVersionCode: Long,
        latestVersionName: String,
        minSupportedVersionCode: Long,
        releaseChannel: String,
        releaseNotes: String,
        downloadUrl: String,
        playStoreUrl: String
    ) -> Unit
) {
    val posColors = LocalPosColors.current
    val platforms = listOf("android", "desktop", "web")
    var selectedPlatform by remember { mutableStateOf("android") }
    val existingForPlatform = remember(releases, selectedPlatform) {
        releases.firstOrNull { it.platform.equals(selectedPlatform, ignoreCase = true) }
    }
    var versionCodeText by remember(selectedPlatform) {
        mutableStateOf(
            existingForPlatform?.latestVersionCode?.takeIf { it > 0L }?.toString()
                ?: if (selectedPlatform == "android") BuildConfig.VERSION_CODE.toString() else "1"
        )
    }
    var versionNameText by remember(selectedPlatform) {
        mutableStateOf(
            existingForPlatform?.latestVersionName?.ifBlank { null }
                ?: if (selectedPlatform == "android") BuildConfig.VERSION_NAME else "1.0.0"
        )
    }
    var minSupportedText by remember(selectedPlatform) {
        mutableStateOf(
            existingForPlatform?.minSupportedVersionCode?.takeIf { it > 0L }?.toString() ?: "1"
        )
    }
    var channelText by remember(selectedPlatform) {
        mutableStateOf(existingForPlatform?.releaseChannel?.ifBlank { null } ?: "PRODUCTION")
    }
    var releaseNotesText by remember(selectedPlatform) {
        mutableStateOf(existingForPlatform?.releaseNotes.orEmpty())
    }
    var downloadUrlText by remember(selectedPlatform) {
        mutableStateOf(existingForPlatform?.downloadUrl.orEmpty())
    }
    var playStoreUrlText by remember(selectedPlatform) {
        mutableStateOf(existingForPlatform?.playStoreUrl.orEmpty())
    }

    LaunchedEffect(selectedPlatform, existingForPlatform) {
        if (existingForPlatform != null) {
            if (existingForPlatform.latestVersionCode > 0L) {
                versionCodeText = existingForPlatform.latestVersionCode.toString()
            }
            if (existingForPlatform.latestVersionName.isNotBlank()) {
                versionNameText = existingForPlatform.latestVersionName
            }
            if (existingForPlatform.minSupportedVersionCode > 0L) {
                minSupportedText = existingForPlatform.minSupportedVersionCode.toString()
            }
            if (existingForPlatform.releaseChannel.isNotBlank()) {
                channelText = existingForPlatform.releaseChannel
            }
            releaseNotesText = existingForPlatform.releaseNotes
            downloadUrlText = existingForPlatform.downloadUrl
            playStoreUrlText = existingForPlatform.playStoreUrl
        }
    }

    val parsedVersionCode = versionCodeText.trim().toLongOrNull()
    val parsedMinSupported = minSupportedText.trim().toLongOrNull() ?: 1L
    val urlsValid = (downloadUrlText.isBlank() || downloadUrlText.trim().startsWith("https://")) &&
        (playStoreUrlText.isBlank() || playStoreUrlText.trim().startsWith("https://"))
    val canSubmit = parsedVersionCode != null &&
        parsedVersionCode in 1L..100_000_000L &&
        versionNameText.trim().isNotEmpty() &&
        channelText.trim().length >= 2 &&
        urlsValid

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.NewReleases, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        if (isSw) "Dhibiti Matoleo ya Programu (/platform_releases)" else "Manage App Release Manifests",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    if (isSw) {
                        "Sasisha toleo jipya na kiwango cha chini kinachokubalika kwa Android, Desktop au Web."
                    } else {
                        "Control latest version banners, minimum supported builds, and store/APK links."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = posColors.mutedText
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    platforms.forEach { p ->
                        FilterChip(
                            selected = selectedPlatform == p,
                            onClick = { selectedPlatform = p },
                            label = { Text(p.uppercase()) },
                            modifier = Modifier.testTag("admin_release_platform_$p")
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = versionCodeText,
                        onValueChange = { versionCodeText = it.filter(Char::isDigit).take(9) },
                        label = { Text(if (isSw) "Namba ya Build" else "Version Code") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("admin_release_code_input")
                    )
                    OutlinedTextField(
                        value = versionNameText,
                        onValueChange = { versionNameText = it.take(64) },
                        label = { Text(if (isSw) "Jina la Toleo" else "Version Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("admin_release_name_input")
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = minSupportedText,
                        onValueChange = { minSupportedText = it.filter(Char::isDigit).take(9) },
                        label = { Text(if (isSw) "Kiwango cha Chini" else "Min Build") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("admin_release_min_code_input")
                    )
                    OutlinedTextField(
                        value = channelText,
                        onValueChange = { channelText = it.uppercase().take(32) },
                        label = { Text(if (isSw) "Kituo (Channel)" else "Channel") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("admin_release_channel_input")
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("PRODUCTION", "GITHUB_TAG", "MAIN_CI", "BETA").forEach { ch ->
                        FilterChip(
                            selected = channelText == ch,
                            onClick = { channelText = ch },
                            label = { Text(ch) }
                        )
                    }
                }
                OutlinedTextField(
                    value = releaseNotesText,
                    onValueChange = { releaseNotesText = it.take(1000) },
                    label = { Text(if (isSw) "Maelezo ya Toleo" else "Release Notes") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("admin_release_notes_input")
                )
                OutlinedTextField(
                    value = downloadUrlText,
                    onValueChange = { downloadUrlText = it.take(512) },
                    label = { Text("HTTPS Download URL (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_release_download_input")
                )
                OutlinedTextField(
                    value = playStoreUrlText,
                    onValueChange = { playStoreUrlText = it.take(512) },
                    label = { Text("HTTPS Play Store URL (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_release_playstore_input")
                )
                if (!urlsValid) {
                    Text(
                        text = if (isSw) "Viungo vya kupakua lazima vianze na https://" else "Download and Play Store URLs must start with https://",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.danger
                    )
                }
                Button(
                    onClick = {
                        val code = parsedVersionCode ?: return@Button
                        onPublishRelease(
                            selectedPlatform,
                            code,
                            versionNameText.trim(),
                            parsedMinSupported.coerceIn(1L, code),
                            channelText.trim(),
                            releaseNotesText.trim(),
                            downloadUrlText.trim(),
                            playStoreUrlText.trim()
                        )
                    },
                    enabled = canSubmit,
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("admin_publish_release_button")
                ) {
                    Icon(Icons.Filled.CloudUpload, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (isSw) {
                            "Chapisha Toleo la ${selectedPlatform.uppercase()}"
                        } else {
                            "Publish ${selectedPlatform.uppercase()} Release"
                        }
                    )
                }
            }
        }

        if (releases.isEmpty()) {
            Card(shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, posColors.border)) {
                Text(
                    text = if (isSw) {
                        "Hakuna faili la toleo lililochapishwa bado. Tumia fomu hapo juu kuchapisha."
                    } else {
                        "No release manifests published yet. Use the publisher above to create one."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = posColors.mutedText,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            releases.forEach { rel ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, posColors.border),
                    modifier = Modifier.fillMaxWidth().testTag("admin_release_card_${rel.platform}")
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${rel.platform.uppercase()} · v${rel.latestVersionName.ifBlank { "—" }}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = rel.releaseChannel.ifBlank { "PRODUCTION" },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Text(
                            text = "Build ${rel.latestVersionCode} · Min Supported ${rel.minSupportedVersionCode}" +
                                if (rel.platform == "android") " · Installed v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})" else "",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = posColors.mutedText
                        )
                        if (rel.releaseNotes.isNotBlank()) {
                            Text(
                                text = rel.releaseNotes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (rel.publishedBy.isNotBlank() || rel.downloadUrl.isNotBlank()) {
                            HorizontalDivider()
                            if (rel.downloadUrl.isNotBlank()) {
                                Text(
                                    text = rel.downloadUrl,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (rel.publishedBy.isNotBlank()) {
                                Text(
                                    text = "Published by: ${rel.publishedBy}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = { selectedPlatform = rel.platform },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text(if (isSw) "Hariri Kwenye Fomu" else "Load into Editor")
                        }
                    }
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
    var suspended by remember(business.id) { mutableStateOf(business.isSuspended) }
    var bom by remember(business.id) { mutableStateOf(business.enableManufacturingBom) }
    val legacyTier = business.subscriptionTier.trim().uppercase()
        .takeIf { it in setOf("FREE", "STANDARD", "ENTERPRISE") } ?: "ENTERPRISE"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${business.name} · ${if (isSw) "Ufikiaji & Moduli" else "Access & Modules"}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isSw) {
                        "Moduli zote za Enterprise ERP (HR, Mali, Magari, Miradi & QC) zimefunguliwa kwa biashara zote."
                    } else {
                        "All Enterprise ERP modules (HR, Assets, Fleet, Projects & QC) are unlocked for every workspace."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isSw) "Simamisha Mpangaji (Suspended)" else "Suspend Workspace", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = suspended, onCheckedChange = { suspended = it })
                }
                EntitlementSwitch("Manufacturing BOM & WIP", bom) { bom = it }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(legacyTier, suspended, true, true, true, true, true, bom)
                    onDismiss()
                },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("save_tenant_entitlements_button")
            ) { Text(if (isSw) "Hifadhi" else "Apply Changes") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
                Text(if (isSw) "Ghairi" else "Cancel")
            }
        }
    )
}

@Composable
private fun EntitlementSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
