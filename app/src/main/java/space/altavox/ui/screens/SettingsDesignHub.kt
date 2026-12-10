package space.altavox.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun SettingsDesignHub(
    isSwahili: Boolean,
    onOpenInvoiceTemplates: () -> Unit,
    onOpenCreativeStudio: () -> Unit,
    onOpenCertificateStudio: () -> Unit,
    onOpenBusinessProfile: () -> Unit
) {
    val tr: (String, String) -> String = { sw, en -> if (isSwahili) sw else en }
    val destinations = listOf(
        DesignDestination(
            icon = Icons.AutoMirrored.Filled.ReceiptLong,
            title = tr("Templeti za ankara na risiti", "Invoice & receipt templates"),
            description = tr(
                "Miundo ya 58mm, 80mm na A4 kwa biashara hii.",
                "58mm, 80mm and A4 layouts for this business."
            ),
            onClick = onOpenInvoiceTemplates
        ),
        DesignDestination(
            icon = Icons.Filled.QrCode2,
            title = tr("Utambulisho wa QR", "QR identity"),
            description = tr(
                "Chagua muundo, rekebisha rangi na uhifadhi kwa biashara.",
                "Choose a design, adjust colors and save it for this business."
            ),
            onClick = onOpenCreativeStudio
        ),
        DesignDestination(
            icon = Icons.Filled.VerifiedUser,
            title = tr("Vyeti", "Certificates"),
            description = tr(
                "Mandhari za vyeti, uthibitishaji wa QR na PDF.",
                "Certificate themes, QR verification and PDF export."
            ),
            onClick = onOpenCertificateStudio
        ),
        DesignDestination(
            icon = Icons.Filled.Business,
            title = tr("Kadi ya biashara", "Business card"),
            description = tr(
                "Sasisha wasifu na ushiriki maelezo ya biashara.",
                "Update the profile and share your business details."
            ),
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
                    "Nyaraka na utambulisho wa biashara yako, sehemu moja.",
                    "Your business documents and identity, in one place."
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
private fun SettingsDesignDestinationRow(destination: DesignDestination) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = destination.onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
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
    val onClick: () -> Unit
)
