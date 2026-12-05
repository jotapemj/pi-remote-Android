package com.jotapeveloper.piremote.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp

/**
 * Edge fades of a list (web: edgeFade): only the edge that hides something
 * fades. At the very top there is no top fade, at the bottom no bottom one:
 * a fixed fade ate the first or last row for nothing. [reversed] for lists
 * laid out bottom-up (the chat), where "forward" is up.
 */
fun Modifier.edgeFade(state: ScrollableState, size: Dp = 14.dp, reversed: Boolean = false): Modifier = composed {
    val up = if (reversed) state.canScrollForward else state.canScrollBackward
    val down = if (reversed) state.canScrollBackward else state.canScrollForward
    val t by animateFloatAsState(if (up) 1f else 0f, tween(150), label = "fadeTop")
    val b by animateFloatAsState(if (down) 1f else 0f, tween(150), label = "fadeBottom")
    // offscreen layer: the gradient cuts the list's own pixels (CSS mask)
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val z = size.toPx()
        if (t > 0f) drawRect(
            Brush.verticalGradient(0f to Color.Black.copy(alpha = 1f - t), 1f to Color.Black, startY = 0f, endY = z),
            size = Size(this.size.width, z), blendMode = BlendMode.DstIn,
        )
        if (b > 0f) {
            val y = this.size.height - z
            drawRect(
                Brush.verticalGradient(0f to Color.Black, 1f to Color.Black.copy(alpha = 1f - b), startY = y, endY = this.size.height),
                topLeft = Offset(0f, y), size = Size(this.size.width, z), blendMode = BlendMode.DstIn,
            )
        }
    }
}

/**
 * For lists inside a bottom sheet: a fling that hits the top stops there
 * instead of carrying on into the sheet and closing it. A real drag down
 * from the top still closes it.
 */
private object KeepFling : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (source == NestedScrollSource.UserInput) Offset.Zero else available

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = available
}

fun Modifier.keepFling(): Modifier = nestedScroll(KeepFling)
