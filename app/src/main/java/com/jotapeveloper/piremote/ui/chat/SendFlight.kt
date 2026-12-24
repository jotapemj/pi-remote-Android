package com.jotapeveloper.piremote.ui.chat

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/**
 * The sent text lifting out of the composer as a bubble and flying to its
 * place in the chat (as Claude's app). The composer says where its text was;
 * the new bubble says where it lands and stays hidden until the flight ends.
 */
class SendFlight {
    /** The composer's text area, in root coordinates, kept up to date. */
    var field by mutableStateOf(Rect.Zero)
    /** The chat's content area (inside its padding), where a sent message lands at the top. */
    var chat = Rect.Zero
    var text by mutableStateOf<String?>(null)
        private set
    var from = Rect.Zero
        private set
    /** Where the bubble sits now (it moves while the chat scrolls). */
    var to by mutableStateOf<Rect?>(null)
    /** The chat's text style, as the bubble draws it. */
    var style by mutableStateOf<TextStyle?>(null)
    private var item: Long? = null
    var launch by mutableLongStateOf(0L)
        private set

    fun start(t: String) {
        from = field; text = t; to = null; item = null; launch++
    }

    /** The bubble for [id] showing [t]: is it the one in flight? The first one to match takes it. */
    fun claims(id: Long, t: String): Boolean {
        if (text == null || t != text) return false
        if (item == null) item = id
        return item == id
    }

    fun end() { text = null; to = null; item = null; height = 0f }

    /** Counts every prompt sent from the box, with or without a flight: the chat makes room at once. */
    var sends by mutableLongStateOf(0L)
        private set

    fun sent() { sends++ }

    /** The flying bubble's height in px (0 = none): the room the chat leaves for it. */
    var height = 0f
}

val LocalFlight = staticCompositionLocalOf { SendFlight() }

/** Bubble look, shared with [UserBubble]. */
internal val BUBBLE_PAD_H = 17.dp
internal val BUBBLE_PAD_V = 13.dp

/** Draws the flight above everything; nothing when there is none. */
@Composable
fun FlightLayer(f: SendFlight) {
    val text = f.text ?: return
    val c = Pi.colors
    val d = LocalDensity.current
    val measurer = rememberTextMeasurer()
    var origin by remember { mutableStateOf(Offset.Zero) }
    val form = remember(f.launch) { Animatable(0f) }
    val flyX = remember(f.launch) { Animatable(0f) }
    val flyY = remember(f.launch) { Animatable(0f) }
    val style = f.style ?: androidx.compose.material3.MaterialTheme.typography.bodyMedium
    // the bubble first forms where the text was typed: as wide as the text, not the box
    val padH = with(d) { BUBBLE_PAD_H.toPx() }
    val padV = with(d) { BUBBLE_PAD_V.toPx() }
    // the text wraps as the real bubble will (80 % of the screen), not as the box did:
    // the same lines all the way, so nothing reflows or gets cut when it lands
    val bubbleMax = with(d) { (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp * 0.8f).dp.toPx() } - 2 * padH
    val start = remember(f.launch, style) {
        val w = bubbleMax.coerceAtLeast(1f)
        val m = measurer.measure(text, style, constraints = Constraints(maxWidth = w.roundToInt())).size
        Rect(f.from.left - padH, f.from.top - padV, f.from.left + m.width + padH, f.from.top + m.height + padV)
    }
    // it flies to where the message will sit (right-aligned at the top of the chat),
    // not after the real bubble: that one slides while the chat settles. Once there,
    // it eases onto the real bubble and hands over.
    // The path is Claude's app, measured frame by frame: the bubble shows at once
    // and starts rising slowly; a moment later it sweeps right, done well before
    // the climb, which eases out. A curve, not a line.
    val settle = remember(f.launch) { Animatable(0f) }
    LaunchedEffect(f.launch) {
        launch { form.animateTo(1f, tween(40)) }
        // Claude's shape, slowed down and with soft ends: both legs start from
        // rest and land with no speed left, so the curve has no corners
        launch { flyX.animateTo(1f, tween(320, delayMillis = 110, easing = CubicBezierEasing(0.35f, 0f, 0.2f, 1f))) }
        flyY.animateTo(1f, tween(560, delayMillis = 40, easing = CubicBezierEasing(0.4f, 0f, 0.15f, 1f)))
        // landed before the echo: wait for it there; without it, the bubble fades
        val landed = withTimeoutOrNull(2500) { snapshotFlow { f.to }.first { it != null } }
        if (landed == null) form.animateTo(0f, tween(150))
        else settle.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
        f.end()
    }
    f.height = start.height
    val real = f.to
    val w = real?.width ?: start.width
    val h = real?.height ?: start.height
    val guess = Rect(f.chat.right - w, f.chat.top, f.chat.right, f.chat.top + h)
    val x = flyX.value
    val y = flyY.value
    val lerpF = { a: Float, b: Float, t: Float -> a + (b - a) * t }
    val path = Rect(lerpF(start.left, guess.left, x), lerpF(start.top, guess.top, y),
        lerpF(start.right, guess.right, x), lerpF(start.bottom, guess.bottom, y))
    val r = lerp(path, real ?: guess, settle.value)
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        val shape = RoundedCornerShape(18.dp)
        Box(
            Modifier.offset { IntOffset((r.left - origin.x).roundToInt(), (r.top - origin.y).roundToInt()) }
                .size(with(d) { r.width.toDp() }, with(d) { r.height.toDp() })
                .clip(shape)
                .background(c.you.copy(alpha = c.you.alpha * form.value))
                .border(1.dp, c.youRule.copy(alpha = c.youRule.alpha * form.value), shape)
                .padding(horizontal = BUBBLE_PAD_H, vertical = BUBBLE_PAD_V),
        ) {
            Text(text, style = style, color = androidx.compose.ui.graphics.lerp(c.fieldInk, c.youInk, flyX.value),
                modifier = Modifier.graphicsLayer { })
        }
    }
}
