package space.altavox.ui.theme

import androidx.compose.ui.graphics.Color

// Official Universal POS Brand Palette
val BrandDeepGreen = Color(0xFF0B3D2E)
val BrandDeepGreenDark = Color(0xFF06251B)
val BrandDeepGreenMid = Color(0xFF11523E)
val BrandEmerald = Color(0xFF00C853)
val BrandEmeraldAccessible = Color(0xFF00873A) // >= 4.5:1 with white text
val BrandEmeraldContainerLight = Color(0xFFE0F7E9)
val BrandEmeraldContainerDark = Color(0xFF0D4731)

val BrandGold = Color(0xFFF9B233)
val BrandGoldAccessible = Color(0xFF9A6300) // >= 4.5:1 with white text
val BrandGoldContainerLight = Color(0xFFFFF4DC)
val BrandGoldContainerDark = Color(0xFF4D3608)

val BrandDeepNavy = Color(0xFF081826)
val BrandDeepNavySurface = Color(0xFF0F2233)
val BrandDeepNavyVariant = Color(0xFF172E42)

val BrandWhite = Color(0xFFFFFFFF)
val BrandNeutralLight = Color(0xFFF5F7FA)
val BrandNeutralSurface = Color(0xFFEDF1F5)
val BrandNeutralBorder = Color(0xFFDCE4EC)
val BrandDarkBorder = Color(0xFF243B4E)

val BrandSlateText = Color(0xFF334756)
val BrandMutedText = Color(0xFF5A6B7A)
val BrandMutedTextDark = Color(0xFF9EB0C0)
val BrandOnDark = Color(0xFFF2F6FA)
val BrandOnDarkVariant = Color(0xFFC8D6E2)

val BrandError = Color(0xFFC62828)
val BrandErrorContainer = Color(0xFFFFEBEE)
val BrandErrorDark = Color(0xFFFF8A80)
val BrandErrorContainerDark = Color(0xFF5F1E22)

// Backwards-compatible aliases mapped cleanly onto the official Universal POS brand tokens
val SlateNavy900 = BrandDeepNavy
val SlateNavy800 = BrandDeepNavySurface
val SlateNavy700 = BrandSlateText
val SlateMuted500 = BrandMutedText
val SlateBorder200 = BrandNeutralBorder
val SlateBorderDark = BrandDarkBorder

val AzurePrimary600 = BrandDeepGreen
val AzurePrimary500 = BrandEmerald
val AzureContainerLight = BrandEmeraldContainerLight
val AzureContainerDark = BrandEmeraldContainerDark

val Emerald600 = BrandEmeraldAccessible
val Emerald500 = BrandEmerald
val Emerald100 = BrandEmeraldContainerLight
val Emerald900 = BrandDeepGreen

val Cobalt600 = BrandDeepGreenMid
val Cobalt100 = BrandGoldContainerLight
val Cobalt900 = BrandDeepNavyVariant

val IvoryBackground = BrandNeutralLight
val PureWhiteSurface = BrandWhite
val SoftSlateSurface = BrandNeutralSurface

val DarkBackground = BrandDeepNavy
val DarkSurface = BrandDeepNavySurface
val DarkSurfaceVariant = BrandDeepNavyVariant

val AmberWarning = BrandGoldAccessible
val AmberWarningContainer = BrandGoldContainerLight
val CrimsonError = BrandError
val CrimsonErrorContainer = BrandErrorContainer
