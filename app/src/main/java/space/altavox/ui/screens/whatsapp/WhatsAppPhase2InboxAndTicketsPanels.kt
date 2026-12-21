package space.altavox.ui.screens.whatsapp

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PersonSearch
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import space.altavox.data.remote.WhatsAppCloudClient
import space.altavox.domain.whatsapp.IdentityChannel
import space.altavox.domain.whatsapp.WhatsAppLifecycleAndOperationsEngine
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@Composable
fun WhatsAppMultiAgentInboxPanel(isSw: Boolean) {
    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Groups, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(if (isSw) "Kikasha cha Pamoja (Multi-Agent)" else "Shared Multi-Agent Workspace", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Text(
                if (isSw) {
                    "Kila mazungumzo yana lock ya wakala kuzuia majibu yanayokinzana na inazima AI mara wakala anapochukua mazungumzo."
                } else {
                    "Conversation locking prevents two agents from replying simultaneously, and human takeover automatically pauses AI auto-replies."
                },
                style = MaterialTheme.typography.bodySmall
            )
            Surface(shape = RoundedCornerShape(8.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                Text(
                    if (isSw) {
                        "Hakuna mazungumzo yaliyothibitishwa kutoka kwa webhook bado. Unganisha whatsappMetaWebhook na WHATSAPP_APP_SECRET ili kupokea ujumbe halisi."
                    } else {
                        "No verified inbound conversations yet. Deploy and subscribe whatsappMetaWebhook with WHATSAPP_APP_SECRET to populate live threads."
                    },
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Text(
                "Statuses: QUEUED → SUBMITTED → SENT → DELIVERED → READ | FAILED | UNKNOWN",
                fontFamily = JetBrainsMonoFamily,
                style = MaterialTheme.typography.labelSmall,
                color = LocalPosColors.current.mutedText
            )
        }
    }
}

@Composable
fun WhatsAppSupportTicketsPanel(
    businessId: String,
    isSw: Boolean,
    onNotify: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var subject by remember { mutableStateOf("") }
    var lastTicketResult by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.ConfirmationNumber, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(if (isSw) "Tiketi za Huduma kwa Wateja & SLA" else "Customer Support Ticketing & SLA", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Text(
                "NEW → OPEN → ASSIGNED → WAITING_FOR_CUSTOMER → ESCALATED → RESOLVED → CLOSED",
                fontFamily = JetBrainsMonoFamily,
                style = MaterialTheme.typography.labelSmall,
                color = LocalPosColors.current.mutedText
            )
            OutlinedTextField(
                value = subject,
                onValueChange = { subject = it },
                label = { Text(if (isSw) "Mada ya tiketi mpya" else "New ticket subject") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("wa_ticket_subject_input")
            )
            Button(
                enabled = !busy && subject.isNotBlank() && businessId.isNotBlank(),
                onClick = {
                    busy = true
                    scope.launch {
                        val res = WhatsAppCloudClient.upsertTicket(businessId, subject)
                        busy = false
                        val msg = res.fold(
                            onSuccess = {
                                subject = ""
                                "Ticket created on server: $it"
                            },
                            onFailure = { it.message ?: "Ticket creation requires live Cloud Functions." }
                        )
                        lastTicketResult = msg
                        onNotify(msg)
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("wa_create_ticket_button")
            ) {
                Text(if (busy) (if (isSw) "Inaunda…" else "Creating…") else (if (isSw) "Unda Tiketi kwenye Seva" else "Create Support Ticket"))
            }
            if (lastTicketResult.isNotBlank()) {
                Text(lastTicketResult, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
fun WhatsAppIdentityNormalizerCard(isSw: Boolean) {
    var rawPhone by remember { mutableStateOf("") }
    val normalized = remember(rawPhone) {
        WhatsAppLifecycleAndOperationsEngine.normalizeIdentityHandle(IdentityChannel.WHATSAPP, rawPhone)
    }
    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.PersonSearch, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(if (isSw) "Utambulisho wa Omnichannel (E.164)" else "Omnichannel Identity Guard (E.164)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            OutlinedTextField(
                value = rawPhone,
                onValueChange = { rawPhone = it },
                label = { Text(if (isSw) "Kagua namba (mf. 0754...)" else "Normalize phone (e.g. 0754...)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                if (rawPhone.isBlank()) (if (isSw) "Weka namba kukagua muundo wa E.164." else "Enter a phone number to normalize and match across channels.")
                else "E.164: ${normalized ?: "INVALID"}",
                fontFamily = JetBrainsMonoFamily,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
