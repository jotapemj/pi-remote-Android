package com.jotapeveloper.piremote.ui.common

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.jotapeveloper.piremote.ui.chat.pressable
import com.jotapeveloper.piremote.ui.theme.Pi

class PressItem(val icon: Int, val label: String, val bad: Boolean = false, val run: () -> Unit)

/** Where the finger last went down on a row, and whether its menu is up. */
@Stable
class PressMenuState {
    var at by mutableStateOf(Offset.Zero)
    var shown by mutableStateOf(false)
}

/**
 * Remembers where the finger lands, without taking the touch: the row keeps
 * its own click, ripple and long press. Put it on the same box the menu sits in.
 */
fun Modifier.pressPoint(s: PressMenuState): Modifier = pointerInput(s) {
    awaitEachGesture { s.at = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).position }
}

/**
 * A long press menu that opens at the finger, to its right (to its left or
 * above when the screen ends), growing from that corner (web: ctxAt).
 */
@Composable
fun PressMenu(s: PressMenuState, items: List<PressItem>) {
    if (!s.shown) return
    val c = Pi.colors
    val gap = with(LocalDensity.current) { 6.dp.roundToPx() }
    val edge = with(LocalDensity.current) { 8.dp.roundToPx() }
    var origin by remember { mutableStateOf(TransformOrigin(0f, 0f)) }
    val place = remember(s.at) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
                val fx = anchorBounds.left + s.at.x.toInt()
                val fy = anchorBounds.top + s.at.y.toInt()
                val right = fx + gap + popupContentSize.width <= windowSize.width - edge
                val down = fy + popupContentSize.height <= windowSize.height - edge
                val x = if (right) fx + gap else (fx - gap - popupContentSize.width).coerceAtLeast(edge)
                val y = if (down) fy else (fy - popupContentSize.height).coerceAtLeast(edge)
                origin = TransformOrigin(if (right) 0f else 1f, if (down) 0f else 1f)
                return IntOffset(x, y)
            }
        }
    }
    val seen = remember { MutableTransitionState(false).apply { targetState = true } }
    val tr = rememberTransition(seen, "menu")
    val k by tr.animateFloat({ tween(if (seen.targetState) 170 else 120) }, "k") { if (it) 1f else 0f }
    LaunchedEffect(seen.currentState, seen.targetState) { if (!seen.targetState && !seen.currentState) s.shown = false }
    Popup(place, onDismissRequest = { seen.targetState = false }, properties = PopupProperties(focusable = true)) {
        val shape = RoundedCornerShape(12.dp)
        Column(
            Modifier.graphicsLayer {
                alpha = k; scaleX = 0.9f + 0.1f * k; scaleY = 0.9f + 0.1f * k; transformOrigin = origin
            }.shadow(10.dp, shape).clip(shape).background(c.surface).border(1.dp, c.rule, shape)
                .width(IntrinsicSize.Max).widthIn(min = 180.dp).padding(vertical = 6.dp),
        ) {
            for (m in items) Row(
                Modifier.fillMaxWidth().pressable(m.label) { seen.targetState = false; m.run() }.padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                Icon(painterResource(m.icon), null, Modifier.size(20.dp), tint = if (m.bad) c.coral else c.dim)
                Text(m.label.replaceFirstChar { it.titlecase() }, fontSize = 14.sp, color = if (m.bad) c.coral else c.ink)
            }
        }
    }
}
