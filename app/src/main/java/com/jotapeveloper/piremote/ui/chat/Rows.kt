package com.jotapeveloper.piremote.ui.chat

import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.text.selection.SelectionContainer
import com.jotapeveloper.piremote.ui.common.PiModal
import com.jotapeveloper.piremote.ui.common.pressPoint
import com.jotapeveloper.piremote.ui.common.PressItem
import com.jotapeveloper.piremote.ui.common.PressMenuState
import com.jotapeveloper.piremote.ui.common.PressMenu
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableFloatStateOf
import com.jotapeveloper.piremote.data.Motion
import androidx.compose.animation.core.animateFloat
import com.jotapeveloper.piremote.ui.bg.LocalBg
import com.jotapeveloper.piremote.ui.bg.bgStateText
import com.jotapeveloper.piremote.logic.bgAgo
import com.jotapeveloper.piremote.logic.state
import android.icu.text.DateFormat
import android.icu.text.DisplayContext
import android.icu.text.RelativeDateTimeFormatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.unit.em
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.logic.LabelPart
import com.jotapeveloper.piremote.logic.Notes
import com.jotapeveloper.piremote.logic.RunLabel
import com.jotapeveloper.piremote.logic.Tool
import com.jotapeveloper.piremote.logic.ToolKind
import com.jotapeveloper.piremote.logic.baseName
import com.jotapeveloper.piremote.logic.gist
import com.jotapeveloper.piremote.logic.kTokens
import com.jotapeveloper.piremote.logic.runLabel
import com.jotapeveloper.piremote.logic.thinkSecs
import com.jotapeveloper.piremote.logic.thoughtDuration
import com.jotapeveloper.piremote.logic.visibleText
import com.jotapeveloper.piremote.markdown.Markdown
import com.jotapeveloper.piremote.markdown.Block
import com.jotapeveloper.piremote.protocol.Item
import com.jotapeveloper.piremote.protocol.arr
import com.jotapeveloper.piremote.protocol.bool
import com.jotapeveloper.piremote.protocol.long
import com.jotapeveloper.piremote.protocol.obj
import com.jotapeveloper.piremote.protocol.str
import com.jotapeveloper.piremote.ui.theme.MonoData
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.serialization.json.JsonPrimitive
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.sin

private val Mono12 = MonoData.copy(fontSize = 12.sp, lineHeight = 18.sp)
private val Prose13 @Composable get() = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.5.sp)

/** Two-letter language the bridge notes and status words are keyed by. */
@Composable
fun appLang(): String = LocalConfiguration.current.locales[0].language

private fun String.capFirst(locale: Locale) = replaceFirstChar { it.titlecase(locale) }

// --- user

@Composable
fun UserBubble(item: Item) {
    val c = Pi.colors
    var folded by rememberSaveable(item.id) { mutableStateOf(false) }
    var foldable by remember { mutableStateOf(false) }
    // long press: copy it, or read it with free selection (web: msgMenu)
    val press = remember { PressMenuState() }
    var selecting by remember { mutableStateOf(false) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val copyLabel = stringResource(R.string.copy_msg)
    val selLabel = stringResource(R.string.sel_text)
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    if (selecting) PiModal(selLabel, stringResource(R.string.close), { selecting = false }) {
        SelectionContainer { Text(item.text, style = MaterialTheme.typography.bodyMedium, color = c.ink) }
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Box {
        PressMenu(press, listOf(
            PressItem(R.drawable.ic_copy, copyLabel) { copyToClipboard(ctx, item.text) },
            PressItem(R.drawable.ic_select, selLabel) { selecting = true },
        ))
        // the bubble of a message just sent stays hidden while its text flies here
        val flight = LocalFlight.current
        val flying = flight.claims(item.id, item.text)
        val chatStyle = MaterialTheme.typography.bodyMedium
        if (flying) androidx.compose.runtime.SideEffect { flight.style = chatStyle }
        Column(
            Modifier.then(if (flying) Modifier.onGloballyPositioned { flight.to = it.boundsInRoot() } else Modifier)
                .graphicsLayer { alpha = if (flying) 0f else 1f }
                .widthIn(max = (LocalConfiguration.current.screenWidthDp * 0.8f).dp)
                .pressPoint(press)
                .then(if (item.text.isEmpty()) Modifier else Modifier.pointerInput(Unit) {
                    detectTapGestures(onLongPress = { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); press.shown = true })
                })
                .clip(RoundedCornerShape(18.dp)).background(c.you)
                .border(1.dp, c.youRule, RoundedCornerShape(18.dp))
                .padding(horizontal = BUBBLE_PAD_H, vertical = BUBBLE_PAD_V),
        ) {
            val macro = item.data.str("macro")
            if (macro != null) {
                Text("/$macro", style = MonoData.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), color = c.amber)
                return@Column
            }
            if (item.data.bool("steer")) {
                Text("STEER", style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, letterSpacing = 0.9.sp),
                    fontWeight = FontWeight.Bold, color = c.amber, modifier = Modifier.padding(bottom = 5.dp))
            }
            val ims = remember(item.data) { item.data.arr("images").rasterImages() }
            val fls = remember(item.data) { item.data.arr("files").sentFiles() }
            MediaStrip(ims, fls, gap = 6.dp, radius = 10.dp,
                modifier = if (item.text.isNotEmpty()) Modifier.padding(bottom = 6.dp) else Modifier)
            if (item.text.isNotEmpty()) {
                // dictated and sent as it was: a thin mic in front, italics (web: .utext.uvoice)
                val voice = item.data.bool("voice")
                val body = if (!voice) androidx.compose.ui.text.AnnotatedString(item.text) else androidx.compose.ui.text.buildAnnotatedString {
                    appendInlineContent("mic", "🎤"); append(item.text)
                }
                val mic = if (!voice) emptyMap() else mapOf("mic" to androidx.compose.foundation.text.InlineTextContent(
                    androidx.compose.ui.text.Placeholder(1.6.em, 1.15.em, androidx.compose.ui.text.PlaceholderVerticalAlign.TextCenter)) {
                    // 1.15 em of mic, then .45 em of air
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                        Icon(painterResource(R.drawable.ic_mic_thin), null, Modifier.fillMaxHeight().aspectRatio(1f), tint = c.youInk)
                    }
                })
                Text(
                    body, inlineContent = mic, fontStyle = if (voice) androidx.compose.ui.text.font.FontStyle.Italic else null,
                    style = MaterialTheme.typography.bodyMedium, color = c.youInk,
                    maxLines = if (folded) 3 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis,
                    onTextLayout = { if (!folded && it.lineCount > 6) foldable = true },
                )
            }
            // long messages fold with a chevron; unfolded by default (web: markFoldable)
            if (foldable) {
                Box(Modifier.align(Alignment.End).padding(top = 4.dp).pressable { folded = !folded }) {
                    Chevron(open = !folded, tint = c.faint, size = 18.dp)
                }
            }
        }
        }
    }
}

