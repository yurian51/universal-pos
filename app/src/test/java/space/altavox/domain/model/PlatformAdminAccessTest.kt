package space.altavox.domain.model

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
}
