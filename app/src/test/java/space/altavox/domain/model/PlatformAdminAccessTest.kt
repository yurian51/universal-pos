package space.altavox.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformAdminAccessTest {

    @Test
    fun `allowed admin emails match case-insensitively and trim surrounding whitespace`() {
        assertTrue(PlatformAdminAccess.isAdminEmail("yurianarshad@gmail.com"))
        assertTrue(PlatformAdminAccess.isAdminEmail("  YurianArshad@Gmail.COM  "))
        assertTrue(PlatformAdminAccess.isAdminEmail("altavoxtechnologies@gmail.com"))
        assertTrue(PlatformAdminAccess.isAdminEmail("\tALTAVOXTECHNOLOGIES@GMAIL.COM\n"))
    }

    @Test
    fun `non-admin, blank, or null emails are rejected`() {
        assertFalse(PlatformAdminAccess.isAdminEmail(null))
        assertFalse(PlatformAdminAccess.isAdminEmail(""))
        assertFalse(PlatformAdminAccess.isAdminEmail("   "))
        assertFalse(PlatformAdminAccess.isAdminEmail("yurian350@gmail.com"))
        assertFalse(PlatformAdminAccess.isAdminEmail("admin@altavox.space"))
        assertFalse(PlatformAdminAccess.isAdminEmail("yurianarshad@gmail.com.evil.com"))
    }

    @Test
    fun `allowedEmailsList returns sorted allowlist entries`() {
        assertEquals(
            listOf("altavoxtechnologies@gmail.com", "yurianarshad@gmail.com"),
            PlatformAdminAccess.allowedEmailsList()
        )
    }
}