// --- assistant

@Composable
fun AssistantText(item: Item, actions: Boolean) {
    val text = visibleText(item.text, item.streaming)
    val motion = rememberMotion()
    val visuals = LocalVisuals.current
    // smooth mode counts what is shown, not the source: an svg still arriving is
    // three bars, and its hidden source pushed the reveal back over the text before it
    val smooth = if (motion == Motion.SMOOTH) remember(text, visuals) { Markdown.parse(text, true, visuals) } else null
    // history (not born streaming) starts revealed
    val tail = smooth?.let { smoothTail(item.id, it, item.streaming, from = 0f) }
    Column {
        when {
            // left to right at an even pace: the whole text laid out, its unrevealed tail faded.
            // Keeps going after the turn ends until it catches up, so the rest never pops in.
            smooth != null && tail != null -> {
                // the height glides to each new line instead of stepping: the list is
                // anchored at the bottom, so every step jolted everything above
                MarkdownBlocks(smooth, Modifier.animateContentSize(spring(stiffness = Spring.StiffnessMediumLow)), tail = tail)
            }
            // paragraph by paragraph: the one being written stays hidden (web: renderBlock)
            motion == Motion.BLOCK -> {
                val bornStreaming = remember(item.id) { item.streaming }
                val shown = if (item.streaming) item.text.lastIndexOf("\n\n").let { i -> if (i < 0) "" else visibleText(item.text.substring(0, i), true) } else text
                val blocks = remember(shown, item.streaming, visuals) { Markdown.parse(shown, item.streaming, visuals) }
                if (item.streaming) MarkdownBlocks(blocks, enterFrom = if (bornStreaming) 0 else Int.MAX_VALUE)
                else SelectionContainer { MarkdownBlocks(blocks, enterFrom = if (bornStreaming) 0 else Int.MAX_VALUE) }
            }
            else -> {
                val blocks = remember(text, item.streaming, visuals) { Markdown.parse(text, item.streaming, visuals) }
                if (item.streaming) MarkdownBlocks(blocks) else SelectionContainer { MarkdownBlocks(blocks) }
            }
        }
        // copy and tokens wait for the reveal to finish: shown at the turn's end they
        // sat under text that had not appeared yet
        AnimatedVisibility(actions && tail == null, enter = fadeIn(tween(220)), exit = androidx.compose.animation.ExitTransition.None) {
            ReplyActions(item, text)
        }
    }
}

/**
 * Smooth reveal of [blocks]: characters still hidden at the end (the fading
 * edge included), or null once all of it is shown and the turn is over.
 * The pace follows the measured arrival rate: the text flows at that rate,
 * ~0.25 s behind. The edge stays a few words long (JP): a wider one left
 * whole paragraphs grey after they had appeared. [from]: where the front
 * starts for a live item (0, or what is already there to skip replaying it).
 */
/** Replies still revealing (smooth mode): what follows them (suggestions) waits. */
object Revealing {
    val ids = androidx.compose.runtime.mutableStateListOf<Long>()
}

