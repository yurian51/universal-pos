package space.altavox.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
    val chatBubbleOutgoing: Color
)

val LocalPosColors = staticCompositionLocalOf {
    PosSemanticColors(
        success = Emerald600,
        successContainer = Emerald100,
        warning = AmberWarning,
        warningContainer = AmberWarningContainer,
        danger = CrimsonError,
        dangerContainer = CrimsonErrorContainer,
        border = SlateBorder200,
        mutedText = SlateMuted500,
        headerNavy = AzureContainerDark,
        accentBlue = AzurePrimary600,
        accentBlueContainer = AzureContainerLight,
        chatBubbleIncoming = PureWhiteSurface,
        chatBubbleOutgoing = AzureContainerLight
    )
}

private val LightColorScheme = lightColorScheme(
    primary = AzurePrimary600,
    onPrimary = Color.White,
    primaryContainer = AzureContainerLight,
    onPrimaryContainer = AzureContainerDark,
    secondary = AzurePrimary600,
    onSecondary = Color.White,
    secondaryContainer = AzureContainerLight,
    onSecondaryContainer = AzureContainerDark,
    tertiary = SlateNavy700,
    onTertiary = Color.White,
    tertiaryContainer = Cobalt100,
    onTertiaryContainer = SlateNavy900,
    background = IvoryBackground,
    onBackground = SlateNavy900,
    surface = PureWhiteSurface,
    onSurface = SlateNavy900,
    surfaceVariant = SoftSlateSurface,
    onSurfaceVariant = SlateNavy700,
    outline = SlateBorder200,
    error = CrimsonError,
    onError = Color.White,
    errorContainer = CrimsonErrorContainer,
    onErrorContainer = CrimsonError
)

private val DarkColorScheme = darkColorScheme(
    primary = AzurePrimary500,
    onPrimary = SlateNavy900,
    primaryContainer = AzureContainerDark,
    onPrimaryContainer = AzureContainerLight,
    secondary = AzurePrimary500,
    onSecondary = SlateNavy900,
    secondaryContainer = AzureContainerDark,
    onSecondaryContainer = AzureContainerLight,
    tertiary = Color(0xFF9AB9C9),
    onTertiary = SlateNavy900,
    tertiaryContainer = Color(0xFF29414E),
    onTertiaryContainer = Color(0xFFD8E8EF),
    background = DarkBackground,
    onBackground = Color(0xFFF2F6F8),
    surface = DarkSurface,
    onSurface = Color(0xFFF2F6F8),
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFD0DCE3),
    outline = SlateBorderDark,
    error = Color(0xFFFF7B83),
    onError = SlateNavy900,
    errorContainer = Color(0xFF69252B),
    onErrorContainer = Color(0xFFFFD9DC)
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
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) {
        PosSemanticColors(
            success = Emerald500,
            successContainer = Emerald900,
            warning = Color(0xFFFFD166),
            warningContainer = Color(0xFF5B4315),
            danger = Color(0xFFFF7B83),
            dangerContainer = Color(0xFF69252B),
            border = SlateBorderDark,
            mutedText = Color(0xFF98A2B3),
            headerNavy = DarkSurface,
            accentBlue = AzurePrimary500,
            accentBlueContainer = AzureContainerDark,
            chatBubbleIncoming = DarkSurfaceVariant,
            chatBubbleOutgoing = AzureContainerDark
        )
    } else {
        PosSemanticColors(
            success = Emerald600,
            successContainer = Emerald100,
            warning = AmberWarning,
            warningContainer = AmberWarningContainer,
            danger = CrimsonError,
            dangerContainer = CrimsonErrorContainer,
            border = SlateBorder200,
            mutedText = SlateMuted500,
            headerNavy = AzureContainerDark,
            accentBlue = AzurePrimary600,
            accentBlueContainer = AzureContainerLight,
            chatBubbleIncoming = PureWhiteSurface,
            chatBubbleOutgoing = AzureContainerLight
        )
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
