package com.example.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val LightColorScheme = lightColorScheme(
    primary = InkNavy,
    onPrimary = Color.White,
    primaryContainer = CobaltContainer,
    onPrimaryContainer = InkNavy,
    secondary = SageNote,
    onSecondary = Color.White,
    secondaryContainer = SageNoteContainer,
    onSecondaryContainer = Color(0xFF0E3929),
    tertiary = AmberReport,
    onTertiary = Color.White,
    tertiaryContainer = AmberReportContainer,
    onTertiaryContainer = Color(0xFF472504),
    background = IvoryPaper,
    onBackground = InkCharcoal,
    surface = IvoryPaper,
    onSurface = InkCharcoal,
    surfaceVariant = WarmParchment,
    onSurfaceVariant = InkMuted,
    surfaceContainerLowest = CardPaper,
    surfaceContainerLow = Color(0xFFFDFBF8),
    surfaceContainer = WarmParchment,
    surfaceContainerHigh = SoftStone,
    surfaceContainerHighest = Color(0xFFE1D8CA),
    outline = OutlineStone,
    outlineVariant = Color(0xFFE4DDD1),
    error = ErrorRed,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = Color(0xFF410002)
)

private val DarkColorScheme = darkColorScheme(
    primary = CobaltBright,
    onPrimary = Color(0xFF0D1B38),
    primaryContainer = CobaltContainerDark,
    onPrimaryContainer = Color(0xFFD8E4FF),
    secondary = SageNoteDark,
    onSecondary = Color(0xFF0B2C1F),
    secondaryContainer = SageNoteContainerDark,
    onSecondaryContainer = Color(0xFFBFEFD9),
    tertiary = AmberReportDark,
    onTertiary = Color(0xFF3E2208),
    tertiaryContainer = AmberReportContainerDark,
    onTertiaryContainer = Color(0xFFFFDFBE),
    background = DarkPaperBg,
    onBackground = DarkTextPrimary,
    surface = DarkPaperBg,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceMid,
    onSurfaceVariant = DarkTextMuted,
    surfaceContainerLowest = Color(0xFF0B0E15),
    surfaceContainerLow = DarkSurfaceLow,
    surfaceContainer = DarkSurfaceMid,
    surfaceContainerHigh = DarkSurfaceHigh,
    surfaceContainerHighest = Color(0xFF2E384E),
    outline = DarkOutline,
    outlineVariant = Color(0xFF263044),
    error = ErrorDark,
    onError = Color(0xFF690005),
    errorContainer = ErrorContainerDark,
    onErrorContainer = Color(0xFFFFDAD6)
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun NoteBridgeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode && view.context is Activity) {
        SideEffect {
            val window = (view.context as Activity).window
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
