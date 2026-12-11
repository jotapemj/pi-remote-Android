package com.jotapeveloper.piremote.ui.bg

import com.jotapeveloper.piremote.ui.common.LocalSheetClose
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.logic.BgState
import com.jotapeveloper.piremote.logic.BgTask
import com.jotapeveloper.piremote.logic.Sh
import com.jotapeveloper.piremote.logic.Shell
import com.jotapeveloper.piremote.logic.finishedNewestFirst
import com.jotapeveloper.piremote.logic.state
import com.jotapeveloper.piremote.protocol.arr
import com.jotapeveloper.piremote.protocol.str
import com.jotapeveloper.piremote.ui.chat.PiEase
import com.jotapeveloper.piremote.ui.chat.pressable
import com.jotapeveloper.piremote.ui.common.edgeFade
import com.jotapeveloper.piremote.ui.common.keepFling
import com.jotapeveloper.piremote.ui.composer.Confirm
import com.jotapeveloper.piremote.ui.rail.BackBar
import com.jotapeveloper.piremote.ui.rail.FullSheet
import com.jotapeveloper.piremote.ui.theme.MonoData
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The tasks the chat rows follow (state.bg) and how to open one. */
class BgAccess(val tasks: List<BgTask>, val open: (Long) -> Unit)

val LocalBg = staticCompositionLocalOf { BgAccess(emptyList()) {} }

/** A clock that ticks each second while [on]: running times count up smoothly. */
@Composable
fun rememberTick(on: Boolean): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(on) { while (on) { now = System.currentTimeMillis(); delay(1000) } }
    return now
}

@Composable
fun bgStateText(s: BgState): String = when (s) {
    is BgState.Running -> stringResource(R.string.bg_running, s.ago)
    is BgState.Watching -> stringResource(R.string.bg_watching, s.ago, s.events.toString())
    BgState.Expired -> stringResource(R.string.bg_expired_s)
    BgState.Noisy -> stringResource(R.string.bg_noisy_s)
    BgState.Done -> stringResource(R.string.bg_done_s)
    is BgState.Failed -> stringResource(R.string.bg_failed_s, s.code?.toString() ?: "?")
    BgState.Killed -> stringResource(R.string.bg_killed_s)
}

/** Status dot: amber and breathing while it runs, mint done, coral failed. */
@Composable
fun BgDot(status: String) {
    val c = Pi.colors
    val color = when (status) { "running" -> c.amber; "done" -> c.mint; "failed" -> c.coral; else -> c.faint }
    val pulse = if (status == "running") rememberInfiniteTransition(label = "dot").animateFloat(
        1f, 0.3f, infiniteRepeatable(tween(800, easing = PiEase), RepeatMode.Reverse), label = "a",
    ).value else 1f
    Box(Modifier.size(8.dp).alpha(pulse).clip(CircleShape).background(color))
}

/** One line at the foot of the chat while something runs (web: .bgline). Mint: what can be tapped. */
@Composable
fun BgLine(tasks: List<BgTask>, onOpen: () -> Unit) {
    val run = tasks.filter { it.running }
    if (run.isEmpty()) return
    val watchOnly = run.all { it.watch }
    val text = when {
        watchOnly && run.size == 1 -> stringResource(R.string.bg_watch_1)
        watchOnly -> stringResource(R.string.bg_watch_n, run.size.toString())
        run.size == 1 -> stringResource(R.string.bg_run_1)
        else -> stringResource(R.string.bg_run_n, run.size.toString())
    }
    Text(text, Modifier.clip(RoundedCornerShape(6.dp)).pressable(text, onOpen).padding(horizontal = 2.dp, vertical = 4.dp),
        fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Pi.colors.mint)
}

private fun msg(type: String, id: Long? = null) = buildJsonObject {
    put("type", type)
    id?.let { put("id", it) }
}

