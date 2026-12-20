package space.altavox.ui.screens.actions

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import space.altavox.data.local.RecordActivityLogEntity
import space.altavox.data.local.RecordLockEntity
import space.altavox.data.local.RecordNoteEntity
import space.altavox.data.local.RecordVersionEntity
import space.altavox.domain.actions.ActionRecordType
import space.altavox.domain.actions.RecordActionContext
import space.altavox.domain.actions.RecordNoteType
import space.altavox.domain.actions.SafeCustomOperation
import space.altavox.domain.model.PosPermission
import space.altavox.ui.theme.UniversalPosTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp")
class UniversalActionSheetUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun sheet_showsLockedBadgeComparesVersionAddsNoteAndBuildsCustomAction() {
        var addedNoteBody = ""
        var addedNoteType: RecordNoteType? = null
        var builtActionLabel = ""
        var builtActionOp: SafeCustomOperation? = null
        var verifyClicked = false

        val v1 = RecordVersionEntity(
            id = "ver1",
            businessId = "biz1",
            entityType = "PRODUCT",
            entityId = "p1",
            entityTitle = "A4 Ream",
            versionNumber = 1,
            snapshotJson = """{"name":"A4 Ream","sellingPriceMinor":15000}""",
            changeSummary = "Initial snapshot v1",
            actorName = "Owner"
        )
        val lock = RecordLockEntity(
            recordKey = RecordLockEntity.keyFor("biz1", "PRODUCT", "p1"),
            businessId = "biz1",
            entityType = "PRODUCT",
            entityId = "p1",
            isLocked = true,
            lockReason = "Price review",
            lockedByName = "Owner"
        )
        val ctx = RecordActionContext(
            businessId = "biz1",
            recordType = ActionRecordType.PRODUCT,
            recordId = "p1",
            title = "A4 Ream",
            subtitle = "SKU: PAP-A4 • TZS 15,000",
            isActive = true,
            isLocked = true,
            snapshotJson = """{"name":"A4 Ream Premium","sellingPriceMinor":18000}""",
            permissions = setOf(PosPermission.MANAGE_INVENTORY, PosPermission.MANAGE_SETTINGS),
            canUnlock = true
        )

        composeRule.setContent {
            UniversalPosTheme {
                UniversalActionSheet(
                    context = ctx,
                    isSw = false,
                    lockEntity = lock,
                    versions = listOf(v1),
                    notes = listOf(
                        RecordNoteEntity(
                            id = "n1",
                            businessId = "biz1",
                            entityType = "PRODUCT",
                            entityId = "p1",
                            noteType = "INTERNAL_NOTE",
                            body = "Verify carton count",
                            authorName = "Manager"
                        )
                    ),
                    activityLogs = listOf(
                        RecordActivityLogEntity(
                            id = "log1",
                            businessId = "biz1",
                            entityType = "PRODUCT",
                            entityId = "p1",
                            action = "RECORD_LOCKED",
                            actorName = "Owner",
                            summary = "Record locked",
                            prevHash = "GENESIS",
                            entryHash = "abcdef1234567890"
                        )
                    ),
                    customActions = emptyList(),
                    chainVerification = null,
                    onExecuteCommand = { _, _, _ -> },
                    onAddNote = { type, body ->
                        addedNoteType = type
                        addedNoteBody = body
                    },
                    onTogglePinNote = {},
                    onDeleteNote = {},
                    onCaptureSnapshot = {},
                    onRestoreVersion = { _, _ -> },
                    onVerifyActivityChain = { verifyClicked = true },
                    onCreateCustomAction = { _, labelEn, _, op, _, _, _ ->
                        builtActionLabel = labelEn
                        builtActionOp = op
                    },
                    onToggleCustomAction = { _, _ -> },
                    onDeleteCustomAction = {},
                    onDismiss = {}
                )
            }
        }

        // Locked badge visible on header
        composeRule.onNodeWithTag("action_sheet_locked_badge").assertIsDisplayed()

        // Versions tab -> compare diff card appears
        composeRule.onNodeWithTag("action_sheet_tab_1").performClick()
        composeRule.onNodeWithTag("action_compare_v1").performClick()
        composeRule.onNodeWithTag("action_version_diff_card").assertIsDisplayed()
        composeRule.onNodeWithText("sellingPriceMinor: 15000 → 18000", substring = true).assertIsDisplayed()

        // Notes tab -> submit new internal note
        composeRule.onNodeWithTag("action_sheet_tab_2").performClick()
        composeRule.onNodeWithText("Verify carton count").assertIsDisplayed()
        composeRule.onNodeWithTag("action_note_input").performTextInput("Recount scheduled")
        composeRule.onNodeWithTag("action_note_submit_button").performClick()
        assertEquals(RecordNoteType.INTERNAL_NOTE, addedNoteType)
        assertEquals("Recount scheduled", addedNoteBody)

        // History tab -> verify SHA-256 chain button triggers callback
        composeRule.onNodeWithTag("action_sheet_tab_3").performClick()
        composeRule.onNodeWithTag("action_verify_chain_button").performClick()
        assertTrue(verifyClicked)
        composeRule.onNodeWithTag("action_open_builder_button").assertIsDisplayed()
    }

    @Test
    fun customActionBuilderDialog_createsSafeAction() {
        var builtActionLabel = ""
        var builtActionOp: SafeCustomOperation? = null

        composeRule.setContent {
            UniversalPosTheme {
                CustomActionBuilderDialog(
                    isSw = false,
                    defaultRecordType = ActionRecordType.PRODUCT,
                    existingActions = emptyList(),
                    onCreateAction = { _, labelEn, _, op, _, _, _ ->
                        builtActionLabel = labelEn
                        builtActionOp = op
                    },
                    onToggleEnabled = { _, _ -> },
                    onDeleteAction = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("action_builder_label_en").performTextInput("Escalate Review")
        composeRule.onNodeWithTag("action_builder_op_flag_for_review").performScrollTo().performClick()
        composeRule.onNodeWithTag("action_builder_save_button").performClick()
        assertEquals("Escalate Review", builtActionLabel)
        assertEquals(SafeCustomOperation.FLAG_FOR_REVIEW, builtActionOp)
    }
}
