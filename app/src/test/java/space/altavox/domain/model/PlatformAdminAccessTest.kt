package space.altavox.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformAdminAccessTest {

    @Test
    fun `only verified Google sign-in for the two admin emails grants platform admin`() {
        assertTrue(
            PlatformAdminAccess.isVerifiedPlatformAdminUser(
                email = "altavoxtechnologies@gmail.com",
                isEmailVerified = true,
                signInProvider = "google.com"
            )
        )
        assertTrue(
            PlatformAdminAccess.isVerifiedPlatformAdminUser(
                email = "  YurianArshad@gmail.com ",
                isEmailVerified = true,
                signInProvider = "google.com"
            )
        )
        assertTrue(
            PlatformAdminAccess.isPlatformAdminClaim(
                mapOf(
                    "email" to "altavoxtechnologies@gmail.com",
                    "email_verified" to true,
                    "firebase" to mapOf("sign_in_provider" to "google.com")
                )
            )
        )
    }

    @Test
    fun `non-allowlisted, unverified, or non-Google accounts are rejected`() {
        assertFalse(PlatformAdminAccess.isPlatformAdminClaim(emptyMap()))
        assertFalse(
            PlatformAdminAccess.isPlatformAdminClaim(
                mapOf(
                    PlatformAdminAccess.CLAIM_NAME to true,
                    "email" to "other-user@gmail.com",
                    "email_verified" to true,
                    "firebase" to mapOf("sign_in_provider" to "google.com")
                )
            )
        )
        assertFalse(
            PlatformAdminAccess.isVerifiedPlatformAdminUser(
                email = "yurianarshad@gmail.com",
                isEmailVerified = false,
                signInProvider = "google.com"
            )
        )
        assertFalse(
            PlatformAdminAccess.isVerifiedPlatformAdminUser(
                email = "altavoxtechnologies@gmail.com",
                isEmailVerified = true,
                signInProvider = "password"
            )
        )
        assertFalse(
            PlatformAdminAccess.isPlatformAdminClaim(
                mapOf("email" to "yurianarshad@gmail.com")
            )
        )
    }
    @Test
    fun `legacy platform role fails closed in tenant RBAC`() {
        assertEquals(CoreRolePreset.VIEWER, CoreRolePreset.fromPosRole(PosRole.PLATFORM_SUPER_ADMIN))
        assertTrue(RolePermissionMatrix.defaultPermissionsFor(PosRole.PLATFORM_SUPER_ADMIN).isEmpty())
        assertTrue(RolePermissionMatrix.effectivePermissions(null).isEmpty())
        assertFalse(RolePermissionMatrix.hasPermission(null, PosPermission.CREATE_SALES))
    }

}
