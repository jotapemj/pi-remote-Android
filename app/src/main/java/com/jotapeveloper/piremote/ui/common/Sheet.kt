package com.jotapeveloper.piremote.ui.common

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Sheets close from the pill, back, a tap on the veil, or a long pull from the top. */
@OptIn(ExperimentalMaterial3Api::class)
val SheetProps = ModalBottomSheetProperties(shouldDismissOnClickOutside = true)

/**
 * A finger drag down with the content at its top pulls the sheet, but
 * sticky: nothing for the first [PULL_DEAD], then it follows at half speed,
 * and a flick alone never closes it (only how far it went). Flings that
 * run out at the top never touch the sheet. The body without a list
 * (headers) pulls the same way.
 */
@Composable
fun Modifier.pillOnly(): Modifier {
    val d = LocalDensity.current
    val pull = remember(d) { StickyPull(with(d) { PULL_DEAD.toPx() }) }
    return nestedScroll(pull).scrollable(rememberScrollableState { 0f }, Orientation.Vertical)
}

private val PULL_DEAD = 28.dp
private const val PULL_RATE = 0.5f

private class StickyPull(private val dead: Float) : NestedScrollConnection {
    private var pull = 0f
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        // fling leftovers and upward rests: kept here, the sheet never sees them
        if (source != NestedScrollSource.UserInput || available.y <= 0f) return available
        val before = (pull - dead).coerceAtLeast(0f)
        pull += available.y
        val pass = ((pull - dead).coerceAtLeast(0f) - before) * PULL_RATE
        return Offset(available.x, available.y - pass)
    }
    override suspend fun onPreFling(available: Velocity): Velocity { pull = 0f; return Velocity.Zero }
    // no velocity up: the sheet settles by distance alone
    override suspend fun onPostFling(consumed: Velocity, available: Velocity) = available
}

// the close Material 3 uses is its "fast effects" (~150 ms): a visible slide instead (web: .sheet .3s)
private val SlowHide: FiniteAnimationSpec<Float> = tween(380, easing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f))

// SheetState.hideMotionSpec is internal in material3 1.4; its JVM setter is public with a mangled name
@OptIn(ExperimentalMaterial3Api::class)
private val hideSetter by lazy {
    runCatching { SheetState::class.java.methods.first { it.name.startsWith("setHideMotionSpec") } }.getOrNull()
}

@OptIn(ExperimentalMaterial3Api::class)
private fun SheetState.slowHide() { runCatching { hideSetter?.invoke(this, SlowHide) } }

/**
 * A sheet state whose every close slides at the web's pace. ModalBottomSheet
 * puts its fast spec back on each recomposition; confirmValueChange(Hidden)
 * runs right before hide() reads it, so the slow one is set there.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberPiSheetState(): SheetState {
    val box = remember { arrayOfNulls<SheetState>(1) }
    val s = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { v ->
        if (v == SheetValue.Hidden) box[0]?.slowHide()
        true
    })
    box[0] = s
    return s
}

/** Inside a sheet's content: its close slides out at the web's pace. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SlowClose(state: SheetState) { SideEffect { state.slowHide() } }

/** Close from code with the same slide, then drop the sheet. */
@OptIn(ExperimentalMaterial3Api::class)
fun SheetState.close(scope: CoroutineScope, onDismiss: () -> Unit) {
    slowHide()
    scope.launch { hide() }.invokeOnCompletion { if (!isVisible) onDismiss() }
}

/** Inside a full sheet: closes it with the slide (its back/close buttons). */
val LocalSheetClose = staticCompositionLocalOf<() -> Unit> { {} }
