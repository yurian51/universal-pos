package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.security.AndroidKeystoreVault
import com.example.domain.model.AppBrand
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalPosColors

@Composable
fun AboutScreen(
    deviceSessionId: String = "",
    preferredPrinterName: String = ""
) {
    val uriHandler = LocalUriHandler.current
    val posColors = LocalPosColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Clean text-based developer identity (no invented logo)
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, posColors.accentBlue.copy(alpha = 0.25f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = posColors.accentBlueContainer
                ) {
                    Text(
                        text = AppBrand.DEVELOPER_NAME.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        color = posColors.accentBlue,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = AppBrand.APP_NAME.uppercase(),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = AppBrand.DEVELOPER_ATTRIBUTION,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.testTag("about_developer_attribution")
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clickable { uriHandler.openUri(AppBrand.OFFICIAL_WEBSITE) }
                        .padding(vertical = 4.dp)
                        .testTag("about_website_link")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Language,
                        contentDescription = "Official Website",
                        tint = posColors.accentBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = AppBrand.OFFICIAL_WEBSITE,
                        style = MaterialTheme.typography.bodyMedium,
                        color = posColors.accentBlue,
                        textDecoration = TextDecoration.Underline,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "Open website",
                        tint = posColors.accentBlue,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Application Information", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                HorizontalDivider()
                InfoLine("Application", AppBrand.APP_NAME)
                InfoLine("Developer", AppBrand.DEVELOPER_NAME)
                InfoLine("Official Website", AppBrand.OFFICIAL_WEBSITE)
                InfoLine("Platform", AppBrand.PLATFORM)
                InfoLine("Package ID", AppBrand.PACKAGE_ID)
                InfoLine("Version", "${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})")
                InfoLine("Minimum Android SDK", "API 26 (Android 8.0)")
                if (deviceSessionId.isNotBlank()) {
                    InfoLine("Device Session ID", deviceSessionId)
                }
                if (preferredPrinterName.isNotBlank()) {
                    InfoLine("Configured Printer", preferredPrinterName)
                }
            }
        }

        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Security, contentDescription = null, tint = posColors.success)
                    Text("Security & Storage Architecture", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = AndroidKeystoreVault.getKeystoreStatusSummary(),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = JetBrainsMonoFamily
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = posColors.accentBlue, modifier = Modifier.size(16.dp))
                    Text(
                        text = "Zero-trust Firebase tenant isolation, offline-first Room v3 outbox, and hardware-backed encryption.",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                }
            }
        }

        Button(
            onClick = { uriHandler.openUri(AppBrand.OFFICIAL_WEBSITE) },
            modifier = Modifier.fillMaxWidth().testTag("open_altavox_website_button")
        ) {
            Icon(Icons.Filled.Language, contentDescription = null)
            Spacer(Modifier.size(8.dp))
            Text("Visit Official Altavox Tech Website (${AppBrand.OFFICIAL_WEBSITE})")
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = LocalPosColors.current.mutedText)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}
