package com.jotapeveloper.piremote.ui.composer

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.logic.SttWave
import com.jotapeveloper.piremote.ui.chat.PiEase
import com.jotapeveloper.piremote.ui.chat.pressable
import kotlinx.coroutines.launch
import com.jotapeveloper.piremote.ui.theme.Pi
import com.jotapeveloper.piremote.voice.Dictation
import com.jotapeveloper.piremote.voice.Dictation.Phase

/** The red of the dictation's warnings (web: #b4322b mixed 78 % with white). */
internal val SttRed = Color(0xFFC45F5A)

/** What the composer needs to dictate; null while dictation is off or nothing can transcribe. */
class Dictate(
    val d: Dictation,
    /** Asks the mic permission when missing; true when it is there. */
    val allowed: () -> Boolean,
    /** Warm the model, close the keyboard, then record. */
    val begin: () -> Unit,
)

/** Where the cross sits, for the drag in hold mode (root px). */
internal class XSpot { var right = 0f }

/**
 * The mic key (web: .micb). Recording starts on the press, so nothing said
 * at once is lost. A tap keeps recording; held 350 ms it is hold mode:
 * release sends, released over the cross deletes. Recording, it is the
 * square that stops and keeps the text.
 */
@Composable
internal fun MicKey(dt: Dictate, x: XSpot, hidden: Boolean, modifier: Modifier) {
    val c = Pi.colors
    val d = dt.d
    val rec = d.phase == Phase.REC
    val spin = d.phase == Phase.WAIT || d.slowOpen
    val alpha by animateFloatAsState(if (hidden) 0f else 1f, tween(180), label = "mic")
    val label = stringResource(if (rec) R.string.stt_stop else R.string.stt_rec)
    val cur by rememberUpdatedState(dt)
    val left = remember { floatArrayOf(0f) }
    val slop = with(androidx.compose.ui.platform.LocalDensity.current) { 14.dp.toPx() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    Box(
        modifier.size(36.dp).graphicsLayer { this.alpha = alpha }.clip(CircleShape).background(c.raise).border(1.dp, c.rule, CircleShape)
            .onGloballyPositioned { left[0] = it.boundsInRoot().left }
            .semantics { role = Role.Button; contentDescription = label; onClick { tap(cur); true } }
            .then(if (hidden || d.phase == Phase.WAIT) Modifier else Modifier.pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    val dt0 = cur
                    val dd = dt0.d
                    var stopper = false
                    when (dd.phase) {
                        Phase.REC -> stopper = true
                        Phase.IDLE -> if (dt0.allowed()) {
                            dd.pressAt = SystemClock.uptimeMillis()
                            dt0.begin()
                            scope.launch {
                                kotlinx.coroutines.delay(Dictation.HOLD)
                                if (dd.pressAt != null && dd.phase == Phase.REC && !dd.hold) dd.hold = true
                            }
                        } else return@awaitEachGesture
                        else -> return@awaitEachGesture
                    }
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        ch.consume()
                        if (dd.hold) {
                            val o = left[0] + ch.position.x <= x.right + slop
                            if (o != dd.over) dd.over = o
                        }
                    }
                    if (stopper) { dd.stop(false); return@awaitEachGesture }
                    dd.pressAt = null
                    if (!dd.hold) return@awaitEachGesture          // a tap: it keeps recording
                    if (dd.over) dd.cancel() else dd.stop(true)
                }
            }),
        contentAlignment = Alignment.Center,
    ) {
        when {
            spin -> Spinner(c.ink)
            rec -> Icon(painterResource(R.drawable.ic_stopsq), null, Modifier.size(20.dp), tint = c.ink)
            else -> Icon(painterResource(R.drawable.ic_mic), null, Modifier.size(20.dp), tint = c.ink)
        }
    }
}

/** Keyboard and accessibility: a tap toggles. */
private fun tap(dt: Dictate) {
    when (dt.d.phase) {
        Phase.REC -> dt.d.stop(false)
        Phase.IDLE -> if (dt.allowed()) dt.begin()
        else -> Unit
    }
}

@Composable
private fun Spinner(color: Color) {
    val turn by rememberInfiniteTransition(label = "spin").animateFloat(
        0f, 360f, infiniteRepeatable(tween(800, easing = LinearEasing), RepeatMode.Restart), label = "turn",
    )
    Box(Modifier.size(18.dp).rotate(turn).drawBehind {
        val w = 2.dp.toPx()
        val sz = Size(size.width - w, size.height - w)
        val tl = Offset(w / 2, w / 2)
        drawArc(color.copy(alpha = 0.26f), 0f, 360f, false, tl, sz, style = Stroke(w))
        drawArc(color, -90f, 90f, false, tl, sz, style = Stroke(w))
    })
}

