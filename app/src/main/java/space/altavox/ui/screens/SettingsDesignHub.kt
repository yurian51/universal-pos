package space.altavox.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import space.altavox.domain.model.Business
import space.altavox.ui.components.BusinessLogoBadge
import space.altavox.ui.theme.BrandDeepGreen
import space.altavox.ui.theme.BrandThemeEngine
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsDesignHub(
    isSwahili: Boolean,
    onOpenInvoiceTemplates: () -> Unit,
    onOpenCreativeStudio: () -> Unit,
    onOpenCertificateStudio: () -> Unit,
    onOpenBusinessProfile: () -> Unit,
    business: Business? = null,
    canManageSettings: Boolean = false,
    onUpdateBusiness: (Business) -> Unit = {}
) {
    val tr: (String, String) -> String = { sw, en -> if (isSwahili) sw else en }
    val posColors = LocalPosColors.current
    val activeAccentHex = business?.invoiceAccentColorHex.orEmpty()
    val normalizedAccent = BrandThemeEngine.normalizeHex(activeAccentHex)

    val destinations = listOf(
        DesignDestination(
            icon = Icons.AutoMirrored.Filled.ReceiptLong,
            title = tr("Templeti za ankara na risiti", "Invoice & receipt templates"),
            description = tr(
                "Miundo ya 58mm, 80mm na A4 kwa biashara hii.",
                "58mm, 80mm and A4 layouts for this business."
            ),
            testTag = "design_dest_invoice_templates",
            onClick = onOpenInvoiceTemplates
        ),
        DesignDestination(
            icon = Icons.Filled.QrCode2,
            title = tr("Utambulisho wa QR", "QR identity"),
            description = tr(
                "Chagua muundo, rekebisha rangi na uhifadhi kwa biashara.",
                "Choose a design, adjust colors and save it for this business."
            ),
            testTag = "design_dest_qr_identity",
            onClick = onOpenCreativeStudio
        ),
        DesignDestination(
            icon = Icons.Filled.VerifiedUser,
            title = tr("Vyeti", "Certificates"),
            description = tr(
                "Mandhari za vyeti, uthibitishaji wa QR na PDF.",
                "Certificate themes, QR verification and PDF export."
            ),
            testTag = "design_dest_certificates",
            onClick = onOpenCertificateStudio
        ),
        DesignDestination(
            icon = Icons.Filled.Business,
            title = tr("Kadi ya biashara", "Business card"),
            description = tr(
                "Sasisha wasifu na ushiriki maelezo ya biashara.",
                "Update the profile and share your business details."
            ),
            testTag = "design_dest_business_card",
            onClick = onOpenBusinessProfile
        )
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                tr("Muundo na utambulisho", "Design & identity"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                tr(
                    "Rangi ya chapa, nembo na muonekano wa risiti huathiri programu nzima mara moja.",
                    "Brand color, logo and receipt settings take live effect across the entire app."
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Live Brand Identity Preview Card
        if (business != null) {
            Card(
                modifier = Modifier.fillMaxWidth().testTag("design_identity_preview_card"),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                shape = RoundedCornerShape(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BusinessLogoBadge(
                        logoBase64 = business.logoBase64,
                        businessName = business.name,
                        logoUrl = business.logoUrl,
                        sizeDp = 52.dp
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = business.name.ifBlank { tr("Biashara Yako", "Your Business") },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        val activePresetLabel = BrandThemeEngine.BRAND_COLOR_PRESETS
                            .firstOrNull {
                                (it.hex.isEmpty() && normalizedAccent.isEmpty()) ||
                                    (it.hex.isNotEmpty() && BrandThemeEngine.normalizeHex(it.hex) == normalizedAccent)
                            }?.label(isSwahili) ?: normalizedAccent.ifBlank { tr("Kijani Asili", "Universal Green") }
                        Text(
                            text = "${business.invoiceTemplateStyle.replace('_', ' ')} • ${business.printerWidthMm}mm • $activePresetLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = posColors.mutedText
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Text(
                            text = tr("HAI", "LIVE"),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Brand Accent Color Swatch Picker (real immediate effect on UniversalPosTheme + invoices)
            Card(
                modifier = Modifier.fillMaxWidth().testTag("design_accent_picker_card"),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                tr("Rangi ya Chapa (Programu & Risiti)", "Brand Accent Color (App & Receipts)"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                tr(
                                    "Chagua rangi ili kubadilisha vitufe, kichwa na ankara mara moja.",
                                    "Tap a color to update buttons, headers and invoices immediately."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = posColors.mutedText
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BrandThemeEngine.BRAND_COLOR_PRESETS.forEach { preset ->
                            val swatchColor = BrandThemeEngine.parseHexColor(preset.hex) ?: BrandDeepGreen
                            val isSelected = (preset.hex.isEmpty() && normalizedAccent.isEmpty()) ||
                                (preset.hex.isNotEmpty() && BrandThemeEngine.normalizeHex(preset.hex) == normalizedAccent)
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(
                                        width = if (isSelected) 3.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.onSurface
                                        else MaterialTheme.colorScheme.outlineVariant,
                                        shape = CircleShape
                                    )
                                    .clickable(enabled = canManageSettings, role = Role.Button) {
                                        onUpdateBusiness(business.copy(invoiceAccentColorHex = preset.hex))
                                    }
                                    .semantics {
                                        contentDescription = preset.label(isSwahili)
                                    }
                                    .testTag("design_accent_swatch_${preset.id}")
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = BrandThemeEngine.onColorFor(swatchColor),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Quick Receipt & QR Identity Toggles
            Card(
                modifier = Modifier.fillMaxWidth().testTag("design_identity_toggles_card"),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    DesignIdentityToggleRow(
                        title = tr("Onyesha nembo kwenye risiti", "Show logo on receipts"),
                        subtitle = tr("Weka nembo ya biashara juu ya risiti na ankara.", "Print your business logo at the top of receipts and invoices."),
                        checked = business.showLogoOnReceipt,
                        enabled = canManageSettings,
                        testTag = "design_toggle_receipt_logo",
                        onCheckedChange = { onUpdateBusiness(business.copy(showLogoOnReceipt = it)) }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                    )
                    DesignIdentityToggleRow(
                        title = tr("Onyesha msimbo wa QR kwenye risiti", "Show QR code on receipts"),
                        subtitle = tr("Ongeza QR ya uthibitishaji wa risiti kiotomatiki.", "Include a verification QR code automatically on receipts."),
                        checked = business.showQrOnReceipt,
                        enabled = canManageSettings,
                        testTag = "design_toggle_receipt_qr",
                        onCheckedChange = { onUpdateBusiness(business.copy(showQrOnReceipt = it)) }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                    )
                    DesignIdentityToggleRow(
                        title = tr("Weka nembo katikati ya QR", "Embed logo inside QR code"),
                        subtitle = tr("Tumia nembo ya duka katikati ya QR za utambulisho.", "Center your store emblem inside branded QR codes."),
                        checked = business.showLogoOnQr,
                        enabled = canManageSettings,
                        testTag = "design_toggle_qr_logo",
                        onCheckedChange = { onUpdateBusiness(business.copy(showLogoOnQr = it)) }
                    )
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column {
                destinations.forEachIndexed { index, destination ->
                    SettingsDesignDestinationRow(destination)
                    if (index < destinations.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 68.dp, end = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DesignIdentityToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(enabled = enabled, role = Role.Switch) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SettingsDesignDestinationRow(destination: DesignDestination) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(role = Role.Button, onClick = destination.onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(destination.testTag),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.secondaryContainer
        ) {
            Icon(
                imageVector = destination.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(10.dp).size(22.dp)
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(destination.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(destination.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            imageVector = Icons.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private data class DesignDestination(
    val icon: ImageVector,
    val title: String,
    val description: String,
    val testTag: String,
    val onClick: () -> Unit
)
