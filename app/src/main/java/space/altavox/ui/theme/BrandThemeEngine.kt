package space.altavox.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

data class BrandColorPreset(
    val id: String,
    val labelEn: String,
    val labelSw: String,
    val hex: String
) {
    fun label(isSwahili: Boolean): String = if (isSwahili) labelSw else labelEn
}

/**
 * Pure Kotlin brand accent engine deriving WCAG-safe Material 3 ColorScheme and
 * [PosSemanticColors] overrides from a merchant's saved `invoiceAccentColorHex`.
 * Blank or invalid hex values leave the default Universal POS theme untouched.
 */
object BrandThemeEngine {

    val BRAND_COLOR_PRESETS: List<BrandColorPreset> = listOf(
        BrandColorPreset("default", "Universal Green", "Kijani Asili", ""),
        BrandColorPreset("royal_blue", "Royal Blue", "Bluu ya Kifalme", "#1D4ED8"),
        BrandColorPreset("emerald", "Emerald", "Zumaridi", "#047857"),
        BrandColorPreset("teal", "Deep Teal", "Samawati Kijani", "#0F766E"),
        BrandColorPreset("indigo", "Indigo", "Indigo", "#4338CA"),
        BrandColorPreset("amber", "Warm Amber", "Kahawia Dhahabu", "#B45309"),
        BrandColorPreset("crimson", "Crimson", "Nyekundu", "#BE123C"),
        BrandColorPreset("slate", "Executive Slate", "Kijivu Rasmi", "#1E293B")
    )

    private val HEX_PATTERN = Regex("^#?([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$")

    fun parseHexColor(rawHex: String): Color? {
        val trimmed = rawHex.trim()
        if (trimmed.isEmpty()) return null
        val match = HEX_PATTERN.matchEntire(trimmed) ?: return null
        val hexDigits = match.groupValues[1]
        val argbHex = if (hexDigits.length == 6) "FF$hexDigits" else hexDigits
        val parsed = argbHex.toLongOrNull(16) ?: return null
        return Color(
            alpha = ((parsed shr 24) and 0xFFL).toInt(),
            red = ((parsed shr 16) and 0xFFL).toInt(),
            green = ((parsed shr 8) and 0xFFL).toInt(),
            blue = (parsed and 0xFFL).toInt()
        )
    }

    fun normalizeHex(rawHex: String): String {
        val color = parseHexColor(rawHex) ?: return ""
        val r = (color.red * 255f).toInt().coerceIn(0, 255)
        val g = (color.green * 255f).toInt().coerceIn(0, 255)
        val b = (color.blue * 255f).toInt().coerceIn(0, 255)
        return "#%02X%02X%02X".format(r, g, b)
    }

    fun normalizeHex(rawHex: String, fallback: String): String =
        normalizeHex(rawHex).ifBlank { fallback }

