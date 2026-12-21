package space.altavox.ui.screens.whatsapp

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import space.altavox.data.whatsapp.WhatsAppNotificationTriggerCoordinator
import space.altavox.domain.whatsapp.WhatsAppSuppressionReason
import space.altavox.domain.whatsapp.WhatsAppTriggerEventType
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@Composable
fun WhatsAppAutoTriggerSettingsPanel(
    businessId: String,
    isSw: Boolean,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    var revision by remember(businessId) { mutableIntStateOf(0) }
    var phoneInput by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf(WhatsAppSuppressionReason.CUSTOMER_OPT_OUT) }

    val suppressed = remember(businessId, revision) {
        WhatsAppNotificationTriggerCoordinator.getSuppressionList(context, businessId)
    }
    val logs = remember(businessId, revision) {
        WhatsAppNotificationTriggerCoordinator.getTriggerLogs(context, businessId).take(10)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        if (isSw) "Vichochezi Otomatiki vya WhatsApp" else "Automatic WhatsApp Event Triggers",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    if (isSw) {
                        "Mauzo yaliyokamilika, risiti za malipo, na vikumbusho vya madeni vinafuata idhini ya mteja na orodha ya kuzuia (suppression list)."
                    } else {
                        "Completed sales, posted payment receipts, and debt reminders automatically respect customer opt-out, consent, and suppression lists."
                    },
                    style = MaterialTheme.typography.bodySmall
                )
                WhatsAppTriggerEventType.entries.forEach { evType ->
                    val enabled = remember(businessId, revision, evType) {
                        WhatsAppNotificationTriggerCoordinator.isEventEnabled(context, businessId, evType)
                    }
                    Surface(shape = RoundedCornerShape(8.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(evType.name.replace("_", " "), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                Text(evType.defaultTemplate, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall, color = LocalPosColors.current.mutedText)
                            }
                            Switch(
                                checked = enabled,
                                onCheckedChange = { checked ->
                                    WhatsAppNotificationTriggerCoordinator.setEventEnabled(context, businessId, evType, checked)
                                    revision++
                                    onNotify("${evType.name}: ${if (checked) "ON" else "OFF"}")
                                },
                                modifier = Modifier.testTag("wa_trigger_toggle_${evType.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }

        Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Text(
                        if (isSw) "Orodha ya Kuzuia (Suppression List)" else "Tenant Suppression List (Opt-Out)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedTextField(
                    value = phoneInput,
                    onValueChange = { phoneInput = it },
                    label = { Text(if (isSw) "Namba ya kuzuia (+2557...)" else "Suppress phone (+2557...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("wa_suppress_phone_input")
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WhatsAppSuppressionReason.entries.forEach { r ->
                        FilterChip(
                            selected = reason == r,
                            onClick = { reason = r },
                            label = { Text(r.name.replace("_", " "), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Button(
                    enabled = phoneInput.isNotBlank() && businessId.isNotBlank(),
                    onClick = {
                        WhatsAppNotificationTriggerCoordinator.addSuppression(context, businessId, phoneInput, reason)
                            .onSuccess {
                                phoneInput = ""
                                revision++
                                onNotify(if (isSw) "Namba imeongezwa kwenye orodha ya kuzuia." else "Phone added to suppression list.")
                            }
                            .onFailure { onNotify(it.message ?: "Invalid phone number.") }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("wa_suppress_add_button")
                ) {
                    Text(if (isSw) "Ongeza kwenye Suppression List" else "Add to Suppression List")
                }
                if (suppressed.isEmpty()) {
                    Text(
                        if (isSw) "Hakuna namba zilizozuiwa kwa biashara hii." else "No suppressed numbers recorded for this business.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalPosColors.current.mutedText
                    )
                } else {
                    suppressed.forEach { entry ->
                        Surface(shape = RoundedCornerShape(8.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("+${entry.normalizedPhoneDigits}", fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.SemiBold)
                                    Text(entry.reason.name, style = MaterialTheme.typography.labelSmall, color = LocalPosColors.current.mutedText)
                                }
                                IconButton(
                                    onClick = {
                                        WhatsAppNotificationTriggerCoordinator.removeSuppression(context, businessId, entry.normalizedPhoneDigits)
                                        revision++
                                        onNotify(if (isSw) "Namba imeondolewa kwenye orodha ya kuzuia." else "Removed from suppression list.")
                                    }
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Remove suppressed number")
                                }
                            }
                        }
                    }
                }
            }
        }

        Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (isSw) "Kumbukumbu za Vichochezi Halisi" else "Recent Auto-Trigger Log (Real Outcomes)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (logs.isEmpty()) {
                    Text(
                        if (isSw) "Hakuna tukio la WhatsApp lililorekodiwa bado." else "No WhatsApp trigger attempts recorded yet for this business.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalPosColors.current.mutedText
                    )
                } else {
                    logs.forEach { rec ->
                        Surface(shape = RoundedCornerShape(8.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${rec.eventType.name} • ${rec.recipientMasked}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    Text(rec.status, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                                Text(rec.detail.ifBlank { rec.templateName }, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall, color = LocalPosColors.current.mutedText)
                            }
                        }
                    }
                }
            }
        }
    }
}
