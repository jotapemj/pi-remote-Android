package com.jotapeveloper.piremote.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

val LocalPiColors = staticCompositionLocalOf { PiDark }

/** Token access: `Pi.colors.amber`. */
object Pi {
    val colors: PiColors
        @Composable @ReadOnlyComposable get() = LocalPiColors.current
}

/**
 * App theme. Our tokens are the source of truth; Material's scheme is
 * derived from them so stock components (dialogs, sliders) don't clash.
 */
@Composable
fun PiTheme(
    family: ThemeFamily = ThemeFamily.PI,
    mode: ThemeMode = ThemeMode.AUTO,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        ThemeMode.AUTO -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val c = if (dark) family.dark else family.light
    val scheme = if (c.isDark) {
        darkColorScheme(
            primary = c.amber, onPrimary = c.onAmber,
            background = c.panel, onBackground = c.ink,
            surface = c.surface, onSurface = c.ink,
            surfaceVariant = c.raise, onSurfaceVariant = c.dim,
            outline = c.rule, error = c.coral, scrim = c.veil,
        )
    } else {
        lightColorScheme(
            primary = c.amber, onPrimary = c.onAmber,
            background = c.panel, onBackground = c.ink,
            surface = c.surface, onSurface = c.ink,
            surfaceVariant = c.raise, onSurfaceVariant = c.dim,
            outline = c.rule, error = c.coral, scrim = c.veil,
        )
    }
    CompositionLocalProvider(LocalPiColors provides c) {
        MaterialTheme(colorScheme = scheme, typography = PiTypography, content = content)
    }
}
