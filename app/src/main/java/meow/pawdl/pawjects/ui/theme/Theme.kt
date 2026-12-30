package meow.pawdl.pawjects.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import meow.pawdl.pawjects.data.preferences.ThemeMode

private val AmoledDarkScheme = darkColorScheme(
    primary = IceCyan,
    onPrimary = IceCyanDeep,
    primaryContainer = IceCyanContainer,
    onPrimaryContainer = IceCyanSoft,
    secondary = IceCyanSoft,
    onSecondary = IceCyanDeep,
    secondaryContainer = SurfaceHigh,
    onSecondaryContainer = DarkOnSurface,
    tertiary = StatusSuccess,
    background = AmoledBlack,
    onBackground = DarkOnSurface,
    surface = AmoledBlack,
    onSurface = DarkOnSurface,
    surfaceVariant = SurfaceObsidian,
    onSurfaceVariant = DarkOnSurfaceMuted,
    surfaceContainerLowest = AmoledBlack,
    surfaceContainerLow = SurfaceObsidian,
    surfaceContainer = SurfaceElevated,
    surfaceContainerHigh = SurfaceHigh,
    surfaceContainerHighest = SurfaceHigh,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = StatusError,
    errorContainer = StatusErrorContainer,
    onErrorContainer = StatusError
)

private val SoftDarkScheme = AmoledDarkScheme.copy(
    background = SoftDarkBackground,
    surface = SoftDarkBackground,
    surfaceContainerLowest = SoftDarkBackground,
    surfaceContainerLow = SoftDarkSurface,
    surfaceContainer = SoftDarkSurface,
    surfaceContainerHigh = SoftDarkSurfaceHigh,
    surfaceContainerHighest = SoftDarkSurfaceHigh
)

private val PawDLLightScheme = lightColorScheme(
    primary = LightCyanPrimary,
    onPrimary = LightSurface,
    primaryContainer = LightCyanContainer,
    onPrimaryContainer = LightCyanOnContainer,
    secondary = LightCyanPrimary,
    onSecondary = LightSurface,
    secondaryContainer = LightSurfaceMuted,
    onSecondaryContainer = LightOnSurface,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightBackground,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceMuted,
    onSurfaceVariant = LightOnSurfaceMuted,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurfaceMuted,
    surfaceContainerHighest = LightSurfaceMuted,
    outline = LightOutline,
    outlineVariant = LightOutline,
    error = StatusError
)

val PawDLShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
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

    val colorScheme = if (isDark && amoledBlack) {
        baseScheme.copy(
            background = AmoledBlack,
            surface = AmoledBlack,
            surfaceContainerLowest = AmoledBlack,
            surfaceContainerLow = SurfaceObsidian,
            surfaceContainer = SurfaceElevated,
            surfaceContainerHigh = SurfaceHigh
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
