package com.travellog.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.travellog.app.data.local.ThemeMode

data class TravelPalette(
    val isDark: Boolean,
    val paperBase: Color,
    val paperCard: Color,
    val paperInset: Color,
    val hairline: Color,
    val inkPrimary: Color,
    val inkMuted: Color,
    val terracotta: Color,      // Cobalt Sky primary action
    val terracottaSoft: Color,
    val hibiscus: Color,        // Hibiscus Rose energetic accent
    val hibiscusSoft: Color,
    val olive: Color,           // Emerald sync accent
    val oliveSoft: Color,
    val brass: Color,           // Sunburst Amber highlight
    val brassSoft: Color,
    val error: Color
)

val LightTravelPalette = TravelPalette(
    isDark = false,
    paperBase = PaperBase,
    paperCard = PaperCard,
    paperInset = PaperInset,
    hairline = InkHairline,
    inkPrimary = InkPrimary,
    inkMuted = InkMuted,
    terracotta = TerracottaStamp,
    terracottaSoft = TerracottaSoft,
    hibiscus = HibiscusRose,
    hibiscusSoft = HibiscusSoft,
    olive = AtlasOlive,
    oliveSoft = AtlasOliveSoft,
    brass = BrassGold,
    brassSoft = BrassGoldSoft,
    error = RustError
)

val DarkTravelPalette = TravelPalette(
    isDark = true,
    paperBase = NightPaper,
    paperCard = NightCard,
    paperInset = NightInset,
    hairline = NightHairline,
    inkPrimary = NightInk,
    inkMuted = NightMuted,
    terracotta = NightTerracotta,
    terracottaSoft = NightTerracotta.copy(alpha = 0.18f),
    hibiscus = NightHibiscus,
    hibiscusSoft = NightHibiscus.copy(alpha = 0.18f),
    olive = NightOlive,
    oliveSoft = NightOlive.copy(alpha = 0.18f),
    brass = NightBrass,
    brassSoft = NightBrass.copy(alpha = 0.18f),
    error = NightError
)

val LocalTravelPalette = staticCompositionLocalOf { LightTravelPalette }

private val LightScheme = lightColorScheme(
    primary = TerracottaStamp,
    onPrimary = Color.White,
    secondary = AtlasOlive,
    onSecondary = Color.White,
    tertiary = BrassGold,
    background = PaperBase,
    onBackground = InkPrimary,
    surface = PaperCard,
    onSurface = InkPrimary,
    surfaceVariant = PaperInset,
    onSurfaceVariant = InkMuted,
    outline = InkHairline,
    error = RustError
)

private val DarkScheme = darkColorScheme(
    primary = NightTerracotta,
    onPrimary = NightPaper,
    secondary = NightOlive,
    onSecondary = NightPaper,
    tertiary = NightBrass,
    background = NightPaper,
    onBackground = NightInk,
    surface = NightCard,
    onSurface = NightInk,
    surfaceVariant = NightInset,
    onSurfaceVariant = NightMuted,
    outline = NightHairline,
    error = NightError
)

@Composable
fun TravelLogTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val palette = if (useDark) DarkTravelPalette else LightTravelPalette
    val colorScheme = if (useDark) DarkScheme else LightScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                @Suppress("DEPRECATION")
                window.statusBarColor = Color.Transparent.toArgb()
                @Suppress("DEPRECATION")
                window.navigationBarColor = Color.Transparent.toArgb()
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !useDark
                    isAppearanceLightNavigationBars = !useDark
                }
            }
        }
    }

    CompositionLocalProvider(LocalTravelPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = TravelLogTypography,
            content = content
        )
    }
}
