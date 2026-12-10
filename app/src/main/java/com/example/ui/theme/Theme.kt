package com.example.ui.theme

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.model.ThemeMode

private val BivaDarkColorScheme = darkColorScheme(
    primary = BivaVioletSoft,
    onPrimary = Color.White,
    primaryContainer = BivaDeepBlue,
    onPrimaryContainer = Color(0xFFDCE4FF),
    secondary = BivaCyanBright,
    onSecondary = Color(0xFF002029),
    secondaryContainer = Color(0xFF0D3554),
    onSecondaryContainer = Color(0xFFC2F3FF),
    tertiary = BivaViolet,
    onTertiary = Color.White,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFAEB9DB),
    outline = DarkOutline,
    error = CallDeclineRed,
    onError = Color.White
)

private val BivaLightColorScheme = lightColorScheme(
    primary = BivaRoyalBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E6FF),
    onPrimaryContainer = BivaDeepBlue,
    secondary = BivaViolet,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFECE6FF),
    onSecondaryContainer = Color(0xFF28127A),
    tertiary = BivaCyan,
    onTertiary = Color(0xFF002029),
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = Color(0xFF465275),
    outline = LightOutline,
    error = CallDeclineRed,
    onError = Color.White
)

val BivaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun BivaConnectTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> BivaDarkColorScheme
        else -> BivaLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = BivaTypography,
        shapes = BivaShapes,
        content = content
    )
}
