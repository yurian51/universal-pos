package com.example.ui.theme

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
        headerNavy = SlateNavy900,
        accentBlue = AzurePrimary600,
        accentBlueContainer = AzureContainerLight,
        chatBubbleIncoming = PureWhiteSurface,
        chatBubbleOutgoing = AzureContainerLight
    )
}

private val LightColorScheme = lightColorScheme(
    primary = Emerald600,
    onPrimary = Color.White,
    primaryContainer = Emerald100,
    onPrimaryContainer = Emerald900,
    secondary = AzurePrimary600,
    onSecondary = Color.White,
    secondaryContainer = AzureContainerLight,
    onSecondaryContainer = AzureContainerDark,
    tertiary = SlateNavy800,
    onTertiary = Color.White,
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
    primary = Emerald500,
    onPrimary = SlateNavy900,
    primaryContainer = Emerald900,
    onPrimaryContainer = Emerald100,
    secondary = AzurePrimary500,
    onSecondary = SlateNavy900,
    secondaryContainer = AzureContainerDark,
    onSecondaryContainer = AzureContainerLight,
    tertiary = SlateNavy700,
    onTertiary = Color.White,
    background = DarkBackground,
    onBackground = IvoryBackground,
    surface = DarkSurface,
    onSurface = IvoryBackground,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = SlateBorder200,
    outline = SlateBorderDark,
    error = Color(0xFFF87171),
    onError = SlateNavy900,
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = CrimsonErrorContainer
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp)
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
            warning = Color(0xFFFBBF24),
            warningContainer = Color(0xFF78350F),
            danger = Color(0xFFF87171),
            dangerContainer = Color(0xFF7F1D1D),
            border = SlateBorderDark,
            mutedText = Color(0xFF94A3B8),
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
            headerNavy = SlateNavy900,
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
