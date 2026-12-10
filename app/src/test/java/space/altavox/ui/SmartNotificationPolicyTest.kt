package space.altavox.ui

import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import space.altavox.domain.model.NotificationSeverity
import space.altavox.domain.model.PosNotification
import space.altavox.domain.model.TeamMessage
import space.altavox.ui.navigation.mostUrgentUnseenNotification
import space.altavox.ui.navigation.newestUnreadIncomingMessage
import java.util.Date

class SmartNotificationPolicyTest {
    @Test
    fun `incoming popup picks newest unread message from another sender after baseline`() {
        val now = 1_700_000_000_000L
        val messages = listOf(
            TeamMessage(id = "own", senderUid = "me", readByUids = listOf("me"), createdAt = Timestamp(Date(now + 1))),
            TeamMessage(id = "already-read", senderUid = "teammate", readByUids = listOf("teammate", "me"), createdAt = Timestamp(Date(now + 2))),
            TeamMessage(id = "old-unread", senderUid = "teammate", readByUids = listOf("teammate"), createdAt = Timestamp(Date(now - 1))),
            TeamMessage(
                id = "new-unread",
                conversationId = "active-channel",
                senderUid = "teammate",
                readByUids = listOf("teammate"),
                createdAt = Timestamp(Date(now + 3))
            )
        )

        assertEquals("new-unread", newestUnreadIncomingMessage(messages, "me", now)?.id)
        assertNull(newestUnreadIncomingMessage(messages, "me", now, setOf("active-channel")))
        assertNull(newestUnreadIncomingMessage(messages, "", now))
    }

    @Test
    fun `smart alert prefers critical over warning and ignores seen or informational notices`() {
        val notifications = listOf(
            PosNotification("seen-critical", NotificationSeverity.CRITICAL, "Safety", "Seen", "Already opened"),
            PosNotification("warning", NotificationSeverity.WARNING, "Inventory", "Low stock", "Three items"),
            PosNotification("info", NotificationSeverity.INFO, "Update", "Note", "Routine information"),
            PosNotification("critical", NotificationSeverity.CRITICAL, "QHSE", "Incident", "Needs attention")
        )

        assertEquals("critical", mostUrgentUnseenNotification(notifications, setOf("seen-critical"))?.id)
        assertNull(mostUrgentUnseenNotification(notifications, notifications.map { it.id }.toSet()))
    }
}
