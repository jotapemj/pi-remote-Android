package com.jotapeveloper.piremote.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.logic.Notes
import com.jotapeveloper.piremote.protocol.Item
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * /restart from this phone (web: restartLock + the restart curtain).
 *
 * From the confirm on, a clear layer eats every touch: with a turn running
 * the bridge waits for it, and a stray tap would go to a pi about to die.
 * The "restarting" note brings the curtain down 2 s later (at once if the
 * socket drops first); it lifts when the bridge is back and ready. Caps on
 * everything, in case the bridge never says or never returns.
 */
@Stable
class RestartModel(private val scope: CoroutineScope) {
    var lock by mutableStateOf(false)
        private set
    var curtain by mutableStateOf(false)
        private set
    /** The "restarting" note: the curtain's subtitle. */
    var note by mutableStateOf<Item?>(null)
        private set
    private val restarting get() = note != null
    private var lockJob: Job? = null
    private var showJob: Job? = null
    private var safetyJob: Job? = null
    private var readyJob: Job? = null

    fun lock() {
        lock = true
        lockJob?.cancel()
        // no "restarting" note (old bridge, or it refused): don't stay stuck
        lockJob = scope.launch { delay(120_000); if (!restarting) lock = false }
    }

    fun begin(item: Item) {
        if (restarting) return
        note = item
        lock()
        showJob = scope.launch { delay(2_000); curtain = true }     // same as the bridge
        safetyJob = scope.launch { delay(42_000); end() }          // in case it doesn't come back
    }

    /** The socket fell before the 2 s: the curtain now. */
    fun linkDown() { if (restarting) curtain = true }

    /** Back: lift once history, model and title are in, 5 s at most. */
    fun snapshot(ready: () -> Boolean) {
        if (!restarting) return
        readyJob?.cancel()
        readyJob = scope.launch {
            val t0 = System.currentTimeMillis()
            while (!ready() && System.currentTimeMillis() - t0 < 5_000) delay(100)
            end()
        }
    }

    /** The restart won't happen (read only, could not schedule). */
    fun cancel() { if (restarting) end() else { lockJob?.cancel(); lock = false } }

    private fun end() {
        listOf(lockJob, showJob, safetyJob, readyJob).forEach { it?.cancel() }
        note = null
        curtain = false
        lock = false
    }
}

@Composable
fun RestartLayer(m: RestartModel, lang: String) {
    val c = Pi.colors
    val focus = LocalFocusManager.current
    if (m.lock) {
        LaunchedEffect(Unit) { focus.clearFocus(true) }             // the keyboard away
        Box(Modifier.fillMaxSize().pointerInput(Unit) {
            awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
        })
    }
    AnimatedVisibility(m.curtain, enter = fadeIn(tween(340)), exit = fadeOut(tween(340))) {
        Box(Modifier.fillMaxSize().background(c.panel).pointerInput(Unit) {
            awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
        }, contentAlignment = Alignment.Center) {
            // the splash's title, breathing (web: .curtain.lit)
            val a by rememberInfiniteTransition(label = "curtain").animateFloat(1f, 0.45f,
                infiniteRepeatable(tween(1200), RepeatMode.Reverse), label = "breathe")
            Image(painterResource(R.drawable.pi_wordmark), null, Modifier.width(200.dp).graphicsLayer { alpha = a },
                colorFilter = ColorFilter.tint(c.ink))
            m.note?.let { n ->
                Text(Notes.text(n, lang), Modifier.fillMaxWidth().offset(y = 62.dp).padding(horizontal = 24.dp),
                    fontSize = 13.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, color = c.dim, textAlign = TextAlign.Center)
            }
        }
    }
}
