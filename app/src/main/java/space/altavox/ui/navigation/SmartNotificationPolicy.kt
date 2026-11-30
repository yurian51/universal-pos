package space.altavox.ui.navigation

import space.altavox.domain.model.NotificationSeverity
import space.altavox.domain.model.PosNotification
import space.altavox.domain.model.TeamMessage

internal fun newestUnreadIncomingMessage(
    messages: List<TeamMessage>,
    currentUid: String,
    afterEpochMs: Long,
    mutedConversationIds: Set<String> = emptySet()
): TeamMessage? {
    if (currentUid.isBlank()) return null
    return messages.asSequence()
        .filter { message ->
            val createdAt = message.createdAt?.toDate()?.time ?: return@filter false
                message.senderUid != currentUid &&
                message.conversationId !in mutedConversationIds &&
                message.readByUids.isNotEmpty() &&
                currentUid !in message.readByUids &&
                createdAt > afterEpochMs
        }
        .maxByOrNull { it.createdAt?.toDate()?.time ?: 0L }
}

internal fun mostUrgentUnseenNotification(
    notifications: List<PosNotification>,
    seenIds: Set<String>
): PosNotification? = notifications
    .asSequence()
    .filter { it.id !in seenIds && it.severity != NotificationSeverity.INFO }
    .maxByOrNull {
        when (it.severity) {
            NotificationSeverity.CRITICAL -> 2
            NotificationSeverity.WARNING -> 1
            NotificationSeverity.INFO -> 0
        }
    }
