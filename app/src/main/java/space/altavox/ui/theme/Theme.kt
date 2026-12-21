package space.altavox.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class PosSemanticColors(
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val border: Color,
    val mutedText: Color,
    val headerNavy: Color,
    val accentBlue: Color,
    val accentBlueContainer: Color,
    val chatBubbleIncoming: Color,
    val chatBubbleOutgoing: Color,
    val brandDeepGreen: Color = BrandDeepGreen,
    val brandEmerald: Color = BrandEmerald,
    val brandGold: Color = BrandGold,
    val brandGoldContainer: Color = BrandGoldContainerLight
)

val LocalPosColors = staticCompositionLocalOf {
    PosSemanticColors(
        success = BrandEmeraldAccessible,
        successContainer = BrandEmeraldContainerLight,
        warning = BrandGoldAccessible,
        warningContainer = BrandGoldContainerLight,
        danger = BrandError,
        dangerContainer = BrandErrorContainer,
        border = BrandNeutralBorder,
        mutedText = BrandMutedText,
        headerNavy = BrandDeepGreen,
        accentBlue = BrandDeepGreen,
        accentBlueContainer = BrandEmeraldContainerLight,
        chatBubbleIncoming = BrandWhite,
        chatBubbleOutgoing = BrandEmeraldContainerLight,
        brandDeepGreen = BrandDeepGreen,
        brandEmerald = BrandEmerald,
        brandGold = BrandGold,
        brandGoldContainer = BrandGoldContainerLight
    )
}

private val LightColorScheme = lightColorScheme(
    primary = BrandDeepGreen,
    onPrimary = BrandWhite,
    primaryContainer = BrandEmeraldContainerLight,
    onPrimaryContainer = BrandDeepGreen,
    secondary = BrandEmeraldAccessible,
    onSecondary = BrandWhite,
    secondaryContainer = BrandEmeraldContainerLight,
    onSecondaryContainer = BrandDeepGreen,
    tertiary = BrandGoldAccessible,
    onTertiary = BrandWhite,
    tertiaryContainer = BrandGoldContainerLight,
    onTertiaryContainer = BrandDeepNavy,
    background = BrandNeutralLight,
    onBackground = BrandDeepNavy,
    surface = BrandWhite,
    onSurface = BrandDeepNavy,
    surfaceVariant = BrandNeutralSurface,
    onSurfaceVariant = BrandSlateText,
    outline = BrandNeutralBorder,
    outlineVariant = BrandNeutralBorder,
    error = BrandError,
    onError = BrandWhite,
    errorContainer = BrandErrorContainer,
    onErrorContainer = BrandError
)

private val DarkColorScheme = darkColorScheme(
    primary = BrandEmerald,
    onPrimary = BrandDeepNavy,
    primaryContainer = BrandDeepGreen,
    onPrimaryContainer = BrandEmeraldContainerLight,
    secondary = BrandGold,
    onSecondary = BrandDeepNavy,
    secondaryContainer = BrandGoldContainerDark,
    onSecondaryContainer = BrandGoldContainerLight,
    tertiary = BrandEmerald,
    onTertiary = BrandDeepNavy,
    tertiaryContainer = BrandEmeraldContainerDark,
    onTertiaryContainer = BrandEmeraldContainerLight,
    background = BrandDeepNavy,
    onBackground = BrandOnDark,
    surface = BrandDeepNavySurface,
    onSurface = BrandOnDark,
    surfaceVariant = BrandDeepNavyVariant,
    onSurfaceVariant = BrandOnDarkVariant,
    outline = BrandDarkBorder,
    outlineVariant = BrandDarkBorder,
    error = BrandErrorDark,
    onError = BrandDeepNavy,
    errorContainer = BrandErrorContainerDark,
    onErrorContainer = BrandErrorContainer
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun UniversalPosTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    accentColorHex: String = "",
    content: @Composable () -> Unit
) {
    val colorScheme = remember(darkTheme, accentColorHex) {
        val base = if (darkTheme) DarkColorScheme else LightColorScheme
        BrandThemeEngine.applyBrandAccent(base, accentColorHex, darkTheme)
    }
    val semanticColors = remember(darkTheme, accentColorHex) {
        val base = if (darkTheme) {
            PosSemanticColors(
                success = BrandEmerald,
                successContainer = BrandEmeraldContainerDark,
                warning = BrandGold,
                warningContainer = BrandGoldContainerDark,
                danger = BrandErrorDark,
                dangerContainer = BrandErrorContainerDark,
                border = BrandDarkBorder,
                mutedText = BrandMutedTextDark,
                headerNavy = BrandDeepGreenDark,
                accentBlue = BrandEmerald,
                accentBlueContainer = BrandEmeraldContainerDark,
                chatBubbleIncoming = BrandDeepNavyVariant,
                chatBubbleOutgoing = BrandDeepGreen,
                brandDeepGreen = BrandDeepGreen,
                brandEmerald = BrandEmerald,
                brandGold = BrandGold,
                brandGoldContainer = BrandGoldContainerDark
            )
        } else {
            PosSemanticColors(
                success = BrandEmeraldAccessible,
                successContainer = BrandEmeraldContainerLight,
                warning = BrandGoldAccessible,
                warningContainer = BrandGoldContainerLight,
                danger = BrandError,
                dangerContainer = BrandErrorContainer,
                border = BrandNeutralBorder,
                mutedText = BrandMutedText,
                headerNavy = BrandDeepGreen,
                accentBlue = BrandDeepGreen,
                accentBlueContainer = BrandEmeraldContainerLight,
                chatBubbleIncoming = BrandWhite,
                chatBubbleOutgoing = BrandEmeraldContainerLight,
                brandDeepGreen = BrandDeepGreen,
                brandEmerald = BrandEmerald,
                brandGold = BrandGold,
                brandGoldContainer = BrandGoldContainerLight
            )
        }
        BrandThemeEngine.applyBrandSemanticColors(base, accentColorHex, darkTheme)
    }

    CompositionLocalProvider(LocalPosColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = AppShapes,
            content = content
        )
    }
}
