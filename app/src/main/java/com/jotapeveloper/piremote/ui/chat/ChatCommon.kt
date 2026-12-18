package com.jotapeveloper.piremote.ui.chat

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.logic.ToolKind
import com.jotapeveloper.piremote.ui.theme.Pi

/** Web easing for opening and closing (cubic-bezier(.32,.72,0,1)). */
val PiEase = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
/** Web easing for the shine and the meter (cubic-bezier(.45,0,.15,1)). */
val PiSoft = CubicBezierEasing(0.45f, 0f, 0.15f, 1f)

/** Tap target without the Material ripple: rows of the chat stay quiet. */
fun Modifier.pressable(label: String? = null, onClick: () -> Unit): Modifier = composed {
    clickable(
        interactionSource = remember { MutableInteractionSource() }, indication = null,
        role = Role.Button, onClickLabel = label, onClick = onClick,
    )
}

/** Light sweeping a label while it is live (web: .shine, 2.8 s); [reverse]: the other way (thinking, JP). */
@Composable
fun shineBrush(base: Color, light: Color, reverse: Boolean = false): Brush {
    val p by rememberInfiniteTransition(label = "shine").animateFloat(
        1f, 0f, infiniteRepeatable(tween(2800, easing = PiSoft), RepeatMode.Restart), label = "p",
    )
    // gradient 2.5x the text, moved across it like background-position 100% -> 0%
    val w = 600f
    val x = -w * 1.5f * (if (reverse) p else 1 - p)
    return Brush.horizontalGradient(
        0f to base, 0.42f to base, 0.5f to light, 0.58f to base, 1f to base,
        startX = x, endX = x + w * 2.5f,
    )
}

/** Step status: amber running, mint done, coral error. Still, never pulsing. */
@Composable
fun StatusDot(status: String, size: Dp = 6.dp) {
    val c = Pi.colors
    val color = when (status) {
        "running" -> c.amber
        "done" -> c.mint
        "error" -> c.coral
        else -> c.faint
    }
    Box(Modifier.size(size).background(color, CircleShape))
}

/** Chevron pointing right, turning down when open. */
@Composable
fun Chevron(open: Boolean, tint: Color, size: Dp = 16.dp) {
    val deg by animateFloatAsState(if (open) 90f else 0f, tween(200), label = "chev")
    Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(size).rotate(deg), tint = tint)
}

fun toolIcon(kind: ToolKind): Int = when (kind) {
    ToolKind.TERMINAL -> R.drawable.ic_terminal
    ToolKind.READ -> R.drawable.ic_read
    ToolKind.EDIT -> R.drawable.ic_edit
    ToolKind.SEARCH -> R.drawable.ic_search
    ToolKind.SEND_FILE -> R.drawable.ic_file_doc
    ToolKind.OTHER -> R.drawable.ic_tool
}

/** This phone's behaviour prefs, for the rows that depend on them. */
/** Read aloud under the reply: shown when [on]; [playing] is the reply being read. */
class VoiceUi(val on: Boolean, val playing: Long?, val loading: Boolean, val toggle: (com.jotapeveloper.piremote.protocol.Item) -> Unit, val warm: (Long) -> Unit)

val LocalVoice = androidx.compose.runtime.compositionLocalOf<VoiceUi?> { null }

val LocalBehaviour = androidx.compose.runtime.staticCompositionLocalOf { com.jotapeveloper.piremote.data.Behaviour() }

/** state.visuals: svg fences drawn in replies (web v0.143). */
val LocalVisuals = androidx.compose.runtime.compositionLocalOf { false }
