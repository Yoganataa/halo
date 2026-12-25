package me.yoganata.halo.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Neutral palette derived from the Quick Ball overlay: #2B2E33 charcoal, white glyph,
// #B32B2E33 ball, #E53935 recording red. No tinted accent colours in the app chrome.
val HaloBackground = Color(0xFF0B0B0D)
val HaloSurface = Color(0xFF17181B)
val HaloSurfaceHigh = Color(0xFF1F2125)
val HaloCharcoal = Color(0xFF2B2E33)
val HaloText = Color(0xFFF4F4F5)
val HaloTextMuted = Color(0xFFA6A8AF)
val HaloOutline = Color(0xFF4A4C54)
val HaloOutlineVariant = Color(0xFF2A2C32)

private val HaloColorScheme = darkColorScheme(
    primary = HaloText,
    onPrimary = Color(0xFF15161A),
    primaryContainer = HaloCharcoal,
    onPrimaryContainer = HaloText,
    inversePrimary = Color(0xFF8E9098),
    secondary = Color(0xFFC9CBD0),
    onSecondary = Color(0xFF202125),
    secondaryContainer = HaloCharcoal,
    onSecondaryContainer = Color(0xFFECECEF),
    tertiary = Color(0xFFB8BAC1),
    onTertiary = Color(0xFF1D1E22),
    tertiaryContainer = Color(0xFF34363C),
    onTertiaryContainer = Color(0xFFE6E6EA),
    error = Color(0xFFFF8A80),
    onError = Color(0xFF3B0908),
    errorContainer = Color(0xFF4A1015),
    onErrorContainer = Color(0xFFFFE3E3),
    background = HaloBackground,
    onBackground = HaloText,
    surface = HaloBackground,
    onSurface = HaloText,
    surfaceVariant = HaloSurfaceHigh,
    onSurfaceVariant = HaloTextMuted,
    outline = HaloOutline,
    outlineVariant = HaloOutlineVariant,
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFFE8E8EA),
    inverseOnSurface = Color(0xFF1E1F22),
    surfaceBright = HaloCharcoal,
    surfaceDim = Color(0xFF070708),
    surfaceContainerLowest = Color(0xFF08080A),
    surfaceContainerLow = Color(0xFF121214),
    surfaceContainer = HaloSurface,
    surfaceContainerHigh = HaloSurfaceHigh,
    surfaceContainerHighest = HaloCharcoal,
)

private val HaloShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    largeIncreased = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
    extraLargeIncreased = RoundedCornerShape(32.dp),
    extraExtraLarge = RoundedCornerShape(40.dp),
)

private val HaloTypography = Typography(
    displaySmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.3).sp,
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 24.sp,
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp,
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)

@Composable
fun HaloTheme(content: @Composable () -> Unit) {
    MaterialExpressiveTheme(
        colorScheme = HaloColorScheme,
        motionScheme = MotionScheme.expressive(),
        shapes = HaloShapes,
        typography = HaloTypography,
        content = content,
    )
}
