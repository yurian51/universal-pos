package space.altavox.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.domain.model.AppReleaseInfo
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
    fun `crossTenantRulesPending defaults false and platformReleases defaults empty`() {
        val defaultState = PosUiState(isPlatformAdmin = true)
        assertFalse(defaultState.crossTenantRulesPending)
        assertTrue(defaultState.platformReleases.isEmpty())
        assertTrue(defaultState.hasPermission(PosPermission.MANAGE_SETTINGS))

        val release = AppReleaseInfo(platform = "android", latestVersionCode = 5L, latestVersionName = "1.2.0")
        val fallbackState = defaultState.copy(
            crossTenantRulesPending = true,
            platformReleases = listOf(release)
        )
        assertTrue(fallbackState.crossTenantRulesPending)
        assertEquals(1, fallbackState.platformReleases.size)
        assertTrue(fallbackState.hasPermission(PosPermission.MANAGE_SETTINGS))
    }

    @Test
    fun `manager pin throttle enforces 5-attempt lockout and unlocks after cooldown`() {
        var clockMs = 1_000L
        val throttle = ManagerPinThrottle(maxAttempts = 5, lockoutMillis = 30_000L) { clockMs }

        repeat(4) {
            val res = throttle.verify("9988", "0000")
            assertFalse(res.matched)
            assertEquals(0, res.lockedRemainingSeconds)
        }

        // 5th wrong attempt triggers 30s lockout
        val locked = throttle.verify("9988", "0000")
        assertFalse(locked.matched)
        assertEquals(30, locked.lockedRemainingSeconds)

        // Even the correct PIN is blocked while locked out
        clockMs += 10_000L
        val blockedValid = throttle.verify("9988", "9988")
        assertFalse(blockedValid.matched)
        assertEquals(20, blockedValid.lockedRemainingSeconds)

        // After lockout elapses, correct PIN succeeds cleanly
        clockMs += 21_000L
        val unlocked = throttle.verify("9988", "9988")
        assertTrue(unlocked.matched)
        assertEquals(0, unlocked.lockedRemainingSeconds)
    }

    @Test
    fun `manager pin codec hashes with unique PBKDF2 salts and verifies both hashed and legacy PINs`() {
        val hash1 = space.altavox.domain.security.ManagerPinCodec.hashPin("4829")
        val hash2 = space.altavox.domain.security.ManagerPinCodec.hashPin("4829")

        assertTrue(space.altavox.domain.security.ManagerPinCodec.isHashed(hash1))
        assertTrue(space.altavox.domain.security.ManagerPinCodec.isHashed(hash2))
        assertFalse("Salted hashes must be distinct", hash1 == hash2)
        assertEquals(hash1, space.altavox.domain.security.ManagerPinCodec.ensureHashed(hash1))

        assertTrue(space.altavox.domain.security.ManagerPinCodec.verifyPin(hash1, "4829"))
        assertFalse(space.altavox.domain.security.ManagerPinCodec.verifyPin(hash1, "1234"))
        assertFalse(space.altavox.domain.security.ManagerPinCodec.verifyPin(hash1, ""))

        // Legacy plaintext and blank default fallback remain supported until rotated
        assertTrue(space.altavox.domain.security.ManagerPinCodec.verifyPin("7766", "7766"))
        assertTrue(space.altavox.domain.security.ManagerPinCodec.verifyPin("", "1234"))

        val throttle = ManagerPinThrottle()
        assertTrue(throttle.verify(hash1, "4829").matched)
        assertFalse(throttle.verify(hash1, "9999").matched)
    }
}
