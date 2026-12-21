package space.altavox.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrandThemeEngineTest {

    @Test
    fun parseHexColorHandlesValidAndInvalidInputs() {
        assertNotNull(BrandThemeEngine.parseHexColor("#1D4ED8"))
        assertNotNull(BrandThemeEngine.parseHexColor("1d4ed8"))
        assertNotNull(BrandThemeEngine.parseHexColor("#FF047857"))
        assertNull(BrandThemeEngine.parseHexColor(""))
        assertNull(BrandThemeEngine.parseHexColor("not-a-color"))
        assertNull(BrandThemeEngine.parseHexColor("#12345"))
        assertEquals("#1D4ED8", BrandThemeEngine.normalizeHex("1d4ed8"))
    }

    @Test
    fun blankAccentPreservesDefaultBaseScheme() {
        val light = lightColorScheme(primary = BrandDeepGreen, onPrimary = BrandWhite, surface = BrandWhite)
        val dark = darkColorScheme(primary = BrandEmerald, onPrimary = BrandDeepNavy, surface = BrandDeepNavySurface)
        assertEquals(light, BrandThemeEngine.applyBrandAccent(light, "", darkTheme = false))
        assertEquals(dark, BrandThemeEngine.applyBrandAccent(dark, "invalid", darkTheme = true))
    }

    @Test
    fun customAccentUpdatesPrimaryAndMeetsWcagContrastForAllPresets() {
        val baseLight = lightColorScheme(primary = BrandDeepGreen, onPrimary = BrandWhite, surface = BrandWhite)
        val baseDark = darkColorScheme(primary = BrandEmerald, onPrimary = BrandDeepNavy, surface = BrandDeepNavySurface)

        val ids = BrandThemeEngine.BRAND_COLOR_PRESETS.map { it.id }
        assertEquals("Preset IDs must be unique", ids.size, ids.toSet().size)

        BrandThemeEngine.BRAND_COLOR_PRESETS.filter { it.hex.isNotEmpty() }.forEach { preset ->
            val lightScheme = BrandThemeEngine.applyBrandAccent(baseLight, preset.hex, darkTheme = false)
            assertNotEquals(baseLight.primary, lightScheme.primary)
            val lightPrimaryOnSurface = BrandThemeEngine.contrastRatio(lightScheme.primary, lightScheme.surface)
            val lightOnPrimary = BrandThemeEngine.contrastRatio(lightScheme.onPrimary, lightScheme.primary)
            assertTrue("${preset.id} light primary on surface contrast $lightPrimaryOnSurface", lightPrimaryOnSurface >= 4.5)
            assertTrue("${preset.id} light onPrimary contrast $lightOnPrimary", lightOnPrimary >= 4.5)

            val darkScheme = BrandThemeEngine.applyBrandAccent(baseDark, preset.hex, darkTheme = true)
            val darkPrimaryOnSurface = BrandThemeEngine.contrastRatio(darkScheme.primary, darkScheme.surface)
            val darkOnPrimary = BrandThemeEngine.contrastRatio(darkScheme.onPrimary, darkScheme.primary)
            assertTrue("${preset.id} dark primary on surface contrast $darkPrimaryOnSurface", darkPrimaryOnSurface >= 4.5)
            assertTrue("${preset.id} dark onPrimary contrast $darkOnPrimary", darkOnPrimary >= 4.5)
        }
    }
}
