package com.jotapeveloper.piremote.ui.theme

import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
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
/** Every text size over the web's px values (10-12 px labels read tiny on a phone). */
const val UI_TEXT_SCALE = 1.25f

/** The chat's own scale: it read right at 1.15, the rest was small (JP). */
const val CHAT_TEXT_SCALE = 1.15f

/** A chat size in sp under the UI scale: what reads as [px] x [CHAT_TEXT_SCALE]. */
fun chatSp(px: Int) = px * CHAT_TEXT_SCALE / UI_TEXT_SCALE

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
    val c = animated(if (dark) family.dark else family.light)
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
    // sizes come from the web's px; on a phone they read small: all text one step up
    val d = LocalDensity.current
    CompositionLocalProvider(LocalPiColors provides c, LocalDensity provides Density(d.density, d.fontScale * UI_TEXT_SCALE)) {
        MaterialTheme(colorScheme = scheme, typography = PiTypography, content = content)
    }
}

/** A theme change fades every color into the new one (web: the html class swap with its transitions). */
@Composable
private fun animated(t: PiColors): PiColors {
    val spec = tween<Color>(380)
    return t.copy(
    panel = animateColorAsState(t.panel, spec, label = "panel").value,
    surface = animateColorAsState(t.surface, spec, label = "surface").value,
    raise = animateColorAsState(t.raise, spec, label = "raise").value,
    rule = animateColorAsState(t.rule, spec, label = "rule").value,
    ink = animateColorAsState(t.ink, spec, label = "ink").value,
    dim = animateColorAsState(t.dim, spec, label = "dim").value,
    faint = animateColorAsState(t.faint, spec, label = "faint").value,
    amber = animateColorAsState(t.amber, spec, label = "amber").value,
    mint = animateColorAsState(t.mint, spec, label = "mint").value,
    coral = animateColorAsState(t.coral, spec, label = "coral").value,
    onAmber = animateColorAsState(t.onAmber, spec, label = "onAmber").value,
    plate = animateColorAsState(t.plate, spec, label = "plate").value,
    askA = animateColorAsState(t.askA, spec, label = "askA").value,
    askB = animateColorAsState(t.askB, spec, label = "askB").value,
    lit = animateColorAsState(t.lit, spec, label = "lit").value,
    veil = animateColorAsState(t.veil, spec, label = "veil").value,
    mintWash = animateColorAsState(t.mintWash, spec, label = "mintWash").value,
    coralWash = animateColorAsState(t.coralWash, spec, label = "coralWash").value,
    add = animateColorAsState(t.add, spec, label = "add").value,
    del = animateColorAsState(t.del, spec, label = "del").value,
    head = animateColorAsState(t.head, spec, label = "head").value,
    headInk = animateColorAsState(t.headInk, spec, label = "headInk").value,
    box = animateColorAsState(t.box, spec, label = "box").value,
    boxInk = animateColorAsState(t.boxInk, spec, label = "boxInk").value,
    fieldInk = animateColorAsState(t.fieldInk, spec, label = "fieldInk").value,
    youInk = animateColorAsState(t.youInk, spec, label = "youInk").value,
    )
}