/** Reveal cap, chars/s, when text comes in bursts: the [REVEAL_FADE] edge still takes ~0.1 s to cross. */
private const val MAX_PACE = 260f
/** The cap's top when the model writes steadily faster: the reveal keeps up with it. */
private const val FAST_PACE = 900f

@Composable
fun smoothTail(id: Long, blocks: List<Block>, streaming: Boolean, from: Float): Float? {
    val cs = Pi.colors
    val len = remember(blocks) { blocks.sumOf { blockLen(it, cs) }.toFloat() }
    var front by remember(id) { mutableFloatStateOf(if (streaming) from else Float.MAX_VALUE) }
    val pace = remember(id) { floatArrayOf(0f, 0f, from, 0f) }   // speed, rate, last len, steady rate
    // the front runs one edge past the end, so the last letters finish fading too
    val end = len + REVEAL_FADE
    val lenNow by rememberUpdatedState(len)
    val streamingNow by rememberUpdatedState(streaming)
    // bars at the end (svg or table arriving): nothing more to show for now,
    // so the text before them finishes its fade instead of waiting half lit
    val waiting by rememberUpdatedState(blocks.lastOrNull() == Block.TableSkeleton)
    LaunchedEffect(id, front < end) {
        if (front >= end) return@LaunchedEffect
        var last = 0L
        Revealing.ids += id
        try { while (front < lenNow + REVEAL_FADE) withFrameNanos { now ->
            val dt = if (last == 0L) 1 / 60f else ((now - last) / 1e9f).coerceIn(1 / 240f, 1 / 15f)
            last = now
            // arrival rate, chars/s, smoothed over ~0.6 s
            val got = (lenNow - pace[2]).coerceAtLeast(0f); pace[2] = lenNow
            if (streamingNow) pace[1] += (got / dt - pace[1]) * (1f - kotlin.math.exp(-dt / 0.6f))
            // the same over ~1.5 s: a steady model shows in it, a lone burst barely
            if (streamingNow) pace[3] += (got / dt - pace[3]) * (1f - kotlin.math.exp(-dt / 1.5f))
            val rate = pace[1].coerceAtLeast(40f)
            // the rate, plus whatever brings the backlog back to ~0.25 s
            val gap = lenNow - front
            val target = if (streamingNow) rate + (gap - rate * 0.25f) / 0.35f else maxOf(rate, gap / 0.3f)
            // capped: a burst (a reply that lands whole) would otherwise run the front
            // at thousands of chars/s and the edge would never be seen
            // never slower than the model writes, up to FAST_PACE
            val cap = pace[3].coerceIn(MAX_PACE, FAST_PACE)
            pace[0] += (target.coerceIn(30f, cap) - pace[0]) * (1f - kotlin.math.exp(-dt / 0.15f))
            front = minOf(if (streamingNow && !waiting) lenNow else lenNow + REVEAL_FADE, front + pace[0].coerceAtLeast(30f) * dt)
        } } finally { Revealing.ids.remove(id) }
    }
    return if (streaming || front < end) len - front else null
}

/** The chosen animation; none when the system turned animations off (web: REDUCED). */
@Composable
private fun rememberMotion(): Motion {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val reduced = remember {
        android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    return if (reduced) Motion.DEFAULT else LocalBehaviour.current.motion
}

/** Copy and the turn's token line, once, under the final reply (web: placeActions). */
@Composable
private fun ReplyActions(item: Item, text: String) {
    val c = Pi.colors
    Row(Modifier.padding(top = 4.dp).height(32.dp), verticalAlignment = Alignment.CenterVertically) {
        CopyButton(text, Modifier.padding(end = 2.dp), framed = false)
        LocalVoice.current?.takeIf { it.on }?.let { v -> PlayButton(item, v) }
        val turn = item.data.obj("stats")?.obj("turn")
        val input = turn?.long("input") ?: 0
        val output = turn?.long("output") ?: 0
        if (input > 0 || output > 0) {
            val cache = turn?.long("cacheRead") ?: 0
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = c.dim)) { append("↑") }; append(kTokens(input)); append("  ")
                    withStyle(SpanStyle(color = c.dim)) { append("↓") }; append(kTokens(output))
                    if (cache > 0) { append("  "); withStyle(SpanStyle(color = c.dim)) { append("R") }; append(kTokens(cache)) }
                },
                style = MonoData.copy(fontSize = 12.sp), color = c.faint, modifier = Modifier.padding(start = 6.dp),
            )
        }
    }
}

