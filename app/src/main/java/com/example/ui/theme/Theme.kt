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
    primary = AzurePrimary600,
    onPrimary = Color.White,
    primaryContainer = AzureContainerLight,
    onPrimaryContainer = AzureContainerDark,
    secondary = Emerald600,
    onSecondary = Color.White,
    secondaryContainer = Emerald100,
    onSecondaryContainer = Emerald900,
    tertiary = Cobalt600,
    onTertiary = Color.White,
    background = Color(0xFFF1F6FA),
    onBackground = SlateNavy900,
    surface = Color(0xFFF9FCFE),
    onSurface = SlateNavy900,
    surfaceVariant = Color(0xFFEAF1F6),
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
    secondary = Emerald500,
    onSecondary = SlateNavy900,
    secondaryContainer = Emerald900,
    onSecondaryContainer = Emerald100,
    tertiary = Color(0xFF8DA5FF),
    onTertiary = SlateNavy900,
    background = Color(0xFF101A24),
    onBackground = Color(0xFFF1F6FA),
    surface = Color(0xFF17232F),
    onSurface = Color(0xFFF1F6FA),
    surfaceVariant = Color(0xFF22313E),
    onSurfaceVariant = Color(0xFFD0DCE5),
    outline = SlateBorderDark,
    error = Color(0xFFFF7B83),
    onError = SlateNavy900,
    errorContainer = Color(0xFF69252B),
    onErrorContainer = Color(0xFFFFD9DC)
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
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
