package space.altavox.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformAdminAccessTest {

    @Test
    fun `only a true platform_admin claim grants platform admin`() {
        assertTrue(PlatformAdminAccess.isPlatformAdminClaim(mapOf(PlatformAdminAccess.CLAIM_NAME to true)))
    }

    @Test
    fun `missing, false, or non-boolean claims are rejected`() {
        assertFalse(PlatformAdminAccess.isPlatformAdminClaim(emptyMap()))
        assertFalse(PlatformAdminAccess.isPlatformAdminClaim(mapOf(PlatformAdminAccess.CLAIM_NAME to false)))
        assertFalse(PlatformAdminAccess.isPlatformAdminClaim(mapOf(PlatformAdminAccess.CLAIM_NAME to "true")))
    }

    @Test
    fun `a matching email alone does not grant platform admin`() {
        assertFalse(PlatformAdminAccess.isPlatformAdminClaim(mapOf("email" to "yurianarshad@gmail.com")))
    }
    @Test
    fun `legacy platform role fails closed in tenant RBAC`() {
        assertEquals(CoreRolePreset.VIEWER, CoreRolePreset.fromPosRole(PosRole.PLATFORM_SUPER_ADMIN))
        assertTrue(RolePermissionMatrix.defaultPermissionsFor(PosRole.PLATFORM_SUPER_ADMIN).isEmpty())
        assertTrue(RolePermissionMatrix.effectivePermissions(null).isEmpty())
        assertFalse(RolePermissionMatrix.hasPermission(null, PosPermission.CREATE_SALES))
    }

}
