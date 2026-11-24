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
    val chatBubbleOutgoing: Color,
    val elevatedSurface: Color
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
        chatBubbleOutgoing = AzureContainerLight,
        elevatedSurface = SoftElevated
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
    tertiaryContainer = Cobalt100,
    onTertiaryContainer = Cobalt900,
    background = IvoryBackground,
    onBackground = SlateNavy900,
    surface = PureWhiteSurface,
    onSurface = SlateNavy900,
    surfaceVariant = SoftSlateSurface,
    onSurfaceVariant = SlateNavy700,
    surfaceBright = SoftElevated,
    outline = SlateBorder200,
    outlineVariant = SlateBorder300,
    error = CrimsonError,
    onError = Color.White,
    errorContainer = CrimsonErrorContainer,
    onErrorContainer = CrimsonError
)

private val DarkColorScheme = darkColorScheme(
    primary = AzurePrimary500,
    onPrimary = SlateNavy950,
    primaryContainer = AzureContainerDark,
    onPrimaryContainer = AzureContainerLight,
    secondary = Emerald500,
    onSecondary = SlateNavy950,
    secondaryContainer = Emerald900,
    onSecondaryContainer = Emerald100,
    tertiary = Cobalt500,
    onTertiary = SlateNavy950,
    tertiaryContainer = Cobalt900,
    onTertiaryContainer = Cobalt100,
    background = DarkBackground,
    onBackground = Color(0xFFF2F4F7),
    surface = DarkSurface,
    onSurface = Color(0xFFF2F4F7),
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFD0D5DD),
    surfaceBright = DarkElevated,
    outline = SlateBorderDark,
    outlineVariant = Color(0xFF2A3A4A),
    error = CrimsonErrorDark,
    onError = SlateNavy950,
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
            warning = AmberWarningDark,
            warningContainer = Color(0xFF5B4315),
            danger = CrimsonErrorDark,
            dangerContainer = Color(0xFF69252B),
            border = SlateBorderDark,
            mutedText = SlateMuted400,
            headerNavy = DarkSurface,
            accentBlue = AzurePrimary500,
            accentBlueContainer = AzureContainerDark,
            chatBubbleIncoming = DarkSurfaceVariant,
            chatBubbleOutgoing = AzureContainerDark,
            elevatedSurface = DarkElevated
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
            chatBubbleOutgoing = AzureContainerLight,
            elevatedSurface = SoftElevated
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
