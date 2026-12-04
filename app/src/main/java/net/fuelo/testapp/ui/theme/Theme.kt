package net.fuelo.testapp.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val FueloBlue = Color(0xFF1A73E8)
private val FueloBlueDark = Color(0xFF8AB4F8)
private val CheapestGreen = Color(0xFF137333)
private val SurfaceLight = Color(0xFFFFFFFF)
private val SurfaceVariantLight = Color(0xFFF1F3F4)
private val SurfaceDark = Color(0xFF141820)
private val SurfaceVariantDark = Color(0xFF1F2530)

val LightColors = lightColorScheme(
    primary = FueloBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD2E3FC),
    onPrimaryContainer = Color(0xFF041E49),
    secondary = CheapestGreen,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCEEAD6),
    onSecondaryContainer = Color(0xFF0D652D),
    surface = SurfaceLight,
    onSurface = Color(0xFF202124),
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = Color(0xFF5F6368),
    background = SurfaceLight
)

val DarkColors = darkColorScheme(
    primary = FueloBlueDark,
    onPrimary = Color(0xFF062E6F),
    primaryContainer = Color(0xFF0842A0),
    onPrimaryContainer = Color(0xFFD2E3FC),
    secondary = Color(0xFF81C995),
    onSecondary = Color(0xFF0D652D),
    secondaryContainer = Color(0xFF0F5223),
    onSecondaryContainer = Color(0xFFCEEAD6),
    surface = SurfaceDark,
    onSurface = Color(0xFFE8EAED),
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = Color(0xFF9AA0A6),
    background = SurfaceDark
)

@Composable
fun FueloTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