    fun parseHexToArgb(rawHex: String?, fallback: String): Int {
        val color = parseHexColor(rawHex.orEmpty()) ?: parseHexColor(fallback) ?: BrandDeepNavy
        val a = (color.alpha * 255f).toInt().coerceIn(0, 255)
        val r = (color.red * 255f).toInt().coerceIn(0, 255)
        val g = (color.green * 255f).toInt().coerceIn(0, 255)
        val b = (color.blue * 255f).toInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun mixRgb(startArgb: Int, endArgb: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        val inv = 1f - f
        val a = (((startArgb ushr 24) and 0xFF) * inv + ((endArgb ushr 24) and 0xFF) * f).toInt().coerceIn(0, 255)
        val r = (((startArgb ushr 16) and 0xFF) * inv + ((endArgb ushr 16) and 0xFF) * f).toInt().coerceIn(0, 255)
        val g = (((startArgb ushr 8) and 0xFF) * inv + ((endArgb ushr 8) and 0xFF) * f).toInt().coerceIn(0, 255)
        val b = ((startArgb and 0xFF) * inv + (endArgb and 0xFF) * f).toInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun relativeLuminance(color: Color): Double {
        fun channel(v: Float): Double {
            val d = v.toDouble().coerceIn(0.0, 1.0)
            return if (d <= 0.03928) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }

    fun contrastRatio(foreground: Color, background: Color): Double {
        val l1 = relativeLuminance(foreground)
        val l2 = relativeLuminance(background)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    fun onColorFor(background: Color): Color {
        val whiteContrast = contrastRatio(BrandWhite, background)
        val darkContrast = contrastRatio(BrandDeepNavy, background)
        return if (whiteContrast >= darkContrast) BrandWhite else BrandDeepNavy
    }

    /**
     * Nudges [color] darker (light theme) or lighter (dark theme) until it meets
     * at least [minRatio] contrast against [surface].
     */
    private fun ensureReadableOn(color: Color, surface: Color, darken: Boolean, minRatio: Double = 4.5): Color {
        if (contrastRatio(color, surface) >= minRatio) return color
        val target = if (darken) BrandDeepNavy else BrandWhite
        var fraction = 0.1f
        while (fraction <= 1.0f) {
            val candidate = lerp(color, target, fraction)
            if (contrastRatio(candidate, surface) >= minRatio) return candidate
            fraction += 0.1f
        }
        return target
    }

    fun applyBrandAccent(base: ColorScheme, accentHex: String, darkTheme: Boolean): ColorScheme {
        val seed = parseHexColor(accentHex) ?: return base
        if (darkTheme) {
            val primary = ensureReadableOn(
                color = lerp(seed, BrandWhite, 0.35f),
                surface = base.surface,
                darken = false,
                minRatio = 4.5
            )
            val onPrimary = onColorFor(primary)
            val container = lerp(seed, BrandDeepNavy, 0.62f)
            val onContainer = ensureReadableOn(
                color = lerp(seed, BrandWhite, 0.80f),
                surface = container,
                darken = false,
                minRatio = 4.5
            )
            return base.copy(
                primary = primary,
                onPrimary = onPrimary,
                primaryContainer = container,
                onPrimaryContainer = onContainer,
                secondary = lerp(primary, base.secondary, 0.25f),
                secondaryContainer = container,
                onSecondaryContainer = onContainer
            )
        } else {
            val primary = ensureReadableOn(
                color = seed,
                surface = base.surface,
                darken = true,
                minRatio = 4.5
            )
            val onPrimary = onColorFor(primary)
            val container = lerp(seed, BrandWhite, 0.86f)
            val onContainer = ensureReadableOn(
                color = lerp(seed, BrandDeepNavy, 0.45f),
                surface = container,
                darken = true,
                minRatio = 4.5
            )
            val secondary = ensureReadableOn(
                color = lerp(seed, BrandEmeraldAccessible, 0.20f),
                surface = base.surface,
                darken = true,
                minRatio = 4.5
            )
            return base.copy(
                primary = primary,
                onPrimary = onPrimary,
                primaryContainer = container,
                onPrimaryContainer = onContainer,
                secondary = secondary,
                onSecondary = onColorFor(secondary),
                secondaryContainer = container,
                onSecondaryContainer = onContainer
            )
        }
    }

    fun applyBrandSemanticColors(
        base: PosSemanticColors,
        accentHex: String,
        darkTheme: Boolean
    ): PosSemanticColors {
        val seed = parseHexColor(accentHex) ?: return base
        return if (darkTheme) {
            val lifted = lerp(seed, BrandWhite, 0.35f)
            val container = lerp(seed, BrandDeepNavy, 0.62f)
            val header = lerp(seed, BrandDeepNavy, 0.72f)
            base.copy(
                headerNavy = header,
                accentBlue = lifted,
                accentBlueContainer = container,
                chatBubbleOutgoing = container
            )
        } else {
            val primary = ensureReadableOn(seed, BrandWhite, darken = true, minRatio = 4.5)
            val container = lerp(seed, BrandWhite, 0.86f)
            base.copy(
                headerNavy = primary,
                accentBlue = primary,
                accentBlueContainer = container,
                chatBubbleOutgoing = container
            )
        }
    }
}