/** Play turns into stop while it sounds; it breathes until the first sentence (web: .mact.play). */
@Composable
private fun PlayButton(item: Item, v: VoiceUi) {
    val c = Pi.colors
    val on = v.playing == item.id
    // the model warm before the tap: the first inference costs seconds
    androidx.compose.runtime.LaunchedEffect(item.id) { v.warm(item.id) }
    val pulse = if (on && v.loading) androidx.compose.animation.core.rememberInfiniteTransition(label = "tts").animateFloat(1f, 0.35f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(550), androidx.compose.animation.core.RepeatMode.Reverse),
        label = "a").value else 1f
    val label = stringResource(if (on) R.string.vo_tts_stop else R.string.vo_tts_read)
    Box(Modifier.clip(RoundedCornerShape(6.dp)).pressable(label) { v.toggle(item) }.padding(7.dp)) {
        Icon(painterResource(if (on) R.drawable.ic_stopsq else R.drawable.ic_play), null,
            Modifier.size(18.dp).graphicsLayer { alpha = pulse }, tint = if (on) c.amber else c.faint)
    }
}

// --- thinking

@Composable
private fun thoughtLabel(item: Item): String = when {
    item.streaming -> stringResource(R.string.chat_thinking)
    item.thinkSecs != null -> {
        val d = thoughtDuration(item.thinkSecs!!)
        val unit = stringResource(
            when {
                d.minutes && d.n == 1 -> R.string.chat_min_one
                d.minutes -> R.string.chat_min_many
                d.n == 1 -> R.string.chat_sec_one
                else -> R.string.chat_sec_many
            },
        )
        stringResource(R.string.chat_thought_for, d.n.toString(), unit)
    }
    else -> stringResource(R.string.chat_reasoning)
}

/** Reasoning, folded. Alone: icon and a rule on the left; inside a run: a light line (web: .think). */
@Composable
fun ThinkingRow(item: Item, inRun: Boolean) {
    val c = Pi.colors
    var open by rememberSaveable(item.id) { mutableStateOf(false) }
    val label = thoughtLabel(item)
    Column(
        if (inRun) Modifier else Modifier.drawBehind {
            drawRect(c.rule, size = size.copy(width = 2.dp.toPx()))
        }.padding(start = 11.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().pressable { open = !open }.padding(vertical = if (inRun) 7.dp else 5.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            if (!inRun) Icon(
                painterResource(if (item.streaming) R.drawable.ic_think_o else R.drawable.ic_think), null,
                Modifier.size(15.dp), tint = c.dim,
            )
            val style = if (inRun) Prose13 else MonoData.copy(fontSize = 12.sp, letterSpacing = 0.24.sp)
            Text(
                label, Modifier.weight(1f, fill = !inRun),
                style = if (item.streaming) style.copy(brush = shineBrush(c.dim, c.ink, reverse = true)) else style,
                color = c.dim, fontWeight = if (inRun) null else FontWeight.Medium,
            )
            Chevron(open, c.dim)
        }
        AnimatedVisibility(open, enter = expandVertically(tween(280, easing = PiEase)) + fadeIn(),
            exit = shrinkVertically(tween(280, easing = PiEase)) + fadeOut()) {
            val smooth = rememberMotion() == Motion.SMOOTH
            val blocks = remember(item.text, item.streaming, smooth) { Markdown.parse(item.text, item.streaming || smooth) }
            // smooth mode only; opened mid-thought, what is already there shows at once
            val tail = if (smooth) smoothTail(item.id, blocks, item.streaming, from = remember(item.id) {
                blocks.sumOf { blockLen(it, c) }.toFloat() }) else null
            Column(Modifier.padding(start = if (inRun) 0.dp else 2.dp, bottom = 8.dp)) {
                MarkdownBlocks(
                    blocks, if (tail != null) Modifier.animateContentSize(spring(stiffness = Spring.StiffnessMediumLow)) else Modifier,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 20.sp, fontStyle = FontStyle.Italic),
                    color = c.dim, tail = tail ?: Float.NEGATIVE_INFINITY,
                )
                // a long thought: close it from where it ends, without scrolling back up
                Box(
                    Modifier.padding(top = 6.dp).size(30.dp).clip(RoundedCornerShape(8.dp)).border(1.dp, c.rule, RoundedCornerShape(8.dp))
                        .pressable(stringResource(R.string.think_close)) { open = false },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(16.dp).rotate(-90f), tint = c.dim)
                }
            }
        }
    }
}

// --- tools

/** "read x.py" / "edited y.kt" with the file in mono; the rest: name | argument. */
@Composable
private fun toolTitle(t: Tool, bg: String?): AnnotatedString {
    val c = Pi.colors
    val locale = LocalConfiguration.current.locales[0]
    val path = t.path
    if ((t.kind == ToolKind.READ || t.kind == ToolKind.EDIT) && path != null) {
        val tpl = stringResource(if (t.kind == ToolKind.READ) R.string.run_read_one else R.string.run_edit_one)
        return withFile(tpl, baseName(path), c.ink).let { if (tpl.startsWith("%1")) it else it.cap(locale) }
    }
    if (bg != null) return AnnotatedString(bg)
    val name = t.name.ifEmpty { stringResource(R.string.tool_generic) }
    val g = toolArg(t)
    return buildAnnotatedString {
        append(name)
        if (g.isNotEmpty()) {
            withStyle(SpanStyle(color = c.faint)) { append(" | ") }
            withStyle(SpanStyle(fontFamily = MonoData.fontFamily, fontSize = 12.sp)) {
                append(if (g.length > 88) g.take(87) + "…" else g)
            }
        }
    }
}

