package space.altavox.ui.screens.whatsapp

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import space.altavox.domain.whatsapp.WaAdminActionType
import space.altavox.domain.whatsapp.WaCatalogItemSnapshot
import space.altavox.domain.whatsapp.WhatsAppCommerceAndBillingEngine
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@Composable
fun WhatsAppCommerceAndAiPanel(
    businessId: String,
    catalog: List<WaCatalogItemSnapshot>,
    isSw: Boolean
) {
    var query by remember { mutableStateOf("") }
    var aiReply by remember { mutableStateOf("") }
    var escalated by remember { mutableStateOf(false) }

    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(if (isSw) "Msaidizi wa AI & Biashara ya WhatsApp" else "Grounded AI Sales Assistant & Catalog", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Text(
                if (isSw) {
                    "Inasoma bidhaa ${catalog.size} halisi za biashara hii pekee. Hairuhusiwi kubuni bei, stoo, au kuidhinisha refunds."
                } else {
                    "Grounded strictly in ${catalog.size} live tenant product record(s). Never invents prices/stock or approves refunds."
                },
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(if (isSw) "Uliza bei au stoo ya bidhaa" else "Ask product price or stock") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("wa_ai_query_input")
            )
            Button(
                enabled = query.isNotBlank(),
                onClick = {
                    val res = WhatsAppCommerceAndBillingEngine.answerProductQueryGrounded(
                        tenantId = businessId,
                        query = query,
                        catalog = catalog,
                        businessHours = "",
                        paymentMethodsSummary = "M-Pesa, Airtel Money, Tigo Pesa, Cash"
                    )
                    aiReply = res.replyText
                    escalated = res.escalateToHuman
                },
                modifier = Modifier.fillMaxWidth().testTag("wa_ai_ask_button")
            ) {
                Text(if (isSw) "Kagua Majibu Halisi" else "Test Grounded Reply")
            }
            if (aiReply.isNotBlank()) {
                Surface(shape = RoundedCornerShape(8.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(aiReply, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.bodySmall)
                        if (escalated) {
                            Text(
                                if (isSw) "Imeelekezwa kwa mhudumu wa binadamu." else "Flagged for human agent handover.",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WhatsAppPaymentSecurityCard(isSw: Boolean) {
    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.ShoppingCart, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(if (isSw) "Usalama wa Malipo & Media" else "Verified Payments & Media Security", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Text(
                if (isSw) {
                    "Arifa za malipo (M-Pesa, Airtel Money, Tigo Pesa) hutumwa tu baada ya callback iliyothibitishwa na seva — kamwe si kutokana na ujumbe wa mteja."
                } else {
                    "Payment notifications (M-Pesa, Airtel Money, Tigo Pesa) require verified provider callbacks — never customer WhatsApp text claims."
                },
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                "Media rules: JPEG/PNG ≤ 5MB, PDF ≤ 20MB, OGG/MP3/MP4 ≤ 16MB • magic-byte checked • executable extensions blocked • private signed URLs only.",
                fontFamily = JetBrainsMonoFamily,
                style = MaterialTheme.typography.labelSmall,
                color = LocalPosColors.current.mutedText
            )
        }
    }
}

@Composable
fun WhatsAppPlatformAdminCard(isSw: Boolean) {
    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(if (isSw) "Udhibiti wa Platform Admin (Dual Approval)" else "Platform Admin Control Center", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Text(
                if (isSw) {
                    "Hatua nyeti zinahitaji idhini ya admin wa pili kabla ya kutekelezwa na seva."
                } else {
                    "Sensitive actions require two-admin approval and server-authoritative audit records."
                },
                style = MaterialTheme.typography.bodySmall
            )
            WaAdminActionType.entries.forEach { action ->
                Surface(shape = RoundedCornerShape(8.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(action.name, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall)
                        Text(
                            if (action.requiresDualApproval) "DUAL APPROVAL" else "SINGLE ADMIN",
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (action.requiresDualApproval) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}
