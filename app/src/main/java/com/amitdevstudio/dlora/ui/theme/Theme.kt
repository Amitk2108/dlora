package com.amitdevstudio.dlora.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

// Dlora blue (close to the blue download managers are known for) with an amber accent; files keep their own colours.
private val Light = lightColorScheme(
    primary = Color(0xFF1D5FE0), onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE6FF), onPrimaryContainer = Color(0xFF001A43),
    secondary = Color(0xFF4F5E7D), onSecondary = Color.White, secondaryContainer = Color(0xFFD8E2FF), onSecondaryContainer = Color(0xFF0B1A36),
    tertiary = Color(0xFFB45309), onTertiary = Color.White, tertiaryContainer = Color(0xFFFFDDB5), onTertiaryContainer = Color(0xFF2E1500),
    surface = Color(0xFFF7F9FF), surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF0F3FB),
    surfaceContainer = Color(0xFFEAEEF7), surfaceContainerHigh = Color(0xFFE3E8F1), surfaceContainerHighest = Color(0xFFDCE2EC),
    outlineVariant = Color(0xFFC6CCDA),
    // Screens (Scaffold) use background: it must match surface, not Material's stock lilac.
    background = Color(0xFFF7F9FF), onBackground = Color(0xFF181C22), onSurface = Color(0xFF181C22),
    surfaceVariant = Color(0xFFDCE2EC), onSurfaceVariant = Color(0xFF424854), outline = Color(0xFF727886),
    surfaceDim = Color(0xFFD8DCE4), surfaceBright = Color(0xFFF7F9FF),
    inverseSurface = Color(0xFF2D3139), inverseOnSurface = Color(0xFFEEF1F8), inversePrimary = Color(0xFF8AB4FF),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF8AB4FF), onPrimary = Color(0xFF002E6B),
    primaryContainer = Color(0xFF1B4BB0), onPrimaryContainer = Color(0xFFDCE6FF),
    secondary = Color(0xFFBCC7E6), onSecondary = Color(0xFF26314A), secondaryContainer = Color(0xFF39455E), onSecondaryContainer = Color(0xFFD8E2FF),
    tertiary = Color(0xFFFFB870), onTertiary = Color(0xFF4A2800), tertiaryContainer = Color(0xFF6E3A00), onTertiaryContainer = Color(0xFFFFDDB5),
    surface = Color(0xFF0E1219), surfaceContainerLowest = Color(0xFF090C12), surfaceContainerLow = Color(0xFF141922),
    surfaceContainer = Color(0xFF19202A), surfaceContainerHigh = Color(0xFF212833), surfaceContainerHighest = Color(0xFF2B333F),
    outlineVariant = Color(0xFF3A4352),
    background = Color(0xFF0E1219), onBackground = Color(0xFFE1E6F0), onSurface = Color(0xFFE1E6F0),
    surfaceVariant = Color(0xFF2B333F), onSurfaceVariant = Color(0xFFC0C7D4), outline = Color(0xFF8A92A0),
    surfaceDim = Color(0xFF0E1219), surfaceBright = Color(0xFF343A46),
    inverseSurface = Color(0xFFE1E6F0), inverseOnSurface = Color(0xFF2B313B), inversePrimary = Color(0xFF1D5FE0),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
/** [theme] is "system", "light", "dark" or "black" (pure black backgrounds for OLED screens). */
@Composable
fun DloraTheme(theme: String = "system", dynamic: Boolean = true, content: @Composable () -> Unit) {
    val dark = when (theme) {
        "light" -> false
        "dark", "black" -> true
        else -> isSystemInDarkTheme()
    }
    val ctx = LocalContext.current
    var scheme = when {
        dynamic && Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> Dark
        else -> Light
    }
    if (theme == "black") scheme = scheme.copy(
        background = Color.Black, surface = Color.Black, surfaceContainer = Color(0xFF101010),
        surfaceContainerHigh = Color(0xFF181818), surfaceContainerLow = Color(0xFF080808),
    )
    MaterialExpressiveTheme(colorScheme = scheme, motionScheme = MotionScheme.expressive()) {
        // Text outside a Surface (the first-start pages, the lock screen) took the default black, unreadable on the
        // dark and black themes; it takes the theme's own text colour instead.
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides scheme.onSurface, content = content)
    }
}