private fun toolArg(t: Tool): String =
    if (t.diffLines != null) t.path.orEmpty() else gist(t.args).replace(Regex("\\s+"), " ")

private fun AnnotatedString.cap(locale: Locale): AnnotatedString =
    if (isEmpty()) this else buildAnnotatedString {
        append(this@cap.subSequence(0, 1).text.uppercase(locale))
        append(this@cap.subSequence(1, this@cap.length))
    }

/** Template with one %1$s: the file goes in mono, the verb stays prose. */
private fun withFile(tpl: String, file: String, ink: Color): AnnotatedString = buildAnnotatedString {
    val at = tpl.indexOf("%1\$s")
    if (at < 0) { append(tpl); return@buildAnnotatedString }
    append(tpl.substring(0, at))
    withStyle(SpanStyle(fontFamily = MonoData.fontFamily, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = ink.copy(alpha = 0.8f))) {
        append(file)
    }
    append(tpl.substring(at + 4))
}

/** Sentence for background-task queries instead of their JSON (web: bgToolLabel). */
@Composable
private fun bgLabel(t: Tool): String? {
    val a = t.args
    val id = a?.get("id")?.let { (it as? JsonPrimitive)?.content }.orEmpty()
    return when (t.name) {
        "send_file" -> t.sentNames.let { n ->
            if (n.size == 1) stringResource(R.string.run_sent_one, n[0])
            else stringResource(R.string.run_sent_many, n.size.toString())
        }
        "bg_wait" -> stringResource(R.string.bg_wait_row, id, minOf(30, a?.long("seconds")?.takeIf { it > 0 } ?: 30).toString())
        "bg_log" -> stringResource(R.string.bg_log_row, id)
        "bg_list" -> stringResource(R.string.bg_list_row)
        "bg_kill" -> stringResource(R.string.bg_kill_row, id)
        else -> null
    }
}

@Composable
private fun Tally(added: Long, removed: Long) {
    val c = Pi.colors
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = c.add)) { append("+$added") }
            append(" ")
            withStyle(SpanStyle(color = c.del)) { append("-$removed") }
        },
        style = MonoData.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
    )
}

/** Command, output or diff of a tool (web: .tbody with .ccmd/.cout/.diff). */
@Composable
private fun ToolBody(t: Tool, bg: String?, images: Boolean = false) {
    val c = Pi.colors
    val done = t.status != "running"
    val diff = t.diffLines
    val full = if (diff != null || bg != null) "" else gist(t.args)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.box)) {
        if (full.isNotEmpty()) {
            Section(R.string.tool_command) { Pre(full) }
        }
        when {
            diff != null -> {
                if (full.isNotEmpty()) Divider()
                DiffView(diff)
            }
            done -> {
                if (full.isNotEmpty()) Divider()
                Section(R.string.tool_output) {
                    if (t.output.isBlank()) Pre(stringResource(R.string.tool_no_output), c.faint, italic = true)
                    else Pre(t.output)
                }
            }
        }
        // in a run they show outside the fold instead (web: .gbody .cout.timgs hidden)
        val ims = if (images) t.images.rasterImages() else emptyList()
        if (ims.isNotEmpty()) {
            Divider()
            Section(R.string.tool_image, R.drawable.ic_image) {
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow(
                    Modifier.padding(start = 11.dp, end = 11.dp, top = 4.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                ) { for (im in ims) ToolImage(im) }
            }
        }
    }
}

@Composable
private fun Divider() = Box(Modifier.fillMaxWidth().height(1.dp).background(Pi.colors.rule))

@Composable
private fun Section(title: Int, icon: Int = R.drawable.ic_terminal, content: @Composable () -> Unit) {
    val c = Pi.colors
    Column {
        Row(Modifier.padding(start = 11.dp, top = 7.dp, bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(icon), null, Modifier.size(13.dp), tint = c.faint)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(title).uppercase(), style = MonoData.copy(fontSize = 12.sp, letterSpacing = 1.sp),
                fontWeight = FontWeight.SemiBold, color = c.faint)
        }
        content()
    }
}

@Composable
private fun Pre(text: String, color: Color = Pi.colors.boxInk, italic: Boolean = false) {
    Text(
        text, style = Mono12.copy(fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal), color = color,
        modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp).verticalScroll(rememberScrollState())
            .padding(start = 11.dp, end = 11.dp, top = 2.dp, bottom = 10.dp),
    )
}

@Composable
private fun DiffView(lines: List<String>) {
    val c = Pi.colors
    Column(Modifier.fillMaxWidth().heightIn(max = 340.dp).verticalScroll(rememberScrollState()).padding(vertical = 4.dp)) {
        for (l in lines) {
            val (fg, bg) = when (l.firstOrNull()) {
                '+' -> c.add to c.mintWash
                '-' -> c.del to c.coralWash
                '@' -> c.faint to Color.Transparent
                else -> c.boxInk to Color.Transparent
            }
            Text(l, style = Mono12.copy(lineHeight = 18.6.sp), color = fg,
                modifier = Modifier.fillMaxWidth().background(bg).padding(horizontal = 11.dp, vertical = 1.dp))
        }
    }
}

