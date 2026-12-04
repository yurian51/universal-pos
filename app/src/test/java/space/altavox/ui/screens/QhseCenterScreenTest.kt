package space.altavox.ui.screens

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import space.altavox.domain.model.Branch
import space.altavox.domain.model.Business
import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.QhseEvent
import space.altavox.ui.EngineUiState
import space.altavox.ui.PosUiState
import space.altavox.ui.screens.engines.QhseCenterScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QhseCenterScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `reporter submits a QHSE event with current branch context`() {
        val branch = Branch(id = "br-1", name = "Mwanza Site")
        val posState = PosUiState(
            activeBusiness = Business(
                id = "biz-1",
                name = "Karibu Works",
                ownerId = "owner-1",
                memberUids = listOf("owner-1", "reporter-1")
            ),
            activeBranch = branch,
            branches = listOf(branch),
            activeMember = BusinessMember(
                userId = "reporter-1",
                role = "CASHIER",
                permissions = listOf(PosPermission.REPORT_QHSE.name),
                isActive = true
            )
        )
        var submitted: QhseEvent? = null

        composeRule.setContent {
            MaterialTheme {
                QhseCenterScreen(
                    posState = posState,
                    engineState = EngineUiState(),
                    onCreateReport = { submitted = it },
                    onUpdateEventStatus = { _, _, _ -> }
                )
            }
        }

        composeRule.onNodeWithTag("qhse_report_event_button").performClick()
        composeRule.onNodeWithTag("qhse_title_input").performTextInput("Unsecured ladder")
        composeRule.onNodeWithTag("qhse_description_input")
            .performScrollTo()
            .performTextInput("A ladder was left unsecured beside the loading area.")
        composeRule.onNodeWithTag("qhse_submit_report_button").assertIsEnabled().performClick()

        assertEquals("Unsecured ladder", submitted?.title)
        assertEquals("br-1", submitted?.branchId)
        assertEquals("OPEN", submitted?.status)
        assertEquals("HAZARD", submitted?.eventType)
    }

    @Test
    fun `manager can start and resolve an open QHSE action`() {
        val event = QhseEvent(
            id = "event-1",
            businessId = "biz-1",
            branchId = "br-1",
            title = "Guard rail missing",
            description = "Guard rail is missing near the loading bay.",
            status = "OPEN",
            reportedByUid = "reporter-1",
            reportedByName = "Carol"
        )
        val engineState = mutableStateOf(EngineUiState(qhseEvents = listOf(event)))
        val posState = PosUiState(
            activeBusiness = Business(id = "biz-1", name = "Karibu Works", ownerId = "owner-1", memberUids = listOf("owner-1")),
            isPlatformAdmin = true
        )
        var lastStatus = ""
        var lastResolution = ""

        composeRule.setContent {
            MaterialTheme {
                QhseCenterScreen(
                    posState = posState,
                    engineState = engineState.value,
                    onCreateReport = {},
                    onUpdateEventStatus = { current, status, note ->
                        lastStatus = status
                        lastResolution = note
                        engineState.value = engineState.value.copy(
                            qhseEvents = listOf(
                                current.copy(
                                    status = status,
                                    assignedToUid = "manager-1",
                                    assignedToName = "Manager",
                                    resolutionNote = note
                                )
                            )
                        )
                    }
                )
            }
        }

        composeRule.onNodeWithTag("qhse_center_screen").performScrollToNode(hasTestTag("qhse_start_event-1"))
        composeRule.onNodeWithTag("qhse_start_event-1").performClick()
        assertEquals("IN_PROGRESS", lastStatus)
        composeRule.onNodeWithTag("qhse_center_screen").performScrollToNode(hasTestTag("qhse_resolve_event-1"))
        composeRule.onNodeWithTag("qhse_resolve_event-1").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("qhse_resolution_note").performTextInput("Guard rail installed and checked")
        composeRule.onNodeWithTag("qhse_confirm_resolution").performClick()

        assertEquals("RESOLVED", lastStatus)
        assertEquals("Guard rail installed and checked", lastResolution)
    }
}