/** Every task of the project: running, then finished (newest first); both fold. */
@Composable
fun BgListSheet(
    live: List<BgTask>,
    request: suspend (String, Map<String, Any?>) -> JsonObject,
    send: (JsonObject) -> Boolean,
    confirm: (Confirm) -> Unit,
    strings: (Int) -> String,
    onOpen: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = Pi.colors
    var all by remember { mutableStateOf<List<BgTask>?>(null) }
    val folded = remember { mutableStateMapOf<String, Boolean>() }
    // what really changes (not the clock or the last line) asks again
    val key = live.joinToString { "${it.id}${it.status}" }
    LaunchedEffect(key) {
        runCatching { request("bg_all", emptyMap()) }.getOrNull()?.let { all = BgTask.list(it.arr("tasks")) }
    }
    val now = rememberTick(all?.any { it.running } == true)
    FullSheet(onDismiss) {
        BackBar(LocalSheetClose.current) { Title(stringResource(R.string.bg_tasks)) }
        val l = all
        if (l == null || l.isEmpty()) {
            Text(stringResource(if (l == null) R.string.git_loading else R.string.bg_none), Modifier.padding(20.dp), fontSize = 13.sp, color = c.faint)
            return@FullSheet
        }
        val run = l.filter { it.running }
        val done = l.finishedNewestFirst()
        val ls = rememberLazyListState()
        LazyColumn(Modifier.fillMaxWidth().weight(1f).keepFling().edgeFade(ls, 22.dp), ls,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 18.dp)) {
            fun section(k: String, title: String, rows: List<BgTask>) {
                if (rows.isEmpty()) return
                item("h$k") {
                    val turn by animateFloatAsState(if (folded[k] == true) 0f else 90f, tween(200), label = "fold")
                    Row(Modifier.fillMaxWidth().pressable(title) { folded[k] = folded[k] != true }.padding(start = 2.dp, top = 14.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(title, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = c.dim)
                        Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(16.dp).rotate(turn), tint = c.dim)
                    }
                }
                if (folded[k] == true) return
                items(rows, key = { "$k${it.id}" }) { r -> BgRowItem(r, now, { onOpen(r.id) }) { stop(r, send, confirm, strings) } }
            }
            section("run", strings(R.string.bg_run_sec), run)
            section("done", strings(R.string.bg_done_sec).format(done.size), done)
        }
    }
}

private fun stop(r: BgTask, send: (JsonObject) -> Boolean, confirm: (Confirm) -> Unit, strings: (Int) -> String) =
    confirm(Confirm(strings(R.string.bg_stop_q).format(r.id), ok = strings(R.string.bg_stop), onOk = { send(msg("bg_stop", r.id)) }))

@Composable
private fun Title(t: String) = Text(t, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Pi.colors.ink)

@Composable
private fun BgRowItem(r: BgTask, now: Long, onOpen: () -> Unit, onStop: () -> Unit) {
    val c = Pi.colors
    val rule = c.rule
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .drawBehind { drawLine(rule, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) }
            .pressable("#${r.id}", onOpen).padding(horizontal = 2.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BgDot(r.status)
        Column(Modifier.weight(1f)) {
            Text("#${r.id} ${r.label}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(bgStateText(r.state(now)), style = MonoData.copy(fontSize = 13.sp), color = if (r.status == "failed") c.coral else c.faint)
        }
        if (r.running) Box(Modifier.clip(RoundedCornerShape(8.dp)).pressable(stringResource(R.string.bg_stop), onStop).padding(6.dp)) {
            Icon(painterResource(R.drawable.ic_halt), null, Modifier.size(20.dp), tint = c.dim)
        } else Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(18.dp), tint = c.faint)
    }
}

/** Shell command in colours (web: .shc .shs .shv .sho .shk). */
@Composable
fun shellText(src: String): AnnotatedString {
    val c = Pi.colors
    return buildAnnotatedString {
        for ((k, t) in Shell.tokens(src)) when (k) {
            Sh.CMD -> withStyle(SpanStyle(color = c.amber)) { append(t) }
            Sh.STR -> withStyle(SpanStyle(color = c.mint)) { append(t) }
            Sh.VAR -> withStyle(SpanStyle(color = c.coral)) { append(t) }
            Sh.OP -> withStyle(SpanStyle(color = c.dim)) { append(t) }
            Sh.COMMENT -> withStyle(SpanStyle(color = c.faint, fontStyle = FontStyle.Italic)) { append(t) }
            Sh.PLAIN -> append(t)
        }
    }
}

/**
 * One task: name and state on top (stop while it runs), then description,
 * coloured command and output, refreshed every 2 s while open.
 */
