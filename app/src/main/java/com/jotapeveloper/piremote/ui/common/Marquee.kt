package com.jotapeveloper.piremote.ui.common

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * One line that slides what doesn't fit instead of cutting it (web: .mq).
 * Measured, not guessed: only real overflow moves. One pass and stop, the
 * endless loop makes dizzy; a touch plays it again. Ellipsis at rest, faded
 * edges while it runs. Off with animations off.
 */
@Composable
fun MarqueeText(text: String, modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current, color: Color = Color.Unspecified) {
    val ctx = LocalContext.current
    val still = remember { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier.clipToBounds()) {
        val box = constraints.maxWidth
        val full = remember(text, style) { measurer.measure(text, style, maxLines = 1, softWrap = false).size.width }
        val over = full - box
        val moves = !still && box > 0 && over > with(density) { 3.dp.toPx() }
        var run by remember { mutableStateOf(false) }
        var replay by remember { mutableIntStateOf(0) }
        val x = remember { Animatable(0f) }
        LaunchedEffect(text, box, replay) {
            if (!moves) { run = false; x.snapTo(0f); return@LaunchedEffect }
            val shift = -(over + with(density) { 4.dp.toPx() })
            val ms = ((over / density.density / 26f + 6f) * 1000).toInt()
            run = true
            x.snapTo(0f)
            x.animateTo(0f, keyframes {
                durationMillis = ms
                0f at (ms * 0.14f).toInt() using LinearEasing
                shift at (ms * 0.46f).toInt() using LinearEasing
                shift at (ms * 0.54f).toInt() using LinearEasing
                0f at (ms * 0.86f).toInt()
            })
            run = false
        }
        val tap = Modifier.pointerInput(moves) {
            if (!moves) return@pointerInput
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    if (e.changes.any { it.pressed && !it.previousPressed } && !run) replay++
                }
            }
        }
        if (!run) {
            Text(text, tap.fillMaxWidth(), style = style, color = color, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        } else {
            val edge = with(density) { 12.dp.toPx() }
            Text(text, tap.fillMaxWidth().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
                drawContent()
                val f = edge / size.width
                // each edge fades only while text hides behind it: left once it moved, right until the end shows
                val l = (-x.value / edge).coerceIn(0f, 1f)
                val r = ((over + x.value) / edge).coerceIn(0f, 1f)
                drawRect(Brush.horizontalGradient(0f to Color.Black.copy(alpha = 1f - l), f to Color.Black,
                    1f - f to Color.Black, 1f to Color.Black.copy(alpha = 1f - r)),
                    blendMode = BlendMode.DstIn)
            }.wrapContentWidth(Alignment.Start, unbounded = true).graphicsLayer { translationX = x.value },
                style = style, color = color, maxLines = 1, softWrap = false)
        }
    }
}
