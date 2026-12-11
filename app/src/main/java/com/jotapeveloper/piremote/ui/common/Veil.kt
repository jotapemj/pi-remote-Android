package com.jotapeveloper.piremote.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import com.jotapeveloper.piremote.ui.theme.Pi

/**
 * The dimming behind the sheets, drawn by the screen and not by each sheet:
 * it follows how far up the sheet is (rising, dragged, falling) instead of
 * flipping with its open/closed state. Several sheets: the highest wins.
 */
@Stable
class Veil {
    private val parts = mutableStateMapOf<Any, Float>()
    val value: Float get() = parts.values.maxOrNull() ?: 0f
    internal fun set(key: Any, v: Float) { parts[key] = v }
    internal fun drop(key: Any) { parts.remove(key) }
}

val LocalVeil = staticCompositionLocalOf { Veil() }

/** The veil itself; alpha is read at draw time, so it never recomposes the screen. */
@Composable
fun VeilLayer(veil: Veil) {
    val c = Pi.colors
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = veil.value }.background(c.veil))
}

/**
 * On a sheet's content column: reports how much of the sheet shows, 0..1.
 * The sheet's top is [SheetState.requireOffset] in its window; the full
 * height is the content plus the handle above it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Modifier.sheetVeil(state: SheetState): Modifier {
    val veil = LocalVeil.current
    val key = remember { Any() }
    val rootH = remember { mutableIntStateOf(0) }
    val full = remember { mutableIntStateOf(0) }
    LaunchedEffect(state) {
        snapshotFlow {
            val off = runCatching { state.requireOffset() }.getOrNull()
            if (off == null || rootH.intValue == 0 || full.intValue == 0) 0f
            else ((rootH.intValue - off) / full.intValue).coerceIn(0f, 1f)
        }.collect { veil.set(key, it) }
    }
    DisposableEffect(Unit) { onDispose { veil.drop(key) } }
    return onGloballyPositioned { co ->
        rootH.intValue = co.findRootCoordinates().size.height
        // handle gap = content top - sheet top; constant, so any moment will do
        val off = runCatching { state.requireOffset() }.getOrNull() ?: return@onGloballyPositioned
        val gap = (co.positionInRoot().y - off).coerceAtLeast(0f)
        full.intValue = (gap + co.size.height).toInt()
    }
}
