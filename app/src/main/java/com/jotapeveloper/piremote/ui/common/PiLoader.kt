package com.jotapeveloper.piremote.ui.common

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

// pi's mark as a sliding puzzle: 4x4, 10 tiles, a 20-move cycle that closes
// seamlessly back on the logo, which then rests 1.5 s (web: piLoaderTick)
private val START = listOf(0, 1, 2, 4, 6, 8, 9, 11, 12, 15)
private val SEQ = listOf(6 to 7, 1 to 5, 0 to 1, 7 to 3, 11 to 10, 5 to 6, 4 to 0, 15 to 14, 12 to 13, 8 to 4, 13 to 12, 14 to 15,
    6 to 7, 9 to 13, 2 to 6, 3 to 2, 7 to 11, 10 to 9, 12 to 8, 13 to 12)
private const val STEP_MS = 380L
private const val HOLD_MS = 260L + 1500L
private val Glide = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

/** The pi loader (web: .spin2); [cell] is one tile's side. */
@Composable
fun PiLoader(modifier: Modifier = Modifier, cell: Float = 6f) {
    val pos = remember { mutableStateListOf(*START.toTypedArray()) }
    LaunchedEffect(Unit) {
        var step = 0
        while (true) {
            delay(if (step != 0 && step % SEQ.size == 0) HOLD_MS else STEP_MS)
            val (src, dst) = SEQ[step % SEQ.size]
            val i = pos.indexOf(src)
            if (i >= 0) pos[i] = dst
            step++
        }
    }
    val c = Pi.colors.dim
    Box(modifier.size((cell * 4).dp)) {
        pos.forEachIndexed { _, p ->
            val o by animateOffsetAsState(Offset((p % 4) * cell, (p / 4) * cell), tween(260, easing = Glide), label = "tile")
            // +.5: tiles overlap half a pixel, no seam mid-move
            Box(Modifier.offset { IntOffset(o.x.dp.roundToPx(), o.y.dp.roundToPx()) }.size((cell + 0.5f).dp).background(c))
        }
    }
}
