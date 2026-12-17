package com.focuslock.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * "Deep Orbit" palette: obsidian navy surfaces, electric cyan and violet
 * accents, crisp ice-white type. One source of truth for every screen, icon
 * and dialog so the whole app reads as a single premium product.
 */
object FocusColors {
    // Surfaces
    val Void = Color(0xFF050812)
    val Deep = Color(0xFF080D1A)
    val Surface = Color(0xFF0D1426)
    val CardTop = Color(0xFF15223D)
    val CardBottom = Color(0xFF0A1325)
    val Outline = Color(0xFF243354)

    // Electric accents
    val Cyan = Color(0xFF22D3EE)
    val Sky = Color(0xFF38BDF8)
    val Indigo = Color(0xFF6366F1)
    val Violet = Color(0xFFA855F7)
    val Magenta = Color(0xFFE879F9)
    val Emerald = Color(0xFF34D399)
    val Amber = Color(0xFFFBBF24)
    val Orange = Color(0xFFFB923C)
    val Rose = Color(0xFFFB7185)
    val Red = Color(0xFFF43F5E)

    // Type
    val TextPrimary = Color(0xFFEAF2FF)
    val TextSecondary = Color(0xFF9DB0D4)
    val TextMuted = Color(0xFF6B7FA6)

    // Signature gradients
    val PrimaryGradient = listOf(Color(0xFF22D3EE), Color(0xFF3B82F6), Color(0xFF4F46E5))
    val VioletGradient = listOf(Color(0xFFC084FC), Color(0xFFA855F7), Color(0xFF7C3AED))
    val DangerGradient = listOf(Color(0xFFFB7185), Color(0xFFF43F5E), Color(0xFFBE123C))
    val AmberGradient = listOf(Color(0xFFFDE68A), Color(0xFFFBBF24), Color(0xFFF97316))
}

private val FocusTypography = Typography(
    displayLarge = TextStyle(
        fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 46.sp,
        letterSpacing = (-0.5).sp
    ),
    displayMedium = TextStyle(
        fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 40.sp,
        letterSpacing = (-0.3).sp
    ),
    headlineLarge = TextStyle(
        fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp,
        letterSpacing = (-0.2).sp
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 32.sp
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 27.sp,
        letterSpacing = 0.2.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp,
        letterSpacing = 0.1.sp
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 17.sp,
        letterSpacing = 0.1.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 17.sp,
        letterSpacing = 0.6.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp,
        letterSpacing = 0.4.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium, fontSize = 10.sp, lineHeight = 14.sp,
        letterSpacing = 0.8.sp
    )
)

/** App-wide Material 3 theme: deep-space dark scheme, crisp type, soft shapes. */
@Composable
fun FocusLockTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = FocusColors.Cyan,
            onPrimary = Color(0xFF04121C),
            primaryContainer = Color(0xFF0E3A5C),
            onPrimaryContainer = Color(0xFFCFFAFE),
            secondary = FocusColors.Indigo,
            onSecondary = Color.White,
            secondaryContainer = Color(0xFF28306E),
            onSecondaryContainer = Color(0xFFE0E7FF),
            tertiary = FocusColors.Violet,
            onTertiary = Color.White,
            tertiaryContainer = Color(0xFF3B1D6E),
            onTertiaryContainer = Color(0xFFF3E8FF),
            background = FocusColors.Deep,
            onBackground = FocusColors.TextPrimary,
            surface = FocusColors.Surface,
            onSurface = FocusColors.TextPrimary,
            surfaceVariant = Color(0xFF16213A),
            onSurfaceVariant = FocusColors.TextSecondary,
            surfaceContainerLowest = Color(0xFF070B16),
            surfaceContainerLow = Color(0xFF0B1222),
            surfaceContainer = Color(0xFF0F1930),
            surfaceContainerHigh = Color(0xFF14213D),
            surfaceContainerHighest = Color(0xFF1A2A4B),
            outline = FocusColors.Outline,
            outlineVariant = Color(0xFF1C2A47),
            error = FocusColors.Rose,
            onError = Color(0xFF2B0510),
            errorContainer = Color(0xFF4C1220),
            onErrorContainer = Color(0xFFFFD9DE),
            scrim = Color.Black
        ),
        typography = FocusTypography,
        shapes = Shapes(
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(18.dp),
            large = RoundedCornerShape(24.dp)
        ),
        content = content
    )
}
