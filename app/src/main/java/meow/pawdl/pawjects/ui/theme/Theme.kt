package meow.pawdl.pawjects.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import meow.pawdl.pawjects.data.preferences.ThemeMode

private val AmoledDarkScheme = darkColorScheme(
    primary = IceCyan,
    onPrimary = IceCyanDeep,
    primaryContainer = IceCyanContainer,
    onPrimaryContainer = IceCyanSoft,
    secondary = IceCyanSoft,
    onSecondary = IceCyanDeep,
    secondaryContainer = SurfaceContainerHighDark,
    onSecondaryContainer = DarkOnSurface,
    tertiary = StatusSuccess,
    background = AmoledBlack,
    onBackground = DarkOnSurface,
    surface = AmoledBlack,
    onSurface = DarkOnSurface,
    surfaceVariant = SurfaceContainerLowDark,
    onSurfaceVariant = DarkOnSurfaceMuted,
    surfaceContainerLowest = AmoledBlack,
    surfaceContainerLow = SurfaceContainerLowDark,
    surfaceContainer = SurfaceContainerDark,
    surfaceContainerHigh = SurfaceContainerHighDark,
    surfaceContainerHighest = SurfaceContainerHighestDark,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = StatusError,
    errorContainer = StatusErrorContainer,
    onErrorContainer = StatusError
)

private val SoftDarkScheme = AmoledDarkScheme.copy(
    background = SoftDarkBackground,
    surface = SoftDarkBackground,
    surfaceVariant = SoftDarkContainerLow,
    surfaceContainerLowest = SoftDarkBackground,
    surfaceContainerLow = SoftDarkContainerLow,
    surfaceContainer = SoftDarkContainer,
    surfaceContainerHigh = SoftDarkContainerHigh,
    surfaceContainerHighest = SoftDarkContainerHighest
)

private val PawDLLightScheme = lightColorScheme(
    primary = LightCyanPrimary,
    onPrimary = LightContainerLowest,
    primaryContainer = LightCyanContainer,
    onPrimaryContainer = LightCyanOnContainer,
    secondary = LightCyanPrimary,
    onSecondary = LightContainerLowest,
    secondaryContainer = LightContainerHigh,
    onSecondaryContainer = LightOnSurface,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightBackground,
    onSurface = LightOnSurface,
    surfaceVariant = LightContainer,
    onSurfaceVariant = LightOnSurfaceMuted,
    surfaceContainerLowest = LightContainerLowest,
    surfaceContainerLow = LightContainerLow,
    surfaceContainer = LightContainer,
    surfaceContainerHigh = LightContainerHigh,
    surfaceContainerHighest = LightContainerHighest,
    outline = LightOutline,
    outlineVariant = LightContainerHigh,
    error = StatusError
)

@Composable
fun PawDLTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    amoledBlack: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val context = LocalContext.current
    val baseScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        isDark && amoledBlack -> AmoledDarkScheme
        isDark -> SoftDarkScheme
        else -> PawDLLightScheme
    }

    // Preserve true AMOLED #000000 -> #0E0E11 -> #151519 -> #1D1D23 -> #26262E ladder
    // even when dynamic Monet accent colors are enabled.
    val colorScheme = if (isDark && amoledBlack) {
        baseScheme.copy(
            background = AmoledBlack,
            surface = AmoledBlack,
            surfaceVariant = SurfaceContainerLowDark,
            surfaceContainerLowest = AmoledBlack,
            surfaceContainerLow = SurfaceContainerLowDark,
            surfaceContainer = SurfaceContainerDark,
            surfaceContainerHigh = SurfaceContainerHighDark,
            surfaceContainerHighest = SurfaceContainerHighestDark
        )
    } else {
        baseScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = PawDLTypography,
        shapes = PawDLShapes,
        content = content
    )
}
