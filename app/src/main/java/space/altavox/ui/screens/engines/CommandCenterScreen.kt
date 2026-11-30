package space.altavox.ui.screens.engines

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.ConversationChannel
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.TeamMessage
import space.altavox.ui.EngineUiState
import space.altavox.ui.EngineViewModelDelegate
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.LocalPosColors

@Composable
fun CommandCenterScreen(
    posState: PosUiState,
    engineState: EngineUiState,
    engineDelegate: EngineViewModelDelegate,
    onOpenLinkedEntity: (String, String) -> Unit = { _, _ -> }
) {
    val posColors = LocalPosColors.current
    val canChat = posState.hasPermission(PosPermission.USE_COMMAND_CENTER)
    val currentUid = posState.userProfile?.userId ?: ""
    val tz = posState.activeBusiness?.timezone ?: "Africa/Dar_es_Salaam"

    var messageBody by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<TeamMessage?>(null) }
    var linkedType by remember { mutableStateOf("") }
    var linkedId by remember { mutableStateOf("") }
    var showCreateChannel by remember { mutableStateOf(false) }

    LaunchedEffect(posState.activeBusiness?.id) {
        if (!posState.activeBusiness?.id.isNullOrBlank()) {
            engineDelegate.ensureCommandCenterChannels()
        }
    }

    val channels = engineState.conversations.ifEmpty {
        listOf(
            ConversationChannel(id = "ch_general", name = "General Operations", channelType = "GROUP", topic = "Daily store & cash handoffs"),
            ConversationChannel(id = "ch_alerts", name = "Operational Alerts", channelType = "ALERTS", topic = "Profit protection & stock notices"),
            ConversationChannel(id = "ch_branch", name = "Branch Dispatch", channelType = "BRANCH", topic = "Inter-branch stock & staff dispatch")
        )
    }
    val activeChannel = channels.firstOrNull { it.id == engineState.activeConversationId } ?: channels.first()
    val channelMessages = engineState.teamMessages.filter { it.conversationId == activeChannel.id }
    val pinnedMessages = channelMessages.filter { it.isPinned }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        val isSplit = maxWidth >= 760.dp
        if (isSplit) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    modifier = Modifier.width(248.dp).fillMaxHeight(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, posColors.border)
                ) {
                    ChannelSidebarList(
                        channels = channels,
                        activeId = activeChannel.id,
                        onSelect = { engineDelegate.selectConversation(it) },
                        onNewChannel = { showCreateChannel = true }
                    )
                }
                Surface(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, posColors.border)
                ) {
                    ChatThreadPane(
                        channel = activeChannel,
                        messages = channelMessages,
                        pinnedMessages = pinnedMessages,
                        currentUid = currentUid,
                        tz = tz,
                        canChat = canChat,
                        messageBody = messageBody,
                        onMessageBodyChange = { messageBody = it },
                        replyTarget = replyTarget,
                        onClearReply = { replyTarget = null },
                        linkedType = linkedType,
                        linkedId = linkedId,
                        onClearLink = { linkedType = ""; linkedId = "" },
                        onAttachSaleRef = {
                            val latest = posState.sales.firstOrNull()
                            if (latest != null) {
                                linkedType = "SALE"
                                linkedId = latest.receiptNumber
                            }
                        },
                        onAttachAlertRef = {
                            val topAlert = engineState.evaluatedRiskAlerts.firstOrNull()
                            if (topAlert != null) {
                                linkedType = "RISK_ALERT"
                                linkedId = topAlert.title
                            }
                        },
                        onSend = {
                            if (messageBody.isNotBlank()) {
                                engineDelegate.sendCommandMessage(
                                    body = messageBody.trim(),
                                    replyToId = replyTarget?.id ?: "",
                                    replyPreview = replyTarget?.body?.take(60) ?: "",
                                    linkedEntityType = linkedType,
                                    linkedEntityId = linkedId
                                )
                                messageBody = ""
                                replyTarget = null
                                linkedType = ""
                                linkedId = ""
                            }
                        },
                        onAskPosBot = {
                            engineDelegate.sendCommandMessage("@PosBot Daily brief")
                        },
                        onReply = { replyTarget = it },
                        onToggleLike = { engineDelegate.toggleMessageReaction(it, "👍", false) },
                        onTogglePin = { engineDelegate.toggleMessageReaction(it, null, true) },
                        onOpenLinkedEntity = onOpenLinkedEntity
                    )
                }
            }
        } else {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    channels.forEach { ch ->
                        FilterChip(
                            selected = ch.id == activeChannel.id,
                            onClick = { engineDelegate.selectConversation(ch.id) },
                            label = { Text("#${ch.name}", maxLines = 1) },
                            modifier = Modifier.testTag("channel_chip_${ch.id}")
                        )
                    }
                    OutlinedButton(
                        onClick = { showCreateChannel = true },
                        modifier = Modifier.testTag("new_channel_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "New channel", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Channel")
                    }
                }
                Surface(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, posColors.border)
                ) {
                    ChatThreadPane(
                        channel = activeChannel,
                        messages = channelMessages,
                        pinnedMessages = pinnedMessages,
                        currentUid = currentUid,
                        tz = tz,
                        canChat = canChat,
                        messageBody = messageBody,
                        onMessageBodyChange = { messageBody = it },
                        replyTarget = replyTarget,
                        onClearReply = { replyTarget = null },
                        linkedType = linkedType,
                        linkedId = linkedId,
                        onClearLink = { linkedType = ""; linkedId = "" },
                        onAttachSaleRef = {
                            val latest = posState.sales.firstOrNull()
                            if (latest != null) {
                                linkedType = "SALE"
                                linkedId = latest.receiptNumber
                            }
                        },
                        onAttachAlertRef = {
                            val topAlert = engineState.evaluatedRiskAlerts.firstOrNull()
                            if (topAlert != null) {
                                linkedType = "RISK_ALERT"
                                linkedId = topAlert.title
                            }
                        },
                        onSend = {
                            if (messageBody.isNotBlank()) {
                                engineDelegate.sendCommandMessage(
                                    body = messageBody.trim(),
                                    replyToId = replyTarget?.id ?: "",
                                    replyPreview = replyTarget?.body?.take(60) ?: "",
                                    linkedEntityType = linkedType,
                                    linkedEntityId = linkedId
                                )
                                messageBody = ""
                                replyTarget = null
                                linkedType = ""
                                linkedId = ""
                            }
                        },
                        onAskPosBot = {
                            engineDelegate.sendCommandMessage("@PosBot Daily brief")
                        },
                        onReply = { replyTarget = it },
                        onToggleLike = { engineDelegate.toggleMessageReaction(it, "👍", false) },
                        onTogglePin = { engineDelegate.toggleMessageReaction(it, null, true) },
                        onOpenLinkedEntity = onOpenLinkedEntity
                    )
                }
            }
        }
    }

    if (showCreateChannel) {
        var chName by remember { mutableStateOf("") }
        var chType by remember { mutableStateOf("GROUP") }
        var chTopic by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateChannel = false },
            title = { Text("Create Team Channel") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = chName,
                        onValueChange = { chName = it },
                        label = { Text("Channel Name*") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("channel_name_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("GROUP", "BRANCH", "DM", "ALERTS").forEach { t ->
                            FilterChip(selected = chType == t, onClick = { chType = t }, label = { Text(t) })
                        }
                    }
                    OutlinedTextField(
                        value = chTopic,
                        onValueChange = { chTopic = it },
                        label = { Text("Topic / Purpose") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = chName.isNotBlank(),
                    onClick = {
                        engineDelegate.createChannel(chName.trim(), chType, chTopic.trim())
                        showCreateChannel = false
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateChannel = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ChannelSidebarList(
    channels: List<ConversationChannel>,
    activeId: String,
    onSelect: (String) -> Unit,
    onNewChannel: () -> Unit
) {
    val posColors = LocalPosColors.current
    Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Forum, contentDescription = null, tint = posColors.accentBlue, modifier = Modifier.size(18.dp))
                Text("Command Center", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = onNewChannel, modifier = Modifier.testTag("sidebar_new_channel_button")) {
                Icon(Icons.Filled.Add, contentDescription = "Create channel")
            }
        }
        channels.forEach { ch ->
            val selected = ch.id == activeId
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (selected) posColors.accentBlueContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(ch.id) }
                    .testTag("channel_row_${ch.id}")
            ) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("#${ch.name}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                        Text(ch.channelType, style = MaterialTheme.typography.labelSmall, color = posColors.accentBlue)
                    }
                    Text(
                        text = ch.lastMessagePreview.ifBlank { ch.topic.ifBlank { "No messages yet" } },
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatThreadPane(
    channel: ConversationChannel,
    messages: List<TeamMessage>,
    pinnedMessages: List<TeamMessage>,
    currentUid: String,
    tz: String,
    canChat: Boolean,
    messageBody: String,
    onMessageBodyChange: (String) -> Unit,
    replyTarget: TeamMessage?,
    onClearReply: () -> Unit,
    linkedType: String,
    linkedId: String,
    onClearLink: () -> Unit,
    onAttachSaleRef: () -> Unit,
    onAttachAlertRef: () -> Unit,
    onSend: () -> Unit,
    onAskPosBot: () -> Unit,
    onReply: (TeamMessage) -> Unit,
    onToggleLike: (TeamMessage) -> Unit,
    onTogglePin: (TeamMessage) -> Unit,
    onOpenLinkedEntity: (String, String) -> Unit
) {
    val posColors = LocalPosColors.current
    Column(Modifier.fillMaxSize()) {
        // Channel Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("#${channel.name}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (channel.topic.isNotBlank()) {
                    Text(channel.topic, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                }
            }
            OutlinedButton(
                enabled = canChat,
                onClick = onAskPosBot,
                modifier = Modifier.testTag("ask_posbot_button")
            ) {
                Icon(Icons.Filled.SmartToy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("@PosBot Brief")
            }
        }

        // Pinned banner
        if (pinnedMessages.isNotEmpty()) {
            val topPin = pinnedMessages.last()
            Surface(
                color = posColors.accentBlueContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                shape = RoundedCornerShape(8.dp)
            ) {
                Row(
                    Modifier.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.PushPin, contentDescription = null, tint = posColors.accentBlue, modifier = Modifier.size(14.dp))
                    Text(
                        text = "Pinned (${pinnedMessages.size}): ${topPin.senderName}: ${topPin.body}",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                }
            }
        }

        // Message stream
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = "No messages in #${channel.name} yet. Tap '@PosBot Brief' or start a shift handoff thread below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = posColors.mutedText
                        )
                    }
                }
            }
            items(messages, key = { it.id }) { msg ->
                val isMine = msg.senderUid == currentUid && !msg.isBotResponse
                val bubbleBg = when {
                    msg.isBotResponse -> posColors.accentBlueContainer.copy(alpha = 0.65f)
                    isMine -> posColors.chatBubbleOutgoing
                    else -> posColors.chatBubbleIncoming
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = bubbleBg,
                        border = BorderStroke(1.dp, posColors.border),
                        modifier = Modifier.widthIn(max = 460.dp)
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${msg.senderName} • ${msg.senderRole}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (msg.isBotResponse) posColors.accentBlue else MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = MoneyFormatter.formatTimestamp(msg.createdAt, tz),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText
                                )
                            }
                            if (msg.replyPreview.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
                                ) {
                                    Text(
                                        text = "Reply: ${msg.replyPreview}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = posColors.mutedText,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(msg.body, style = MaterialTheme.typography.bodyMedium)
                            if (msg.linkedEntityType.isNotBlank() && msg.linkedEntityId.isNotBlank()) {
                                FilterChip(
                                    selected = true,
                                    onClick = { onOpenLinkedEntity(msg.linkedEntityType, msg.linkedEntityId) },
                                    label = { Text("${msg.linkedEntityType}: ${msg.linkedEntityId}", style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (msg.reactionsSummary.isNotBlank()) {
                                    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surface) {
                                        Text(msg.reactionsSummary, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                    }
                                }
                                if (msg.isPinned) {
                                    Text("Pinned", style = MaterialTheme.typography.labelSmall, color = posColors.accentBlue)
                                }
                                Spacer(Modifier.weight(1f))
                                IconButton(onClick = { onToggleLike(msg) }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Filled.ThumbUp, contentDescription = "React thumbs up", modifier = Modifier.size(16.dp))
                                }
                                IconButton(onClick = { onReply(msg) }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = "Reply to message", modifier = Modifier.size(16.dp))
                                }
                                IconButton(onClick = { onTogglePin(msg) }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Filled.PushPin, contentDescription = "Pin message", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Composer Strip
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (replyTarget != null || linkedId.isNotBlank()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (replyTarget != null) {
                        FilterChip(selected = true, onClick = onClearReply, label = { Text("Replying: ${replyTarget.senderName} ×") })
                    }
                    if (linkedId.isNotBlank()) {
                        FilterChip(selected = true, onClick = onClearLink, label = { Text("Attached $linkedType:$linkedId ×") })
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = false, onClick = onAttachSaleRef, label = { Text("+ Link Last Receipt") })
                    FilterChip(selected = false, onClick = onAttachAlertRef, label = { Text("+ Link Risk Alert") })
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = messageBody,
                    onValueChange = onMessageBodyChange,
                    enabled = canChat,
                    placeholder = { Text(if (canChat) "Message #${channel.name} or mention @PosBot..." else "USE_COMMAND_CENTER permission required") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("command_message_input")
                )
                IconButton(
                    enabled = canChat && messageBody.isNotBlank(),
                    onClick = onSend,
                    modifier = Modifier.testTag("command_send_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send message", tint = posColors.accentBlue)
                }
            }
        }
    }
}
