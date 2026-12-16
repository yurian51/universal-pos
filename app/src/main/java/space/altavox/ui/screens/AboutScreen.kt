package space.altavox.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.altavox.BuildConfig
import space.altavox.data.security.AndroidKeystoreVault
import space.altavox.domain.model.AppBrand
import space.altavox.domain.model.AppReleaseInfo
import space.altavox.domain.telemetry.AnalyticsEventType
import space.altavox.domain.telemetry.DiagnosticRedactor
import space.altavox.domain.telemetry.PrivacySafeAnalyticsTracker
import space.altavox.ui.components.BrandMarkStyle
import space.altavox.ui.components.UniversalPosLogoMark
import space.altavox.ui.theme.BrandDeepGreen
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@Composable
fun AboutScreen(
    deviceSessionId: String = "",
    preferredPrinterName: String = "",
    androidRelease: AppReleaseInfo? = null,
    isPlayUpdateAvailable: Boolean = false,
    isPlayUpdateDownloaded: Boolean = false,
    isSwahili: Boolean = false,
    isOnline: Boolean = true,
    isOfflineMode: Boolean = false,
    pendingQueueCount: Int = 0,
    reconciliationCount: Int = 0,
    pendingOutboxCount: Int = 0,
    lastSyncError: String? = null,
    analyticsConsentEnabled: Boolean = false,
    onToggleAnalyticsConsent: (Boolean) -> Unit = {},
    onTriggerUpdate: () -> Unit = {},
    onCheckUpdate: () -> Unit = {}
) {
    val context = LocalContext.current
    val posColors = LocalPosColors.current
    var showTechnicalDetails by remember { mutableStateOf(false) }
    var diagnosticsNotice by remember { mutableStateOf<String?>(null) }
    val hasNewerRemoteRelease = androidRelease?.isNewerThan(BuildConfig.VERSION_CODE) == true
    val updateReady = hasNewerRemoteRelease || isPlayUpdateAvailable || isPlayUpdateDownloaded

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = BrandDeepGreen,
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        UniversalPosLogoMark(
                            style = BrandMarkStyle.THREE_D,
                            size = 60.dp,
                            contentDescription = null,
                            modifier = Modifier.testTag("about_brand_logo")
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        if (isSwahili) "KUHUSU PROGRAMU" else "ABOUT THE APP",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        color = posColors.accentBlue
                    )
                    Text(
                        AppBrand.APP_NAME,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f)) {
                        Text(
                            "Version ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.mutedText,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth().testTag("about_updates_card"),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (updateReady) {
                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.surface
                }
            ),
            border = BorderStroke(
                1.dp,
                if (updateReady) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f) else posColors.border
            )
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (updateReady) Icons.Filled.SystemUpdate else Icons.Filled.CloudDone,
                        contentDescription = if (isSwahili) "Hali ya toleo" else "App update status",
                        tint = if (updateReady) MaterialTheme.colorScheme.tertiary else posColors.success
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                isPlayUpdateDownloaded -> if (isSwahili) "Sasisho liko tayari kusakinishwa" else "Update ready to install"
                                updateReady -> if (isSwahili) "Toleo jipya linapatikana" else "New update available"
                                else -> if (isSwahili) "Programu iko kwenye toleo la hivi karibuni" else "App updates & release sync"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        val latestLabel = androidRelease?.latestVersionName?.takeIf { it.isNotBlank() }
                        val latestCode = androidRelease?.latestVersionCode ?: 0L
                        Text(
                            text = when {
                                latestLabel != null && hasNewerRemoteRelease -> {
                                    if (isSwahili) {
                                        "Toleo jipya: v$latestLabel (Build $latestCode) · Kituo: ${androidRelease.releaseChannel}"
                                    } else {
                                        "Latest from main: v$latestLabel (Build $latestCode) · Channel: ${androidRelease.releaseChannel}"
                                    }
                                }
                                isPlayUpdateAvailable -> if (isSwahili) "Sasisho linapatikana kupitia Google Play" else "A newer release is available on Google Play"
                                else -> if (isSwahili) "Umeunganishwa na masasisho ya moja kwa moja baada ya mabadiliko ya main" else "Connected to automated GitHub main release checks & Play In-App Updates"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = posColors.mutedText
                        )
                    }
                }

                if (hasNewerRemoteRelease && androidRelease?.releaseNotes?.isNotBlank() == true) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = androidRelease.releaseNotes,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (androidRelease?.hasVerifiedSha256() == true) {
                    Text(
                        text = buildString {
                            append("SHA-256: ${androidRelease.shortSha256()}...")
                            if (androidRelease.signatureVerified) {
                                append(if (isSwahili) " · Imethibitishwa (Signed)" else " · Signature verified")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFamily,
                        color = posColors.success,
                        modifier = Modifier.testTag("about_release_sha256_text")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (updateReady) {
                        Button(
                            onClick = onTriggerUpdate,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("about_update_now_button")
                        ) {
                            Icon(Icons.Filled.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(
                                text = when {
                                    isPlayUpdateDownloaded -> if (isSwahili) "Anzisha Upya" else "Restart & Install"
                                    else -> if (isSwahili) "Sasisha Sasa" else "Update Now"
                                }
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = onCheckUpdate,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("about_check_update_button")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(if (isSwahili) "Angalia Toleo Jipya" else "Check for Updates")
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        val targetPortal = androidRelease?.portalUrl?.takeIf { it.startsWith("https://") }
                            ?: AppBrand.PORTAL_URL
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetPortal)))
                        }.onFailure {
                            diagnosticsNotice = if (isSwahili) {
                                "Imeshindikana kufungua kivinjari cha Altavox Portal."
                            } else {
                                "No browser available to open Altavox Portal."
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("about_altavox_portal_button")
                ) {
                    Text(if (isSwahili) "Fungua Altavox Account Portal" else "Open Altavox Account Portal")
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = posColors.successContainer.copy(alpha = 0.7f)
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = posColors.success)
                Text(
                    "Business data is protected with workspace access controls and Android Keystore encryption.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth().testTag("about_diagnostics_feedback_card"),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, posColors.border)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isSwahili) "Uchunguzi wa Faragha & Maoni" else "Privacy-Safe Diagnostics & Feedback",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = if (isSwahili) "Takwimu za matumizi (Hiari)" else "Opt-in session telemetry",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (isSwahili) {
                                "Haina majina, namba za simu, TIN, au kiasi cha mauzo."
                            } else {
                                "Disabled by default. Never records emails, phones, TINs, tokens, or amounts."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = posColors.mutedText
                        )
                    }
                    Switch(
                        checked = analyticsConsentEnabled,
                        onCheckedChange = onToggleAnalyticsConsent,
                        modifier = Modifier.testTag("about_analytics_consent_switch")
                    )
                }
                val bundlePreview = remember(
                    isOnline,
                    isOfflineMode,
                    pendingQueueCount,
                    reconciliationCount,
                    pendingOutboxCount,
                    analyticsConsentEnabled,
                    preferredPrinterName,
                    lastSyncError
                ) {
                    DiagnosticRedactor.buildRedactedDiagnosticsBundle(
                        appVersionName = BuildConfig.VERSION_NAME,
                        appVersionCode = BuildConfig.VERSION_CODE,
                        androidSdkInt = Build.VERSION.SDK_INT,
                        isOnline = isOnline,
                        isOfflineMode = isOfflineMode,
                        pendingQueueCount = pendingQueueCount,
                        reconciliationCount = reconciliationCount,
                        pendingOutboxCount = pendingOutboxCount,
                        analyticsConsentEnabled = analyticsConsentEnabled,
                        preferredPrinterName = preferredPrinterName,
                        lastSyncError = lastSyncError,
                        recentAnalyticsEvents = PrivacySafeAnalyticsTracker.snapshotEvents()
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            PrivacySafeAnalyticsTracker.record(
                                type = AnalyticsEventType.DIAGNOSTICS_EXPORTED,
                                consentEnabled = analyticsConsentEnabled,
                                properties = mapOf("screen" to "about")
                            )
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Universal POS Diagnostics v${BuildConfig.VERSION_NAME}")
                                putExtra(Intent.EXTRA_TEXT, bundlePreview)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(shareIntent, "Share Redacted Diagnostics"))
                            }.onFailure {
                                diagnosticsNotice = "No share target available on this device."
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("about_share_diagnostics_button")
                    ) {
                        Icon(Icons.Filled.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(if (isSwahili) "Shiriki Uchunguzi" else "Diagnostics")
                    }
                    FilledTonalButton(
                        onClick = {
                            PrivacySafeAnalyticsTracker.record(
                                type = AnalyticsEventType.FEEDBACK_SUBMITTED,
                                consentEnabled = analyticsConsentEnabled,
                                properties = mapOf("screen" to "about")
                            )
                            val subject = Uri.encode("Universal POS Feedback (v${BuildConfig.VERSION_NAME})")
                            val body = Uri.encode("\n\n---\n$bundlePreview")
                            val mailIntent = Intent(Intent.ACTION_SENDTO).apply {
                                data = Uri.parse("mailto:support@altavox.space?subject=$subject&body=$body")
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(mailIntent, "Send Feedback"))
                            }.onFailure {
                                diagnosticsNotice = "Email app unavailable; use Diagnostics share instead."
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("about_send_feedback_button")
                    ) {
                        Icon(Icons.Filled.Feedback, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(if (isSwahili) "Tuma Maoni" else "Feedback")
                    }
                }
                diagnosticsNotice?.let { notice ->
                    Text(notice, style = MaterialTheme.typography.labelSmall, color = posColors.warning)
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, posColors.border)
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                TextButton(
                    onClick = { showTechnicalDetails = !showTechnicalDetails },
                    modifier = Modifier.fillMaxWidth().testTag("about_technical_details_toggle")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                if (showTechnicalDetails) "Hide technical details" else "Technical details",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "App version, device and security information",
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.mutedText
                            )
                        }
                        Icon(
                            if (showTechnicalDetails) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null,
                            tint = posColors.accentBlue
                        )
                    }
                }
                if (showTechnicalDetails) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                        HorizontalDivider(color = posColors.border)
                        InfoLine("Application", AppBrand.APP_NAME)
                        InfoLine("Platform", AppBrand.PLATFORM)
                        InfoLine("Version", "${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})")
                        InfoLine("Minimum Android", "API 26 · Android 8.0+")
                        if (deviceSessionId.isNotBlank()) InfoLine("Device session", deviceSessionId, monospace = true)
                        if (preferredPrinterName.isNotBlank()) InfoLine("Configured printer", preferredPrinterName)
                        HorizontalDivider(color = posColors.border)
                        Text("Storage security", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                AndroidKeystoreVault.getKeystoreStatusSummary(),
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = JetBrainsMonoFamily,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun InfoLine(label: String, value: String, monospace: Boolean = false) {
    val posColors = LocalPosColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            modifier = Modifier.weight(0.85f),
            style = MaterialTheme.typography.bodySmall,
            color = posColors.mutedText,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            value,
            modifier = Modifier.weight(1.15f),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            fontFamily = if (monospace) JetBrainsMonoFamily else MaterialTheme.typography.bodySmall.fontFamily,
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
