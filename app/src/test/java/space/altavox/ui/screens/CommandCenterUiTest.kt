package space.altavox.ui.screens.engines

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.google.firebase.Timestamp
import space.altavox.domain.model.ConversationChannel
import space.altavox.domain.model.TeamMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CommandCenterUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `private DM rows show the other participant name instead of a shared channel label`() {
        val channel = ConversationChannel(
            id = "dm_1",
            name = "Direct message",
            channelType = "DM",
            memberUids = listOf("viewer-1", "staff-2")
        )
        val legacyGroup = ConversationChannel(
            id = "legacy_dm",
            name = "Direct message",
            channelType = "DM",
            memberUids = listOf("viewer-1", "staff-2", "staff-3")
        )
        composeRule.setContent {
            MaterialTheme {
                ConversationListPane(
                    channels = listOf(channel, legacyGroup),
                    messages = emptyList(),
                    currentUid = "viewer-1",
                    activeId = channel.id,
                    isSw = false,
                    canChat = true,
                    onSelect = {},
                    onNewChannel = {},
                    memberNames = mapOf("staff-2" to "Asha")
                )
            }
        }

        composeRule.onNodeWithTag("channel_row_dm_1").assertIsDisplayed()
        composeRule.onNodeWithText("Asha").assertIsDisplayed()
        composeRule.onNodeWithText("Team group chat").assertIsDisplayed()
    }

    @Test
    fun `muted chat exposes an unmute action in its conversation menu`() {
        val channel = ConversationChannel(
            id = "muted_chat",
            name = "Warehouse",
            channelType = "GROUP",
            memberUids = listOf("viewer-1", "staff-2")
        )
        var toggledChannelId = ""
        composeRule.setContent {
            MaterialTheme {
                ConversationListPane(
                    channels = listOf(channel),
                    messages = emptyList(),
                    currentUid = "viewer-1",
                    activeId = channel.id,
                    isSw = false,
                    canChat = true,
                    onSelect = {},
                    onNewChannel = {},
                    onToggleMute = { toggledChannelId = it.id },
                    mutedConversationIds = setOf("muted_chat")
                )
            }
        }

        composeRule.onNodeWithTag("channel_menu_muted_chat").performClick()
        composeRule.onNodeWithTag("channel_mute_toggle_muted_chat").performClick()
        assertTrue(toggledChannelId == channel.id)
    }

    @Test
    fun `chat list filters unread channels searches message previews and opens conversation`() {
        val timestamp = Timestamp(Date(System.currentTimeMillis() - 60_000L))
        val channels = listOf(
            ConversationChannel(id = "safety", name = "Safety Team", topic = "Site updates", updatedAt = timestamp),
            ConversationChannel(id = "warehouse", name = "Warehouse", topic = "Receiving", updatedAt = timestamp)
        )
        val messages = listOf(
            TeamMessage(
                id = "unread-1",
                conversationId = "safety",
                senderUid = "staff-2",
                senderName = "Nuru",
                body = "Near miss by loading bay",
                readByUids = listOf("staff-2"),
                createdAt = timestamp
            ),
            TeamMessage(
                id = "read-1",
                conversationId = "warehouse",
                senderUid = "viewer-1",
                senderName = "Me",
                body = "Delivery received",
                readByUids = listOf("viewer-1"),
                createdAt = timestamp
            )
        )
        var openedConversation = ""
        composeRule.setContent {
            MaterialTheme {
                ConversationListPane(
                    channels = channels,
                    messages = messages,
                    currentUid = "viewer-1",
                    activeId = "safety",
                    isSw = false,
                    canChat = true,
                    onSelect = { openedConversation = it },
                    onNewChannel = {}
                )
            }
        }

        composeRule.onNodeWithTag("chat_create_channel_button").assertIsDisplayed()
        composeRule.onNodeWithTag("channel_unread_badge_safety", useUnmergedTree = true).assertTextContains("1")
        composeRule.onNodeWithTag("chat_filter_unread").performClick()
        composeRule.onNodeWithTag("channel_row_safety").assertIsDisplayed()
        composeRule.onNodeWithTag("channel_row_warehouse").assertDoesNotExist()

        composeRule.onNodeWithTag("chat_search_field").performTextInput("loading bay")
        composeRule.onNodeWithTag("channel_row_safety").performClick()
        assertEquals("safety", openedConversation)
    }

    @Test
    fun `conversation row can mute notifications from its menu`() {
        val channel = ConversationChannel(id = "operations", name = "Operations")
        var mutedConversation = ""
        composeRule.setContent {
            MaterialTheme {
                ConversationListPane(
                    channels = listOf(channel),
                    messages = emptyList(),
                    currentUid = "viewer-1",
                    activeId = channel.id,
                    isSw = false,
                    canChat = true,
                    onSelect = {},
                    onNewChannel = {},
                    onToggleMute = { mutedConversation = it.id }
                )
            }
        }

        composeRule.onNodeWithTag("channel_menu_operations").performClick()
        composeRule.onNodeWithText("Mute notifications").performClick()

        assertEquals("operations", mutedConversation)
    }
}
