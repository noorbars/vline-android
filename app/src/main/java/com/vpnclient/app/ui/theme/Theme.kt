package com.vpnclient.app.ui.theme

import android.app.Activity
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = PrimaryBlue,
    secondary = AccentGreen,
    background = GlassDarkBg,
    surface = GlassDarkCard,
    onPrimary = TextLightPrimary,
    onSecondary = TextLightPrimary,
    onBackground = TextLightPrimary,
    onSurface = TextLightPrimary
)

private val LightColorScheme = lightColorScheme(
    primary = PrimaryBlue,
    secondary = AccentGreen,
    background = BackgroundLight,
    surface = SurfaceCardLight,
    onPrimary = TextLightPrimary,
    onSecondary = TextLightPrimary,
    onBackground = TextDarkPrimary,
    onSurface = TextDarkPrimary
)

@Composable
fun VpnClientTheme(
    isDarkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val appColors = LightAppColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            window?.let {
                it.statusBarColor = appColors.background.toArgb()
                it.navigationBarColor = appColors.background.toArgb()
                WindowCompat.getInsetsController(it, view).isAppearanceLightStatusBars = !isDarkTheme
                WindowCompat.getInsetsController(it, view).isAppearanceLightNavigationBars = !isDarkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = if (isDarkTheme) DarkColorScheme else LightColorScheme,
        typography = Typography
    ) {
        CompositionLocalProvider(
            LocalLayoutDirection provides LayoutDirection.Rtl,
            LocalAppColors provides appColors,
            LocalTextStyle provides TextStyle(
                fontFamily = VazirmatnFontFamily,
                color = appColors.textPrimary
            )
        ) {
            content()
        }
    }
}
