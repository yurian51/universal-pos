package space.altavox.ui.screens.engines

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
    onOpenLinkedEntity: (String, String) -> Unit = { _, _ -> },
    requestedConversationId: String? = null,
    onConversationRequestConsumed: () -> Unit = {},
    onVisibleConversationChanged: (String?) -> Unit = {}
) {
    val posColors = LocalPosColors.current
    val canChat = posState.hasPermission(PosPermission.USE_COMMAND_CENTER)
    val currentUid = posState.userProfile?.userId ?: posState.activeMember?.userId.orEmpty()
    val isSw = posState.language == "sw"
    val tz = posState.activeBusiness?.timezone ?: "Africa/Dar_es_Salaam"
    val memberNames = remember(posState.members, posState.activeBusiness?.ownerId, isSw) {
        val activeNames = posState.members.asSequence()
            .filter { member ->
                member.isActive && member.userId.isNotBlank() && (
                    member.role in setOf("PLATFORM_SUPER_ADMIN", "ORGANIZATION_OWNER", "BUSINESS_OWNER", "SUPER_ADMIN") ||
                        PosPermission.USE_COMMAND_CENTER.name in member.permissions
                    )
            }
            .associate { member ->
                member.userId to member.displayName.ifBlank { member.email }.ifBlank {
                    if (isSw) "Mwenzi wa kazi" else "Teammate"
                }
            }
        val ownerId = posState.activeBusiness?.ownerId.orEmpty()
        if (ownerId.isBlank() || ownerId in activeNames) activeNames
        else activeNames + (ownerId to if (isSw) "Mmiliki wa biashara" else "Business owner")
    }
    val directMessageRecipients = remember(memberNames, currentUid) {
        memberNames.entries
            .filter { it.key != currentUid }
            .map { it.key to it.value }
            .sortedBy { it.second.lowercase() }
    }

    var messageBody by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<TeamMessage?>(null) }
    var linkedType by remember { mutableStateOf("") }
    var linkedId by remember { mutableStateOf("") }
    var showCreateChannel by remember { mutableStateOf(false) }
    var mobileConversationId by rememberSaveable(posState.activeBusiness?.id) { mutableStateOf<String?>(null) }
    var pendingCreatedChannel by remember(posState.activeBusiness?.id) { mutableStateOf<ConversationChannel?>(null) }

    fun openCreatedChannel(
        id: String,
        name: String,
        type: String,
        topic: String,
        memberUids: List<String>
    ) {
        val business = posState.activeBusiness ?: return
        pendingCreatedChannel = ConversationChannel(
            id = id,
            businessId = business.id,
            ownerId = business.ownerId,
            memberUids = memberUids.filter(String::isNotBlank).distinct().sorted(),
            name = name.take(100),
            channelType = type,
            branchId = posState.activeBranch?.id.orEmpty(),
            topic = topic.take(180)
        )
        mobileConversationId = id
    }

    LaunchedEffect(posState.activeBusiness?.id, canChat) {
        if (canChat && !posState.activeBusiness?.id.isNullOrBlank()) {
            engineDelegate.ensureCommandCenterChannels()
        }
    }
    LaunchedEffect(requestedConversationId) {
        val requestedId = requestedConversationId?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        if (canChat) {
            mobileConversationId = requestedId
            engineDelegate.selectConversation(requestedId)
        }
        onConversationRequestConsumed()
    }

    LaunchedEffect(engineState.conversations, pendingCreatedChannel?.id) {
        val pendingId = pendingCreatedChannel?.id ?: return@LaunchedEffect
        if (engineState.conversations.any { it.id == pendingId }) pendingCreatedChannel = null
    }
    val channels = (engineState.conversations + listOfNotNull(pendingCreatedChannel))
        .distinctBy { it.id }
        .ifEmpty {
            listOf(
                ConversationChannel(id = "ch_general", name = "General Operations", channelType = "GROUP", topic = "Daily store & cash handoffs"),
                ConversationChannel(id = "ch_alerts", name = "Operational Alerts", channelType = "ALERTS", topic = "Profit protection & stock notices"),
                ConversationChannel(id = "ch_branch", name = "Branch Dispatch", channelType = "BRANCH", topic = "Inter-branch stock & staff dispatch")
            )
        }
    val activeChannel = channels.firstOrNull { it.id == engineState.activeConversationId } ?: channels.first()
    val activeChannelTitle = conversationDisplayTitle(activeChannel, currentUid, memberNames, isSw)
    val onToggleMute: (ConversationChannel) -> Unit = { channel ->
        engineDelegate.setConversationMuted(channel, channel.id !in engineState.mutedConversationIds)
    }
    val channelMessages = engineState.teamMessages.filter { it.conversationId == activeChannel.id }
    val pinnedMessages = channelMessages.filter { it.isPinned }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        val isSplit = maxWidth >= 760.dp
        val visibleConversationId = if (isSplit) activeChannel.id else mobileConversationId
        LaunchedEffect(visibleConversationId) {
            onVisibleConversationChanged(visibleConversationId)
        }
        if (isSplit) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    modifier = Modifier.width(248.dp).fillMaxHeight(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, posColors.border)
                ) {
                    ConversationListPane(
                        channels = channels,
                        messages = engineState.teamMessages,
                        currentUid = currentUid,
                        memberNames = memberNames,
                        mutedConversationIds = engineState.mutedConversationIds,
                        activeId = activeChannel.id,
                        isSw = posState.language == "sw",
                        canChat = canChat,
                        onSelect = { engineDelegate.selectConversation(it) },
                        onNewChannel = { showCreateChannel = true },
                        onToggleMute = onToggleMute,
                        modifier = Modifier.fillMaxSize()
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
                        channelTitle = activeChannelTitle,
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
                        onOpenLinkedEntity = onOpenLinkedEntity,
                        onMarkRead = { engineDelegate.markConversationRead(activeChannel.id) }
                    )
                }
            }
        } else {
            BackHandler(enabled = mobileConversationId != null) { mobileConversationId = null }
            if (mobileConversationId == null) {
                ConversationListPane(
                    channels = channels,
                    messages = engineState.teamMessages,
                    currentUid = currentUid,
                    memberNames = memberNames,
                    mutedConversationIds = engineState.mutedConversationIds,
                    activeId = engineState.activeConversationId,
                    isSw = posState.language == "sw",
                    canChat = canChat,
                    onSelect = { channelId ->
                        mobileConversationId = channelId
                        engineDelegate.selectConversation(channelId)
                    },
                    onNewChannel = { showCreateChannel = true },
                    onToggleMute = onToggleMute,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, posColors.border)
                ) {
                    ChatThreadPane(
                        channel = activeChannel,
                        channelTitle = activeChannelTitle,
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
                            if (canChat && messageBody.isNotBlank()) {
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
                        onOpenLinkedEntity = onOpenLinkedEntity,
                        onBack = { mobileConversationId = null },
                        onMarkRead = { engineDelegate.markConversationRead(activeChannel.id) }
                    )
                }
            }
        }
    }

    if (showCreateChannel) {
        var chName by remember { mutableStateOf("") }
        var chType by remember { mutableStateOf("GROUP") }
        var chTopic by remember { mutableStateOf("") }
        var selectedDmMemberUid by rememberSaveable(posState.activeBusiness?.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateChannel = false },
            title = {
                Text(
                    when {
                        chType == "DM" && isSw -> "Ujumbe binafsi"
                        chType == "DM" -> "New direct message"
                        isSw -> "Unda channel ya timu"
                        else -> "Create Team Channel"
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val channelTypeOptions = listOf(
                        "GROUP" to if (isSw) "Kikundi" else "Group",
                        "BRANCH" to if (isSw) "Tawi" else "Branch",
                        "DM" to if (isSw) "Binafsi" else "Direct",
                        "ALERTS" to if (isSw) "Taarifa" else "Alerts"
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        channelTypeOptions.chunked(2).forEach { rowOptions ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                rowOptions.forEach { (type, label) ->
                                    FilterChip(selected = chType == type, onClick = { chType = type }, label = { Text(label) })
                                }
                            }
                        }
                    }
                    if (chType == "DM") {
                        Text(
                            if (isSw) "Chagua mshiriki mmoja. Mazungumzo yataonekana kwa washiriki hawa wawili tu."
                            else "Choose one teammate. Only you and that teammate can see this conversation.",
                            style = MaterialTheme.typography.bodySmall,
                            color = posColors.mutedText
                        )
                        if (directMessageRecipients.isEmpty()) {
                            Text(if (isSw) "Hakuna mshiriki mwingine anayepatikana." else "No active teammates are available.")
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                items(directMessageRecipients, key = { it.first }) { (uid, displayName) ->
                                    FilterChip(
                                        selected = selectedDmMemberUid == uid,
                                        onClick = { selectedDmMemberUid = uid },
                                        label = { Text(displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        modifier = Modifier.fillMaxWidth().testTag("dm_recipient_$uid")
                                    )
                                }
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = chName,
                            onValueChange = { chName = it },
                            label = { Text(if (isSw) "Jina la channel*" else "Channel Name*") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("channel_name_input")
                        )
                        OutlinedTextField(
                            value = chTopic,
                            onValueChange = { chTopic = it },
                            label = { Text(if (isSw) "Mada / Kusudi" else "Topic / Purpose") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = if (chType == "DM") directMessageRecipients.any { it.first == selectedDmMemberUid } else chName.isNotBlank(),
                    onClick = {
                        if (chType == "DM") {
                            engineDelegate.createChannel(
                                name = if (isSw) "Ujumbe binafsi" else "Direct message",
                                type = chType,
                                topic = if (isSw) "Mazungumzo ya faragha" else "Private direct chat",
                                directMemberUid = selectedDmMemberUid,
                                onChannelSelected = { id ->
                                    openCreatedChannel(
                                        id = id,
                                        name = if (isSw) "Ujumbe binafsi" else "Direct message",
                                        type = chType,
                                        topic = if (isSw) "Mazungumzo ya faragha" else "Private direct chat",
                                        memberUids = listOf(currentUid, selectedDmMemberUid)
                                    )
                                }
                            )
                        } else {
                            engineDelegate.createChannel(
                                name = chName.trim(),
                                type = chType,
                                topic = chTopic.trim(),
                                onChannelSelected = { id ->
                                    openCreatedChannel(
                                        id = id,
                                        name = chName.trim(),
                                        type = chType,
                                        topic = chTopic.trim(),
                                        memberUids = posState.activeBusiness?.memberUids.orEmpty()
                                    )
                                }
                            )
                        }
                        showCreateChannel = false
                    }
                ) {
                    Text(
                        when {
                            chType == "DM" && isSw -> "Fungua chat"
                            chType == "DM" -> "Start chat"
                            isSw -> "Unda"
                            else -> "Create"
                        }
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateChannel = false }) { Text(if (isSw) "Ghairi" else "Cancel") }
            }
        )
    }
}

private fun conversationDisplayTitle(
    channel: ConversationChannel,
    currentUid: String,
    memberNames: Map<String, String>,
    isSw: Boolean
): String {
    if (channel.channelType != "DM") return channel.name
    if (channel.memberUids.size != 2) return if (isSw) "Chat ya kikundi" else "Team group chat"
    val peerUid = channel.memberUids.firstOrNull { it != currentUid } ?: return channel.name
    return memberNames[peerUid]?.takeIf { it.isNotBlank() }
        ?: if (isSw) "Ujumbe binafsi" else "Direct message"
}

@Composable
internal fun ConversationListPane(
    channels: List<ConversationChannel>,
    messages: List<TeamMessage>,
    currentUid: String,
    activeId: String,
    isSw: Boolean,
    canChat: Boolean,
    onSelect: (String) -> Unit,
    onNewChannel: () -> Unit,
    memberNames: Map<String, String> = emptyMap(),
    onToggleMute: (ConversationChannel) -> Unit = {},
    mutedConversationIds: Set<String> = emptySet(),
    modifier: Modifier = Modifier
) {
    val posColors = LocalPosColors.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var unreadOnly by rememberSaveable { mutableStateOf(false) }
    val messagesByChannel = remember(messages) { messages.groupBy { it.conversationId } }
    val unreadCounts = remember(messages, currentUid) {
        messages.asSequence()
            .filter { message ->
                currentUid.isNotBlank() &&
                    message.senderUid != currentUid &&
                    message.readByUids.isNotEmpty() &&
                    currentUid !in message.readByUids
            }
            .groupingBy { it.conversationId }
            .eachCount()
    }
    val latestMessages = remember(messagesByChannel) {
        messagesByChannel.mapValues { (_, channelMessages) ->
            channelMessages.maxByOrNull { it.createdAt?.toDate()?.time ?: 0L }
        }
    }
    val filteredChannels = remember(channels, messagesByChannel, latestMessages, unreadCounts, searchQuery, unreadOnly, currentUid, memberNames, isSw) {
        channels.filter { channel ->
            val latest = latestMessages[channel.id]
            val title = conversationDisplayTitle(channel, currentUid, memberNames, isSw)
            val messageMatches = searchQuery.isNotBlank() &&
                messagesByChannel[channel.id].orEmpty().any { it.body.contains(searchQuery, ignoreCase = true) }
            val queryMatches = searchQuery.isBlank() ||
                title.contains(searchQuery, ignoreCase = true) ||
                channel.topic.contains(searchQuery, ignoreCase = true) ||
                latest?.body.orEmpty().contains(searchQuery, ignoreCase = true) ||
                messageMatches
            queryMatches && (!unreadOnly || (unreadCounts[channel.id] ?: 0) > 0)
        }.sortedByDescending { channel ->
            latestMessages[channel.id]?.createdAt?.toDate()?.time
                ?: channel.updatedAt?.toDate()?.time
                ?: 0L
        }
    }
    val totalUnread = unreadCounts.values.sum()

    Column(modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(if (isSw) "Mawasiliano" else "Chats", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    if (isSw) "Ujumbe wa timu na taarifa za kazi" else "Team messages and work updates",
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.mutedText
                )
            }
            if (canChat) {
                IconButton(onClick = onNewChannel, modifier = Modifier.testTag("chat_create_channel_button")) {
                    Icon(Icons.Filled.Add, contentDescription = if (isSw) "Unda channel" else "Create channel", tint = posColors.accentBlue)
                }
            }
        }
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth().testTag("chat_search_field"),
            singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            placeholder = { Text(if (isSw) "Tafuta mazungumzo au ujumbe" else "Search chats or messages") }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(
                selected = !unreadOnly,
                onClick = { unreadOnly = false },
                label = { Text(if (isSw) "Zote" else "All") },
                modifier = Modifier.testTag("chat_filter_all")
            )
            FilterChip(
                selected = unreadOnly,
                onClick = { unreadOnly = true },
                label = { Text("${if (isSw) "Hazijasomwa" else "Unread"} · $totalUnread") },
                modifier = Modifier.testTag("chat_filter_unread")
            )
        }
        if (filteredChannels.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(20.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(if (isSw) "Hakuna mazungumzo" else "No chats found", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    if (unreadOnly) {
                        if (isSw) "Ujumbe mpya utaonekana hapa." else "New unread messages will appear here."
                    } else {
                        if (isSw) "Badilisha utafutaji au anzisha mazungumzo mapya." else "Adjust search or start a new channel."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = posColors.mutedText
                )
            }
        } else {
            LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(filteredChannels, key = { it.id }) { channel ->
                    ConversationRow(
                        channel = channel,
                        channelTitle = conversationDisplayTitle(channel, currentUid, memberNames, isSw),
                        latestMessage = latestMessages[channel.id],
                        unreadCount = unreadCounts[channel.id] ?: 0,
                        currentUid = currentUid,
                        tz = "Africa/Dar_es_Salaam",
                        isSw = isSw,
                        canChat = canChat,
                        isMuted = channel.id in mutedConversationIds,
                        onToggleMute = { onToggleMute(channel) },
                        isSelected = activeId == channel.id,
                        onClick = { onSelect(channel.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ConversationRow(
    channel: ConversationChannel,
    channelTitle: String,
    latestMessage: TeamMessage?,
    unreadCount: Int,
    currentUid: String,
    tz: String,
    isSw: Boolean,
    canChat: Boolean,
    isMuted: Boolean,
    onToggleMute: () -> Unit,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val posColors = LocalPosColors.current
    var muteMenuExpanded by remember(channel.id) { mutableStateOf(false) }
    val preview = latestMessage?.let { message ->
        val prefix = if (message.senderUid == currentUid) {
            if (isSw) "Wewe: " else "You: "
        } else {
            "${message.senderName}: "
        }
        prefix + message.body
    }?.takeIf { it.isNotBlank() } ?: channel.lastMessagePreview.ifBlank {
        channel.topic.ifBlank { if (isSw) "Hakuna ujumbe bado" else "No messages yet" }
    }
    val time = latestMessage?.createdAt?.let { MoneyFormatter.formatTimestamp(it, tz) }
        ?: channel.updatedAt?.let { MoneyFormatter.formatTimestamp(it, tz) }.orEmpty()

    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("channel_row_${channel.id}"),
        shape = RoundedCornerShape(18.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f) else MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(shape = CircleShape, color = posColors.accentBlueContainer, modifier = Modifier.size(46.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        channelTitle.trim().take(1).uppercase().ifBlank { "C" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = posColors.accentBlue
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(channelTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        if (isMuted) {
                            Icon(
                                Icons.Filled.NotificationsOff,
                                contentDescription = if (isSw) "Arifa zimezimwa" else "Notifications muted",
                                modifier = Modifier.size(16.dp),
                                tint = posColors.mutedText
                            )
                        }
                        if (time.isNotBlank()) Text(time, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        if (canChat) {
                            Box {
                                IconButton(
                                    onClick = { muteMenuExpanded = true },
                                    modifier = Modifier.size(48.dp).testTag("channel_menu_${channel.id}")
                                ) {
                                    Icon(
                                        Icons.Filled.MoreVert,
                                        contentDescription = if (isSw) "Chaguo za mazungumzo" else "Conversation options",
                                        tint = posColors.mutedText
                                    )
                                }
                                DropdownMenu(
                                    expanded = muteMenuExpanded,
                                    onDismissRequest = { muteMenuExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (isMuted) {
                                                    if (isSw) "Washa arifa" else "Unmute notifications"
                                                } else {
                                                    if (isSw) "Nyamazisha arifa" else "Mute notifications"
                                                }
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                if (isMuted) Icons.Filled.Notifications else Icons.Filled.NotificationsOff,
                                                contentDescription = null
                                            )
                                        },
                                        onClick = {
                                            muteMenuExpanded = false
                                            onToggleMute()
                                        },
                                        modifier = Modifier.testTag("channel_mute_toggle_${channel.id}")
                                    )
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(preview, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (unreadCount > 0) {
                        Surface(shape = CircleShape, color = posColors.accentBlue) {
                            Text(
                                if (unreadCount > 99) "99+" else unreadCount.toString(),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp).testTag("channel_unread_badge_${channel.id}"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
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
private fun ChatThreadPane(
    channel: ConversationChannel,
    channelTitle: String,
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
    onOpenLinkedEntity: (String, String) -> Unit,
    onBack: (() -> Unit)? = null,
    onMarkRead: () -> Unit = {}
) {
    val posColors = LocalPosColors.current
    val messageListState = rememberLazyListState()
    LaunchedEffect(channel.id, messages) { onMarkRead() }
    LaunchedEffect(messages.lastOrNull()?.id) {
        val layout = messageListState.layoutInfo
        val lastVisibleIndex = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
        val wasNearBottom = layout.totalItemsCount == 0 || lastVisibleIndex >= layout.totalItemsCount - 2
        if (messages.isNotEmpty() && wasNearBottom) {
            messageListState.animateScrollToItem(messages.lastIndex)
        }
    }
    Column(Modifier.fillMaxSize()) {
        // Channel Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_to_list")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to chats")
                }
            }
            Column(Modifier.weight(1f)) {
                Text(channelTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (channel.topic.isNotBlank()) {
                    Text(channel.topic, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            OutlinedButton(
                enabled = canChat,
                onClick = onAskPosBot,
                modifier = Modifier.testTag("ask_posbot_button")
            ) {
                Icon(Icons.Filled.SmartToy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("@PosBot")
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
            state = messageListState,
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = "No messages in $channelTitle yet. Tap '@PosBot Brief' or start a conversation below.",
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
                                if (isMine) {
                                    val seenByOthers = msg.readByUids.any { it != currentUid }
                                    Text(
                                        text = if (seenByOthers) "✓✓" else "✓",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (seenByOthers) posColors.accentBlue else posColors.mutedText,
                                        modifier = Modifier.semantics {
                                            contentDescription = if (seenByOthers) "Read by a teammate" else "Sent"
                                        }
                                    )
                                }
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
                                IconButton(enabled = canChat, onClick = { onToggleLike(msg) }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Filled.ThumbUp, contentDescription = "React thumbs up", modifier = Modifier.size(16.dp))
                                }
                                IconButton(enabled = canChat, onClick = { onReply(msg) }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = "Reply to message", modifier = Modifier.size(16.dp))
                                }
                                IconButton(enabled = canChat, onClick = { onTogglePin(msg) }, modifier = Modifier.size(48.dp)) {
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
                    placeholder = { Text(if (canChat) "Message ${channel.name} or mention @PosBot…" else "USE_COMMAND_CENTER permission required") },
                    singleLine = false,
                    maxLines = 4,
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
