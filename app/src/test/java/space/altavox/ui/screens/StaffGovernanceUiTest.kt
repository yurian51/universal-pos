package space.altavox.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import space.altavox.domain.model.Branch
import space.altavox.domain.model.Business
import space.altavox.domain.model.CustomRoleTemplate
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.PosRole
import space.altavox.domain.model.RegisteredDevice
import space.altavox.domain.model.UserProfile
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.UniversalPosTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class StaffGovernanceUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `uiState detects revoked current device except during admin inspection`() {
        val deviceId = "POS-DEV-12345678"
        val biz = Business(id = "biz_1", ownerId = "owner_1", memberUids = listOf("owner_1", "staff_1"))
        val revokedDev = RegisteredDevice(
            id = deviceId,
            businessId = "biz_1",
            deviceId = deviceId,
            deviceName = "Counter Terminal",
            status = "REVOKED",
            isRevoked = true,
            revokedReason = "Stolen device"
        )
        val activeState = PosUiState(
            userProfile = UserProfile(userId = "staff_1"),
            activeBusiness = biz,
            currentDeviceSessionId = deviceId,
            registeredDevices = listOf(revokedDev)
        )
        assertTrue(activeState.isCurrentDeviceRevoked)

        val inspectingState = activeState.copy(
            isPlatformAdmin = true,
            userProfile = UserProfile(userId = "super_admin_uid"),
            registeredDevices = listOf(revokedDev)
        )
        assertFalse(inspectingState.isCurrentDeviceRevoked)
    }

    @Test
    fun `registered devices card renders devices and handles revoke and restore`() {
        var revokedCall: Pair<String, String>? = null
        var restoredId: String? = null
        val devices = listOf(
            RegisteredDevice(
                id = "POS-DEV-AAA11111",
                deviceId = "POS-DEV-AAA11111",
                deviceName = "Sunmi V2 Pro",
                userName = "Amina Cashier",
                osVersion = "Android 13",
                status = "ACTIVE",
                isRevoked = false,
                lastActiveEpochMs = 1_700_000_000_000L
            ),
            RegisteredDevice(
                id = "POS-DEV-BBB22222",
                deviceId = "POS-DEV-BBB22222",
                deviceName = "Counter Tablet",
                userName = "Juma Clerk",
                osVersion = "Android 12",
                status = "REVOKED",
                isRevoked = true,
                revokedReason = "Lost at market",
                lastActiveEpochMs = 1_699_000_000_000L
            )
        )

        composeRule.setContent {
            UniversalPosTheme {
                RegisteredDevicesCard(
                    devices = devices,
                    currentDeviceSessionId = "POS-DEV-AAA11111",
                    canManageDevices = true,
                    language = "en",
                    onRevokeDevice = { id, reason -> revokedCall = id to reason },
                    onRestoreDevice = { id -> restoredId = id }
                )
            }
        }

        composeRule.onNodeWithTag("registered_devices_card").assertIsDisplayed()
        composeRule.onNodeWithText("THIS DEVICE").assertIsDisplayed()
        composeRule.onNodeWithText("Reason: Lost at market").assertIsDisplayed()

        composeRule.onNodeWithTag("restore_device_POS-DEV-BBB22222").performClick()
        assertEquals("POS-DEV-BBB22222", restoredId)

        composeRule.onNodeWithTag("revoke_device_POS-DEV-AAA11111").performClick()
        composeRule.onNodeWithTag("revoke_device_reason_input").performTextInput("Shift closed")
        composeRule.onNodeWithTag("confirm_revoke_device_button").performClick()
        assertEquals("POS-DEV-AAA11111" to "Shift closed", revokedCall)
    }

    @Test
    fun `staff invite dialog validates email and applies custom role template`() {
        var sentEmail = ""
        var sentRole: PosRole? = null
        var sentPerms: List<String> = emptyList()

        val templates = listOf(
            CustomRoleTemplate(
                id = "tpl_1",
                name = "Night Lead",
                baseRole = PosRole.MANAGER.name,
                permissions = listOf(PosPermission.VIEW_SALES.name, PosPermission.CREATE_SALES.name, PosPermission.VOID_SALE.name)
            )
        )

        composeRule.setContent {
            UniversalPosTheme {
                StaffInviteDialog(
                    branches = listOf(Branch(id = "br_1", name = "Kariakoo")),
                    roleTemplates = templates,
                    isOwner = true,
                    language = "en",
                    onDismiss = {},
                    onSendInvite = { email, _, role, _, perms ->
                        sentEmail = email
                        sentRole = role
                        sentPerms = perms
                    }
                )
            }
        }

        composeRule.onNodeWithTag("confirm_send_invite_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("invite_email_input").performTextInput("Zuhura@Karibu.co.tz")
        composeRule.onNodeWithTag("confirm_send_invite_button").assertIsEnabled()

        composeRule.onNodeWithTag("invite_template_chip_tpl_1").performClick()
        composeRule.onNodeWithTag("confirm_send_invite_button").performClick()

        assertEquals("zuhura@karibu.co.tz", sentEmail)
        assertEquals(PosRole.MANAGER, sentRole)
        assertTrue(sentPerms.contains(PosPermission.VOID_SALE.name))
    }

    @Test
    fun `role template editor saves template metadata and role`() {
        var savedName = ""
        var savedDesc = ""
        var savedRole: PosRole? = null

        composeRule.setContent {
            UniversalPosTheme {
                RoleTemplateEditorDialog(
                    existing = null,
                    isOwner = true,
                    language = "en",
                    onDismiss = {},
                    onSave = { _, name, desc, baseRole, _ ->
                        savedName = name
                        savedDesc = desc
                        savedRole = baseRole
                    }
                )
            }
        }

        composeRule.onNodeWithTag("save_role_template_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("role_template_name_input").performTextInput("Kiosk Clerk")
        composeRule.onNodeWithTag("role_template_desc_input").performTextInput("Quick retail checkout")
        composeRule.onNodeWithTag("save_role_template_button").assertIsEnabled().performClick()

        assertEquals("Kiosk Clerk", savedName)
        assertEquals("Quick retail checkout", savedDesc)
        assertEquals(PosRole.CASHIER, savedRole)
    }
}