/** A step inside an open run: a light line, the body in a soft box (web: .gbody .tool). */
@Composable
fun ToolStep(item: Item) {
    val c = Pi.colors
    val t = Tool(item)
    val bg = bgLabel(t)
    var open by rememberSaveable(item.id) { mutableStateOf(false) }
    Column {
        Row(
            Modifier.fillMaxWidth().pressable { open = !open }.padding(vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(toolTitle(t, bg), Modifier.weight(1f), style = Prose13, color = if (open) c.ink else c.dim,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (t.added != null) Tally(t.added!!, t.removed ?: 0)
            Chevron(open, c.dim)
        }
        AnimatedVisibility(open, enter = expandVertically(tween(200, easing = PiEase)) + fadeIn(),
            exit = shrinkVertically(tween(200, easing = PiEase)) + fadeOut()) {
            Box(Modifier.padding(top = 2.dp, bottom = 8.dp)) { ToolBody(t, bg) }
        }
    }
}

/** A tool outside a run (the user's own /bash): a card, open while it runs (web: .tool). */
@Composable
fun ToolCard(item: Item) {
    val c = Pi.colors
    val t = Tool(item)
    val bg = bgLabel(t)
    var open by rememberSaveable(item.id) { mutableStateOf<Boolean?>(null) }
    val shown = open ?: (t.status == "running")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.box).border(1.dp, c.rule, RoundedCornerShape(12.dp))) {
        Row(
            Modifier.fillMaxWidth().background(c.head).pressable { open = !shown }.padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StatusDot(t.status)
            Icon(painterResource(toolIcon(t.kind)), null, Modifier.size(15.dp), tint = c.headInk)
            Text(toolTitle(t, bg), Modifier.weight(1f), style = Mono12.copy(fontWeight = FontWeight.Medium), color = c.headInk,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (t.added != null) Tally(t.added!!, t.removed ?: 0)
        }
        AnimatedVisibility(shown) { ToolBody(t, bg, images = true) }
    }
}

/**
 * Background task row (bg_run / bg_watch): follows its task like Claude Code.
 * "Running" shining while it runs; then how it ended and how long it took.
 * Tap opens its output.
 */
@Composable
fun BackgroundRow(item: Item) {
    val c = Pi.colors
    val t = Tool(item)
    val bg = LocalBg.current
    val id = t.bgTask
    val r = id?.let { i -> bg.tasks.firstOrNull { it.id == i } }
    val label = r?.label?.takeIf { it.isNotEmpty() } ?: t.args?.let { it.str("label") ?: it.str("command") }.orEmpty()
    val st = r?.status ?: "gone"
    val took = r?.ended?.let { " · " + bgAgo(it - r.started) }.orEmpty()
    val what = when {
        st == "running" -> stringResource(if (t.name == "bg_watch") R.string.bg_watch_exec else R.string.bg_exec)
        r == null -> stringResource(R.string.bg_bg)
        r.reason != null -> bgStateText(r.state(0))
        st == "done" -> stringResource(R.string.bg_done_s)
        st == "failed" -> stringResource(R.string.bg_failed_s, r.code?.toString() ?: "?")
        else -> stringResource(R.string.bg_killed_s)
    } + took
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
        modifier = Modifier.fillMaxWidth().pressable(label) { id?.let(bg.open) }.padding(vertical = 3.dp)) {
        Icon(painterResource(R.drawable.ic_terminal), null, Modifier.size(15.dp), tint = c.dim)
        Text(buildAnnotatedString {
            val head = if (st == "failed") c.coral else c.dim
            if (st == "running") withStyle(SpanStyle(brush = shineBrush(c.dim, c.ink))) { append(what) }
            else withStyle(SpanStyle(color = head)) { append(what) }
            withStyle(SpanStyle(color = c.faint, fontFamily = MonoData.fontFamily, fontSize = 12.sp, fontWeight = FontWeight.Medium)) {
                append(" · #${id ?: ""} $label")
            }
        }, Modifier.weight(1f), style = Prose13, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(16.dp), tint = c.faint)
    }
}

// --- runs