@Composable
fun BgTaskSheet(
    id: Long,
    live: List<BgTask>,
    request: suspend (String, Map<String, Any?>) -> JsonObject,
    send: (JsonObject) -> Boolean,
    confirm: (Confirm) -> Unit,
    strings: (Int) -> String,
    onDismiss: () -> Unit,
) {
    val c = Pi.colors
    var log by remember { mutableStateOf<JsonObject?>(null) }
    LaunchedEffect(id) {
        while (true) {
            runCatching { request("bg_log", mapOf("id" to id)) }.getOrNull()
                ?.takeIf { (it["id"] as? JsonPrimitive)?.content == id.toString() }?.let { log = it }
            delay(2000)
        }
    }
    val r = live.firstOrNull { it.id == id } ?: log?.takeIf { it.str("error") == null }?.let(::BgTask)
    val now = rememberTick(r?.running == true)
    FullSheet(onDismiss) {
        BackBar(LocalSheetClose.current) { Title(stringResource(R.string.bg_tasks)) }
        if (r == null) {
            Text(log?.str("error") ?: stringResource(R.string.git_loading), Modifier.padding(20.dp), fontSize = 13.sp, color = c.faint)
            return@FullSheet
        }
        val lines = log?.arr("lines")?.mapNotNull { (it as? JsonPrimitive)?.content }
        val scroll = rememberScrollState()
        // opens at the end, where the new output is
        var placed by remember { mutableStateOf(false) }
        LaunchedEffect(lines != null) { if (lines != null && !placed) { scroll.scrollTo(scroll.maxValue); placed = true } }
        Column(Modifier.fillMaxWidth().weight(1f).verticalScrollFaded(scroll).padding(start = 16.dp, end = 16.dp, bottom = 18.dp)) {
            Column(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(stringResource(R.string.bg_task_n, r.id.toString()), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.ink,
                    textAlign = TextAlign.Center)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    BgDot(r.status)
                    Text(bgStateText(r.state(now)), fontSize = 13.sp, color = if (r.status == "failed") c.coral else c.dim)
                }
                if (r.running) {
                    val shape = RoundedCornerShape(8.dp)
                    Text(stringResource(R.string.bg_stop), Modifier.padding(top = 6.dp).clip(shape).border(1.dp, c.coral, shape)
                        .pressable(stringResource(R.string.bg_stop)) { stop(r, send, confirm, strings) }.padding(horizontal = 14.dp, vertical = 7.dp),
                        fontSize = 12.sp, fontWeight = FontWeight.Medium, color = c.coral)
                }
            }
            if (r.label.isNotEmpty() && r.label != r.command) {
                Head(stringResource(R.string.bg_desc))
                Boxed { Text(r.label, fontSize = 14.sp, lineHeight = 20.sp, color = c.ink) }
            }
            if (r.command.isNotEmpty()) {
                val clip = LocalClipboardManager.current
                var copied by remember { mutableStateOf(false) }
                LaunchedEffect(copied) { if (copied) { delay(1400); copied = false } }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Head(stringResource(R.string.bg_cmd)) }
                    Box(Modifier.padding(top = 14.dp).clip(RoundedCornerShape(6.dp))
                        .pressable(stringResource(R.string.bg_cmd)) { clip.setText(AnnotatedString(r.command)); copied = true }.padding(4.dp)) {
                        Icon(painterResource(if (copied) R.drawable.ic_check else R.drawable.ic_copy), null, Modifier.size(18.dp),
                            tint = if (copied) c.mint else c.dim)
                    }
                }
                Boxed(Modifier.horizontalScroll(rememberScrollState())) {
                    Text(shellText(r.command), style = MonoData.copy(fontSize = 13.sp, lineHeight = 19.sp), color = c.ink, softWrap = false)
                }
            }
            Head(stringResource(if (r.watch) R.string.bg_events else R.string.bg_out))
            when {
                lines == null -> Text(stringResource(R.string.git_loading), fontSize = 13.sp, color = c.faint)
                lines.isEmpty() -> Text(stringResource(R.string.bg_no_out), fontSize = 13.sp, color = c.faint)
                else -> Boxed { Text(lines.joinToString("\n"), style = MonoData.copy(fontSize = 12.sp, lineHeight = 18.sp), color = c.ink) }
            }
        }
    }
}

@Composable
private fun Modifier.verticalScrollFaded(s: androidx.compose.foundation.ScrollState): Modifier =
    keepFling().edgeFade(s, 22.dp).verticalScroll(s)

@Composable
private fun Head(t: String) {
    Text(t.uppercase(), Modifier.padding(start = 2.dp, top = 18.dp, bottom = 6.dp),
        style = MonoData.copy(fontSize = 12.sp, letterSpacing = 1.sp), fontWeight = FontWeight.Bold, color = Pi.colors.faint)
}

@Composable
private fun Boxed(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val c = Pi.colors
    val shape = RoundedCornerShape(6.dp)
    Box(Modifier.fillMaxWidth().clip(shape).background(c.panel).border(1.dp, c.rule, shape).then(modifier).padding(horizontal = 14.dp, vertical = 11.dp)) {
        content()
    }
}
