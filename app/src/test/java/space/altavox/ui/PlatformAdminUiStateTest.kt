package space.altavox.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.domain.model.Business
import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.PosRole
import space.altavox.domain.model.UserProfile

class PlatformAdminUiStateTest {

    @Test
    fun `platform admin bypasses all permission checks even without business membership`() {
        val adminState = PosUiState(
            userProfile = UserProfile(userId = "admin-uid", email = "yurianarshad@gmail.com"),
            isPlatformAdmin = true,
            activeBusiness = Business(id = "tenant-biz", ownerId = "other-uid", memberUids = listOf("other-uid")),
            activeMember = null
        )

        PosPermission.entries.forEach { permission ->
            assertTrue("Platform admin should hold $permission", adminState.hasPermission(permission))
        }
    }

    @Test
    fun `non-admin without membership or ownership is denied permissions`() {
        val regularState = PosUiState(
            userProfile = UserProfile(userId = "user-uid", email = "cashier@example.com"),
            isPlatformAdmin = false,
            activeBusiness = Business(id = "tenant-biz", ownerId = "other-uid", memberUids = listOf("other-uid")),
            activeMember = BusinessMember(userId = "user-uid", role = PosRole.AUDITOR.name, isActive = true)
        )

        assertTrue(regularState.hasPermission(PosPermission.VIEW_SALES))
        assertFalse(regularState.hasPermission(PosPermission.MANAGE_SETTINGS))
        assertFalse(regularState.hasPermission(PosPermission.MANAGE_EMPLOYEES))
    }

    @Test
    fun `isInspectingExternalTenant is true only when platform admin inspects non-member business`() {
        val ownWorkspace = PosUiState(
            userProfile = UserProfile(userId = "admin-uid"),
            isPlatformAdmin = true,
            activeBusiness = Business(id = "own-biz", ownerId = "admin-uid", memberUids = listOf("admin-uid"))
        )
        assertFalse(ownWorkspace.isInspectingExternalTenant)

        val memberWorkspace = PosUiState(
            userProfile = UserProfile(userId = "admin-uid"),
            isPlatformAdmin = true,
            activeBusiness = Business(id = "shared-biz", ownerId = "other-uid", memberUids = listOf("other-uid", "admin-uid"))
        )
        assertFalse(memberWorkspace.isInspectingExternalTenant)

        val externalTenant = PosUiState(
            userProfile = UserProfile(userId = "admin-uid"),
            isPlatformAdmin = true,
            activeBusiness = Business(id = "tenant-biz", ownerId = "other-uid", memberUids = listOf("other-uid"))
        )
        assertTrue(externalTenant.isInspectingExternalTenant)

        val nonAdminOnExternal = externalTenant.copy(isPlatformAdmin = false)
        assertFalse(nonAdminOnExternal.isInspectingExternalTenant)
    }

    @Test
    fun `crossTenantRulesPending defaults false and preserves admin privileges`() {
        val defaultState = PosUiState(isPlatformAdmin = true)
        assertFalse(defaultState.crossTenantRulesPending)
        assertTrue(defaultState.hasPermission(PosPermission.MANAGE_SETTINGS))

        val fallbackState = defaultState.copy(crossTenantRulesPending = true)
        assertTrue(fallbackState.crossTenantRulesPending)
        assertTrue(fallbackState.hasPermission(PosPermission.MANAGE_SETTINGS))
    }
}
