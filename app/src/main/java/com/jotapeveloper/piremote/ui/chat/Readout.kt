package com.jotapeveloper.piremote.ui.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.logic.CtxMeter
import com.jotapeveloper.piremote.logic.PREFILL_MS
import com.jotapeveloper.piremote.logic.RateMeter
import com.jotapeveloper.piremote.logic.StatusWords
import com.jotapeveloper.piremote.logic.TYPING_QUIET_MS
import com.jotapeveloper.piremote.logic.ctxMeter
import com.jotapeveloper.piremote.logic.kilo
import com.jotapeveloper.piremote.protocol.BridgeState
import com.jotapeveloper.piremote.protocol.Conversation
import com.jotapeveloper.piremote.protocol.Kind
import com.jotapeveloper.piremote.protocol.ServerMessage
import com.jotapeveloper.piremote.ui.theme.MonoData
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * What the readout needs beyond the bridge state, inferred from the stream
 * like the web does: tok/s, typing vs thinking, and prefill (the model
 * re-reading the context before its first token; pi doesn't say it).
 */
@Stable
class ReadoutModel {
    private val rate = RateMeter()
    var lastText by mutableLongStateOf(0L)
        private set
    var produced by mutableStateOf(false)
        private set
    private var turnStart = 0L
    private var wasBusy = false

    fun onMessage(m: ServerMessage, conv: Conversation, now: Long) {
        when (m) {
            is ServerMessage.Delta -> {
                produced = true
                rate.note(now, m.delta.length)        // thinking also makes tokens
                val kind = conv.items.lastOrNull { it.id == m.id }?.kind
                if (kind != Kind.THINKING) lastText = now
            }
            is ServerMessage.ItemAdded -> if (m.item.kind != Kind.USER) {
                produced = true
                if (m.item.streaming) rate.note(now, m.item.text.length)
            }
            else -> Unit
        }
    }

    fun onState(s: BridgeState, now: Long) {
        val busy = s.running && !s.waiting
        if (busy && !wasBusy) { produced = false; turnStart = now; rate.clear() }
        wasBusy = busy
    }

    fun rate(now: Long): Double? = rate.rate(now)

    /** Working, but no text for a moment: the status word shows. */
    fun thinking(s: BridgeState, now: Long) = s.running && !s.waiting && now - lastText > TYPING_QUIET_MS

    /** With a tool running (a subagent, minutes) the model isn't ingesting. */
    fun prefilling(s: BridgeState, now: Long) =
        s.running && !s.waiting && s.tool == null && !produced && turnStart > 0 && now - turnStart > PREFILL_MS
}

/** Feeds the model from the link while the screen is up. */
@Composable
fun ReadoutFeed(model: ReadoutModel, events: SharedFlow<ServerMessage>, conv: () -> Conversation) {
    LaunchedEffect(model, events) {
        events.collect { model.onMessage(it, conv(), System.currentTimeMillis()) }
    }
}

/**
 * The signature line above the composer (web: .readout): status word,
 * seconds and ~tok/s on the left; context meter on the right. Once it
 * appears it stays; the word only shows while the agent works.
 */
@Composable
fun ReadoutBar(state: BridgeState, model: ReadoutModel, lang: String, now: Long, shown: Boolean, modifier: Modifier = Modifier) {
    val c = Pi.colors
    val busy = state.running && !state.waiting
    LaunchedEffect(state) { model.onState(state, System.currentTimeMillis()) }

    // rotating word, picked when the turn starts and every 8 s
    var word by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(busy, lang) {
        if (!busy) { word = null; return@LaunchedEffect }
        while (true) {
            word = StatusWords.pick(lang, word)
            delay(StatusWords.ROTATE_MS)
        }
    }

    AnimatedVisibility(shown, enter = expandVertically(tween(450, easing = PiEase)) + fadeIn(tween(600, 350))) {
        Column(modifier.fillMaxWidth().padding(bottom = 9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val pre = model.prefilling(state, now)
                val think = model.thinking(state, now) || pre
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val text = when {
                        pre -> stringResource(R.string.readout_prefilling) + "…"
                        word != null -> "$word…"
                        else -> ""
                    }
                    val shownAlpha by animateFloatAsState(if (think && text.isNotEmpty()) 1f else 0f, tween(280), label = "word")
                    val blink = if (pre) rememberInfiniteTransition(label = "pre").animateFloat(
                        1f, 0.35f, infiniteRepeatable(tween(800, easing = PiSoft), RepeatMode.Reverse), label = "b",
                    ).value else 1f
                    AnimatedContent(text, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(220)) }, label = "w",
                        modifier = Modifier.weight(1f, fill = false)) { w ->
                        Text(w, style = MonoData.copy(fontSize = 13.sp, letterSpacing = 0.26.sp), fontWeight = FontWeight.Medium,
                            color = c.amber, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.alpha(shownAlpha * blink))
                    }
                    if (state.running && !pre) {
                        state.startedAt?.let { s ->
                            Text("${max(0, (now / 1000 - s))}s", style = MonoData.copy(fontSize = 13.sp), fontWeight = FontWeight.Medium, color = c.dim)
                        }
                        model.rate(now)?.let { r ->
                            Text("~${r.roundToInt()} tok/s", style = MonoData.copy(fontSize = 12.sp), color = c.faint, maxLines = 1)
                        }
                    }
                }
                CtxBar(ctxMeter(state.context), state.compactAt, state.context?.window)
            }
            if (busy) state.sub?.let { sub ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(sub.name + if (sub.mode == "parallel" && sub.total > 1) " ×${sub.total}" else "",
                            style = MonoData.copy(fontSize = 13.sp), fontWeight = FontWeight.Medium, color = c.amber,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (sub.total > 1) {
                            val step = if (sub.mode == "chain") minOf(sub.done + 1, sub.total) else sub.done
                            Text("$step/${sub.total}", style = MonoData.copy(fontSize = 13.sp), color = c.dim)
                        }
                        sub.t0?.let { Text("${max(0, now / 1000 - it)}s", style = MonoData.copy(fontSize = 13.sp), color = c.dim) }
                    }
                    val w = state.context?.window
                    val ctx = sub.ctx
                    val p = if (w != null && w > 0 && ctx != null) minOf(100.0, ctx * 100.0 / w) else null
                    val label = when {
                        w == null -> ctx?.let { kilo(it) }.orEmpty()
                        ctx != null -> "${p!!.roundToInt()}%  |  ${kilo(ctx)}/${kilo(w)}"
                        else -> "- %  |  -/${kilo(w)}"
                    }
                    CtxBar(CtxMeter(p, label), null, w)
                }
            }
        }
    }
}