/**
 * The box while dictating (web: #field.rec): what was typed, then the live
 * text faint, each new letter fading in, left to right. Recording leaves a
 * row under it for the cross, the wave, stop and send.
 */
@Composable
internal fun LivePanel(typed: String, d: Dictation, style: TextStyle, rec: Boolean, endPad: androidx.compose.ui.unit.Dp,
                       maxH: androidx.compose.ui.unit.Dp, border: Color, modifier: Modifier = Modifier) {
    val c = Pi.colors
    val shape = RoundedCornerShape(26.dp)
    val start by androidx.compose.animation.core.animateDpAsState(if (rec) 20.dp else 54.dp, tween(220, easing = PiEase), label = "ls")
    val end by androidx.compose.animation.core.animateDpAsState(if (rec) 20.dp else endPad, tween(220, easing = PiEase), label = "le")
    // nothing said yet: one row, like the idle box (Claude's); the text row opens with the first words
    val said = typed.isNotBlank() || d.live.isNotBlank()
    val bottom by androidx.compose.animation.core.animateDpAsState(if (rec && said) 63.dp else 15.dp, tween(220, easing = PiEase), label = "lb")
    val scroll = rememberScrollState()
    val text = liveText(typed, d.live, c.fieldInk, c.dim)
    LaunchedEffect(text.length) { scroll.scrollTo(scroll.maxValue) }
    Box(modifier.fillMaxWidth().clip(shape).background(c.panel).border(1.dp, border, shape)
        .padding(start = start, end = end, top = 15.dp, bottom = bottom)) {
        Text(text, Modifier.heightIn(max = maxH).verticalScroll(scroll), style = style, minLines = 1)
    }
}

/** Typed text, then the live text with a cascade of fades (web: sttShow, .sn). */
@Composable
private fun liveText(typed: String, live: String, ink: Color, faint: Color): AnnotatedString {
    val sep = if (live.isNotEmpty() && typed.isNotEmpty() && !typed.last().isWhitespace()) " " else ""
    val s = sep + live
    val births = remember { ArrayList<Long>() }
    val old = remember { StringBuilder() }
    var now by remember { mutableLongStateOf(System.nanoTime()) }
    if (old.toString() != s) {
        val t = System.nanoTime()
        var p = 0
        while (p < old.length && p < s.length && old[p] == s[p]) p++     // what is common stays
        while (births.size > p) births.removeAt(births.lastIndex)
        val n = s.length - p
        val step = if (n > 0) minOf(18f, 450f / n) else 0f
        for (i in 0 until n) births += t + (i * step * 1e6).toLong()
        old.setLength(0); old.append(s)
    }
    LaunchedEffect(s) {
        while (true) {
            val t = withFrameNanos { System.nanoTime() }
            now = t
            if (births.isEmpty() || t > births.last() + FADE_NS) break
        }
    }
    // one span per run of equal alpha (12 steps): a span per letter made every frame of a fade
    // lay out hundreds of spans, a slow frame each time words came in
    return buildAnnotatedString {
        withStyle(SpanStyle(color = ink)) { append(typed) }
        var i = 0
        while (i < s.length) {
            val q = step(now, births.getOrNull(i) ?: 0L)
            var j = i + 1
            while (j < s.length && step(now, births.getOrNull(j) ?: 0L) == q) j++
            val e = q / 12f
            withStyle(SpanStyle(color = faint.copy(alpha = faint.alpha * e))) { append(s, i, j) }
            i = j
        }
    }
}

private const val FADE_NS = 350_000_000L

/** A letter's fade, eased out, in 12 steps. */
private fun step(now: Long, born: Long): Int {
    val a = ((now - born).toFloat() / FADE_NS).coerceIn(0f, 1f)
    return Math.round((1f - (1f - a) * (1f - a)) * 12f)
}

/**
 * The recording row between the cross and the keys (web: .recbar): a label
 * when holding or waiting for Bluetooth, and the wave, one column per 60 ms
 * coming in from the right; silence is a dot.
 */
