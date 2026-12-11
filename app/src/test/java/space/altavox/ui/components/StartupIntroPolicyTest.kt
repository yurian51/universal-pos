package space.altavox.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StartupIntroPolicyTest {

    @Test
    fun shouldAutoBypassStartupVideoDetectsRobolectricOnly() {
        assertTrue(shouldAutoBypassStartupVideo("robolectric"))
        assertTrue(shouldAutoBypassStartupVideo("Robolectric"))
        assertFalse(shouldAutoBypassStartupVideo("google/sdk_gphone64_x86_64/emu64xa"))
        assertFalse(shouldAutoBypassStartupVideo(null))
    }

    @Test
    fun resolveStartupIntroTimeoutMsBoundsDurationSafely() {
        assertEquals(6_800L, resolveStartupIntroTimeoutMs(0))
        assertEquals(6_800L, resolveStartupIntroTimeoutMs(-1))
        assertEquals(2_000L, resolveStartupIntroTimeoutMs(500))
        assertEquals(6_800L, resolveStartupIntroTimeoutMs(6_000))
        assertEquals(9_000L, resolveStartupIntroTimeoutMs(30_000))
    }
}