/** Pill meter: fill eases slowly, mint -> amber -> coral; a tick where pi will compact. */
@Composable
private fun CtxBar(m: CtxMeter, compactAt: Long?, window: Long?) {
    val c = Pi.colors
    val fill by animateFloatAsState(((m.percent ?: 0.0) / 100).toFloat(), tween(800, easing = PiSoft), label = "fill")
    val tone by animateColorAsState(
        when (m.tone) {
            CtxMeter.Tone.OK -> c.mint
            CtxMeter.Tone.HOT -> c.amber
            CtxMeter.Tone.MAX -> c.coral
        }, tween(300), label = "tone",
    )
    val mark = if (compactAt != null && window != null && window > 0) (compactAt.toFloat() / window).coerceIn(0f, 1f) else null
    Box(
        Modifier.widthIn(min = 132.dp).width(200.dp).height(22.dp).clip(RoundedCornerShape(11.dp)).background(c.raise)
            .border(1.dp, c.rule, RoundedCornerShape(11.dp))
            .drawBehind {
                drawRoundRect(tone.copy(alpha = 0.32f), size = Size(size.width * fill, size.height),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(11.dp.toPx()))
                if (mark != null) drawRect(c.ink.copy(alpha = 0.45f), topLeft = Offset(size.width * mark - 1.dp.toPx(), 0f),
                    size = Size(2.dp.toPx(), size.height))
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(m.label, style = MonoData.copy(fontSize = 11.sp), fontWeight = FontWeight.Medium, color = c.ink,
            maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}