@Composable
internal fun RecBar(d: Dictation, modifier: Modifier) {
    val c = Pi.colors
    val label = when {
        d.btWait -> stringResource(R.string.stt_wait_bt)
        d.hold -> stringResource(if (d.over) R.string.stt_hold_del else R.string.stt_hold_send)
        else -> null
    }
    Row(modifier.height(36.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        label?.let { Text(it, fontSize = 14.sp, color = if (d.btWait) c.faint else c.dim, maxLines = 1) }
        d.wave?.let { Wave(it, c.ink, c.ink, Modifier.weight(1f).height(24.dp)) }
    }
}

@Composable
private fun Wave(w: SttWave, ink: Color, dim: Color, modifier: Modifier) {
    var tick by remember { mutableLongStateOf(0L) }
    val st = remember(w) { floatArrayOf(-1f) }                // shown position (columns)
    val last = remember(w) { longArrayOf(0L) }               // last frame (ns): a float loses it
    val born = remember(w) { LongArray(BORN) }               // when each column came in (ring by column number)
    val seen = remember(w) { longArrayOf(0L) }
    val buf = remember(w) { FloatArray(160) }                // reused every frame: no garbage
    LaunchedEffect(w) { while (true) withFrameNanos { tick = it } }
    Canvas(modifier) {
        val now = tick
        val count = w.copyLast(buf)                          // columns and count from one moment
        val k = minOf(buf.size.toLong(), count, w.keep.toLong()).toInt()
        while (seen[0] < count) { born[(seen[0] % BORN).toInt()] = now; seen[0]++ }
        // a steady scroll ~1.5 columns behind what came in: audio arrives a bit uneven,
        // the speed bends gently instead of stopping and starting
        val dt = if (last[0] == 0L) 0f else ((now - last[0]) / 60e6).toFloat().coerceAtMost(4f)
        last[0] = now
        val aim = count - 1.5f
        if (st[0] < 0f || aim - st[0] > 6f || st[0] > count) st[0] = maxOf(0f, aim)
        st[0] += dt * (1f + (aim - st[0]) * 0.35f).coerceIn(0.4f, 2.5f)
        st[0] = st[0].coerceAtMost(count.toFloat())
        val lag = count - st[0]                              // ~1.5: the newest still sliding in
        val p = 6.dp.toPx(); val bw = 3.dp.toPx(); val mid = size.height / 2
        val dot = 2.dp.toPx(); val r = size.height / 2
        val right = size.width - bw
        for (i in 0 until k) {
            val lv = buf[k - 1 - i]
            val x = right - (i - lag + 1f) * p
            if (x < 0f) break                                        // the canvas doesn't clip
            if (x > right) continue                                  // still sliding in
            val v = SttWave.height(lv)
            // full and loud, the outline is a pill: round ends, radius = half the height.
            // Claude's, measured: bars at 2/3 of the send key, 1/6 of it apart
            val e = minOf(right - x, x).coerceAtLeast(0f) + bw / 2       // from the bar centre: the end bar keeps ~60 %
            val cap = if (e >= r) size.height else { val t = 1f - e / r; 2f * r * kotlin.math.sqrt(1f - t * t) }
            // a new bar grows to its height on an ease-out spline, not at once (Claude's)
            val age = ((now - born[((count - 1 - i) % BORN).toInt()]) / GROW_NS.toFloat()).coerceIn(0f, 1f)
            val g = GROW.transform(age)
            val bh = minOf(dot + (maxOf(5.dp.toPx(), v * size.height) - dot) * g, cap)
            if (v < 0.08f) drawCircle(dim, dot / 2, Offset(x + bw / 2, mid))
            else {
                // squeezed by the pill a bar flattens to a dash; rounded all over, never a flat top
                val h = maxOf(bh, 1.5.dp.toPx())
                drawRoundRect(ink, Offset(x, mid - h / 2), Size(bw, h), CornerRadius(bw / 2, minOf(bw, h) / 2))
            }
        }
    }
}

private const val BORN = 512
private const val GROW_NS = 320_000_000L
private val GROW = androidx.compose.animation.core.CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/** A warning where the wave was, for 2 s (web: sttFlash). */
@Composable
internal fun SttFlash(d: Dictation, modifier: Modifier) {
    val c = Pi.colors
    var last by remember { androidx.compose.runtime.mutableIntStateOf(R.string.stt_fail) }
    d.flash?.let { last = it }
    AnimatedVisibility(d.flash != null, modifier, enter = fadeIn(tween(250)), exit = fadeOut(tween(250))) {
        Box(Modifier.fillMaxWidth().height(36.dp).background(c.panel), contentAlignment = Alignment.CenterStart) {
            Text(stringResource(last), fontSize = 14.sp, color = SttRed, maxLines = 1)
        }
    }
}

/** The cross in the place of the + while recording; coral when a held finger is over it. */
@Composable
internal fun CrossKey(d: Dictation, x: XSpot, modifier: Modifier) {
    val c = Pi.colors
    val hot = d.hold && d.over
    val bg by animateColorAsState(if (hot) c.coral else c.raise, tween(180), label = "xbg")
    val edge by animateColorAsState(if (hot) c.coral else c.rule, tween(180), label = "xedge")
    Box(
        modifier.size(36.dp).clip(CircleShape).background(bg).border(1.dp, edge, CircleShape)
            .onGloballyPositioned { x.right = it.boundsInRoot().right }
            .pressable(stringResource(R.string.stt_cancel)) { d.cancel() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.ic_close), null, Modifier.size(20.dp), tint = if (hot) c.onAmber else c.amber)
    }
}