@Composable
private fun labelText(l: RunLabel): AnnotatedString {
    val c = Pi.colors
    val locale = LocalConfiguration.current.locales[0]
    val parts = l.parts.map { p ->
        when (p) {
            is LabelPart.Thought -> AnnotatedString(stringResource(R.string.chat_thought_for, p.n.toString(), if (p.minutes) "min" else "s"))
            is LabelPart.Ran -> AnnotatedString(
                if (p.count == 1) stringResource(R.string.run_ran_one) else stringResource(R.string.run_ran_many, p.count.toString()),
            )
            is LabelPart.Read -> filePart(p.one, p.count, R.string.run_read_one, R.string.run_read_many, c.ink)
            is LabelPart.Edited -> filePart(p.one, p.count, R.string.run_edit_one, R.string.run_edit_many, c.ink)
            is LabelPart.Sent -> filePart(p.one, p.count, R.string.run_sent_one, R.string.run_sent_many, c.ink)
            LabelPart.Reasoning -> AnnotatedString(stringResource(R.string.chat_reasoning))
        }
    }
    if (parts.isEmpty()) return AnnotatedString("")
    val joined = buildAnnotatedString {
        parts.forEachIndexed { i, p -> if (i > 0) append(", "); append(p) }
    }
    // a label starting with a file name keeps its case
    val first = l.parts.first()
    val fileFirst = first is LabelPart.Read && first.one != null && stringResource(R.string.run_read_one).startsWith("%1") ||
        first is LabelPart.Edited && first.one != null && stringResource(R.string.run_edit_one).startsWith("%1")
    return if (fileFirst) joined else joined.cap(locale)
}

@Composable
private fun filePart(one: String?, count: Int, oneRes: Int, manyRes: Int, ink: Color): AnnotatedString =
    if (one != null) withFile(stringResource(oneRes), one, ink)
    else AnnotatedString(stringResource(manyRes, count.toString()))

/** What the run does now: its last step on one line (web: stepNow). */
@Composable
private fun StepNow(it: Item) {
    val c = Pi.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val style = Prose13.copy(fontSize = 13.sp, lineHeight = 17.sp)
        if (it.kind == "thinking") {
            Icon(painterResource(if (it.streaming) R.drawable.ic_think_o else R.drawable.ic_think), null, Modifier.size(13.dp), tint = c.faint)
            Text(thoughtLabel(it), style = if (it.streaming) style.copy(brush = shineBrush(c.faint, c.ink, reverse = true)) else style, color = c.faint, maxLines = 1)
        } else {
            val t = Tool(it)
            StatusDot(t.status)
            Icon(painterResource(toolIcon(t.kind)), null, Modifier.size(13.dp), tint = c.faint)
            val g = t.args?.takeIf { a -> a.isNotEmpty() }?.let { a -> gist(a).replace(Regex("\\s+"), " ") }.orEmpty()
            val text = bgLabel(t) ?: (t.name.ifEmpty { stringResource(R.string.tool_generic) } + if (g.isNotEmpty()) " $g" else "")
            Text(text, style = style, color = c.faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Consecutive steps folded into one grey line of prose (web: .toolgroup). */
@Composable
fun RunRow(steps: List<Item>, live: Boolean, showThinking: Boolean = true) {
    val c = Pi.colors
    val label = remember(steps, showThinking) { runLabel(steps, showThinking) }
    // only hidden reasoning: nothing to tell
    if (label.isEmpty && !live) return
    var open by rememberSaveable(steps.first().id) { mutableStateOf(false) }
    Column {
        Row(
            Modifier.fillMaxWidth().pressable { open = !open }.padding(vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Column(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (!label.isEmpty) {
                    Text(
                        buildAnnotatedString {
                            append(labelText(label))
                            if (label.edits > 0 && (label.added > 0 || label.removed > 0)) {
                                append("  ")
                                withStyle(SpanStyle(fontFamily = MonoData.fontFamily, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)) {
                                    withStyle(SpanStyle(color = c.add)) { append("+${label.added}") }
                                    append(" ")
                                    withStyle(SpanStyle(color = c.del)) { append("-${label.removed}") }
                                }
                            }
                        },
                        style = Prose13, color = c.dim,
                    )
                }
                if (live) StepNow(steps.last())
            }
            Box(Modifier.padding(top = 1.dp)) { Chevron(open, c.dim, 15.dp) }
        }
        AnimatedVisibility(open, enter = expandVertically(tween(200, easing = PiEase)) + fadeIn(),
            exit = shrinkVertically(tween(200, easing = PiEase)) + fadeOut()) {
            Column(Modifier.padding(start = 14.dp)) {
                for (s in steps) {
                    if (s.kind == "thinking") { if (showThinking) ThinkingRow(s, inRun = true) } else ToolStep(s)
                }
            }
        }
        // what the agent looked at and passed, seen without unfolding (web: .gimgs)
        val media = remember(steps) {
            val tools = steps.filter { it.kind == "tool" }.map { Tool(it) }
            tools.flatMap { it.images.rasterImages() } to tools.flatMap { it.files.sentFiles() }
        }
        MediaStrip(media.first, media.second, modifier = Modifier.padding(top = 4.dp, bottom = 6.dp))
    }
}

// --- notes, suggestions, asks

@Composable
fun NoteRow(item: Item) {
    val c = Pi.colors
    val level = item.data.str("level")
    val tone = when (level) {
        "warn" -> c.amber
        "error" -> c.coral
        else -> c.dim
    }
    val icon = when (level) {
        "warn" -> R.drawable.ic_warn
        "error" -> R.drawable.ic_error
        else -> R.drawable.ic_info
    }
    val lang = appLang()
    Row(
        Modifier.drawBehind { drawRect(if (level == "warn" || level == "error") tone else c.faint, size = size.copy(width = 2.dp.toPx())) }
            .padding(start = 11.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(painterResource(icon), null, Modifier.size(16.dp), tint = tone)
        Text(Notes.text(item, lang), style = MonoData.copy(fontSize = 12.sp, lineHeight = 18.sp), fontWeight = FontWeight.Medium, color = tone)
    }
}

/** How long suggestions take to fold away when a message is sent. */
const val RETIRE_MS = 300

/** Follow-up rows from the bridge: a tap sends that message (web: .sug). */
@Composable
fun SuggestRows(item: Item, retiring: Boolean = false) {
    val c = Pi.colors
    val submit = com.jotapeveloper.piremote.ui.composer.LocalSubmit.current
    val rows = item.data.arr("items")?.mapNotNull { (it as? JsonPrimitive)?.content }.orEmpty()
    // they grow in instead of popping: the list is anchored at the bottom, so the
    // chat above glides up as they open
    val seen = remember(item.id) { androidx.compose.animation.core.MutableTransitionState(false) }
    // they come in once the reply above has finished revealing, not under unshown text
    seen.targetState = !retiring && (seen.currentState || Revealing.ids.isEmpty())
    AnimatedVisibility(seen, enter = expandVertically(tween(420, easing = PiEase), expandFrom = Alignment.Top) + fadeIn(tween(420)),
        exit = shrinkVertically(tween(RETIRE_MS, easing = PiEase), shrinkTowards = Alignment.Top) + fadeOut(tween(RETIRE_MS))) {
    Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
        for (r in rows) {
            Row(Modifier.fillMaxWidth().pressable(r) { submit(r) }.padding(vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(painterResource(R.drawable.ic_subdir), null, Modifier.padding(top = 1.dp).size(18.dp), tint = c.faint)
                Text(r, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 13.sp, lineHeight = 19.5.sp), color = c.dim)
            }
        }
    }    }
}

// --- time separator

/** "Today 14:32", "Yesterday 22:10", "Mon 22 Sep 09:15", "22 Sep 2025" in the user's language. */
fun sepLabel(t: Long, locale: Locale): String {
    val now = Calendar.getInstance()
    val at = Calendar.getInstance().apply { timeInMillis = t }
    fun sameDay(a: Calendar, b: Calendar) = a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    val hm = DateFormat.getInstanceForSkeleton("HHmm", locale).format(t)
    val rel = RelativeDateTimeFormatter.getInstance(android.icu.util.ULocale.forLocale(locale), null,
        RelativeDateTimeFormatter.Style.LONG, DisplayContext.CAPITALIZATION_FOR_BEGINNING_OF_SENTENCE)
    val yesterday = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    return when {
        sameDay(at, now) -> rel.format(RelativeDateTimeFormatter.Direction.THIS, RelativeDateTimeFormatter.AbsoluteUnit.DAY) + " " + hm
        sameDay(at, yesterday) -> rel.format(RelativeDateTimeFormatter.Direction.LAST, RelativeDateTimeFormatter.AbsoluteUnit.DAY) + " " + hm
        at.get(Calendar.YEAR) == now.get(Calendar.YEAR) ->
            DateFormat.getInstanceForSkeleton("EEEdMMM", locale).format(t).replace(",", "") + " " + hm
        else -> DateFormat.getInstanceForSkeleton("dMMMy", locale).format(t).replace(",", "")
    }
}

/** A wave that tightens towards the date, cut at the text; the right half mirrored (web: sepPath). */
@Composable
fun TimeSepRow(t: Long) {
    val c = Pi.colors
    val locale = LocalConfiguration.current.locales[0]
    val label = remember(t, locale) { sepLabel(t, locale) }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Wave(Modifier.weight(1f), c.faint, mirrored = false)
        Text(label, style = MonoData.copy(fontSize = 11.sp), fontWeight = FontWeight.Medium, color = c.dim)
        Wave(Modifier.weight(1f), c.faint, mirrored = true)
    }
}

@Composable
private fun Wave(modifier: Modifier, color: Color, mirrored: Boolean) {
    Canvas(modifier.height(8.dp).graphicsLayer { if (mirrored) scaleX = -1f }) {
        val px = 1.dp.toPx()
        val w = size.width / px                      // in dp, like the web's px
        if (w <= 0f) return@Canvas
        val f0 = 1f / 10f
        val f1 = 1f / 7f
        val n = max(2, ceil(w).toInt())
        val path = Path()
        for (i in 0..n) {
            val x = w * i / n
            val u = w - x
            val ph = 2 * PI * (f1 * u + (f0 - f1) * u * u / (2 * w))
            val y = 4f - 1.5f * sin(ph).toFloat()
            if (i == 0) path.moveTo(x * px, y * px) else path.lineTo(x * px, y * px)
        }
        drawPath(path, color, style = Stroke(width = 1.1f * px))
    }
}
