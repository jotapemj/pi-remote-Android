package com.jotapeveloper.piremote.ui.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.logic.Ask
import com.jotapeveloper.piremote.logic.AskChoice
import com.jotapeveloper.piremote.logic.Explain
import com.jotapeveloper.piremote.logic.Quiz
import com.jotapeveloper.piremote.logic.QuizDraft
import com.jotapeveloper.piremote.logic.QuizQuestion
import com.jotapeveloper.piremote.logic.answerMessage
import com.jotapeveloper.piremote.logic.toolKind
import com.jotapeveloper.piremote.protocol.Item
import com.jotapeveloper.piremote.ui.theme.MonoData
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

/** Sends a message to the bridge; false when the socket is down. */
val LocalSend = staticCompositionLocalOf<(JsonObject) -> Boolean> { { false } }

/**
 * What lives outside an ask card, so a row leaving the screen or a patch
 * re-rendering it loses nothing (web: quizState): quiz page and drafts, and
 * the dialogs answered here whose patch hasn't come back yet.
 */
@Stable
class AskDrafts {
    val pages = mutableStateMapOf<String, Int>()
    val drafts = mutableStateMapOf<String, List<QuizDraft>>()
    val sent = mutableStateMapOf<String, Boolean>()
}

val LocalAskDrafts = staticCompositionLocalOf { AskDrafts() }

private val Ask.key get() = rid?.toString().orEmpty()

@Composable
fun AskCard(item: Item) {
    val a = Ask(item)
    val quiz = a.quiz
    when {
        a.closed -> ClosedAsk(a, quiz)
        quiz != null && quiz.isNotEmpty() -> QuizCard(a, quiz)
        else -> OpenAsk(a)
    }
}

// --- frame and parts

@Composable
private fun AskFrame(content: @Composable ColumnScope.() -> Unit) {
    val c = Pi.colors
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Brush.verticalGradient(listOf(c.askA, c.askB)))
            .border(1.dp, c.amber, shape),
        content = content,
    )
}

@Composable
private fun Cap(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(), modifier.padding(start = 13.dp, end = 13.dp, top = 10.dp),
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, lineHeight = 12.sp, letterSpacing = 1.1.sp),
        fontWeight = FontWeight.Bold, color = Pi.colors.amber,
    )
}

@Composable
private fun Title(text: String) {
    Text(text, Modifier.padding(start = 13.dp, end = 13.dp, top = 6.dp),
        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 19.6.sp),
        fontWeight = FontWeight.SemiBold, color = Pi.colors.ink)
}

/** Mono note under the title (web: .ask .body). */
@Composable
private fun MonoBody(text: String) {
    Text(text, Modifier.padding(start = 13.dp, end = 13.dp, top = 6.dp),
        style = MonoData.copy(fontSize = 12.sp, lineHeight = 18.sp), color = Pi.colors.dim)
}

/** Sentence with its mono parts between [Explain.MARK]s. */
@Composable
private fun marked(s: String): AnnotatedString {
    val c = Pi.colors
    return buildAnnotatedString {
        s.split(Explain.MARK).forEachIndexed { i, part ->
            if (i % 2 == 1) withStyle(SpanStyle(fontFamily = MonoData.fontFamily, fontWeight = FontWeight.Medium, background = c.raise, color = c.lit)) {
                append(" $part ")
            } else append(part)
        }
    }
}

/** What exactly will run: the tool, the command in words, the command (web: .ask .what). */
@Composable
private fun What(a: Ask) {
    val c = Pi.colors
    val detail = a.detail ?: return
    val lang = appLang()
    val says = remember(a.tool, detail, lang) { Explain.explain(a.tool, detail, lang) }
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier.padding(start = 13.dp, end = 13.dp, top = 9.dp).fillMaxWidth().clip(shape).background(c.box)
            .border(1.dp, c.rule, shape),
    ) {
        Row(Modifier.fillMaxWidth().background(c.head).padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Icon(painterResource(toolIcon(toolKind(a.tool))), null, Modifier.size(15.dp), tint = c.headInk)
            Text(a.tool ?: stringResource(R.string.tool_generic), style = MonoData.copy(fontSize = 13.sp, lineHeight = 18.sp),
                fontWeight = FontWeight.Medium, color = c.headInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (says.isNotEmpty()) {
            Column(Modifier.padding(horizontal = 10.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (s in says) Text(marked(s), style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp), color = c.boxInk)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.rule))
        }
        Text(
            detail, style = MonoData.copy(fontSize = 12.sp, lineHeight = 18.sp), color = c.boxInk,
            modifier = Modifier.fillMaxWidth().heightIn(max = 190.dp).verticalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 9.dp),
        )
    }
}

private enum class Tone { PLAIN, YES, NO }

/** Option button (web: .opt, .opt.yes, .opt.no). */
@Composable
private fun Opt(text: String, tone: Tone, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Pi.colors
    val color = when {
        !enabled -> c.dim
        tone == Tone.YES -> c.mint
        tone == Tone.NO -> c.coral
        else -> c.ink
    }
    val border = if (!enabled || tone == Tone.PLAIN) c.rule else color
    val shape = RoundedCornerShape(5.dp)
    Box(
        modifier.widthIn(min = 96.dp).alpha(if (enabled) 1f else 0.45f).clip(shape).background(c.raise).border(1.dp, border, shape)
            .then(if (enabled) Modifier.pressable(text, onClick) else Modifier)
            .padding(horizontal = 13.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, lineHeight = 14.sp),
            fontWeight = FontWeight.Medium, color = color, textAlign = TextAlign.Center)
    }
}

/** Answered, cancelled or closed by pi: always what was given; only colour and icon change. */
@Composable
private fun verdict(a: Ask): Triple<String, Int, Color> {
    val c = Pi.colors
    return when {
        a.expired -> Triple(stringResource(R.string.ask_expired), R.drawable.ic_history_off, c.faint)
        else -> {
            val qa = a.quizAnswers
            val said = if (qa != null) Quiz.label(qa, stringResource(R.string.quiz_skipped)) else a.answered.orEmpty()
            Triple(stringResource(R.string.ask_answered) + ": " + said,
                if (a.cancelled) R.drawable.ic_cancel else R.drawable.ic_done, if (a.cancelled) c.coral else c.mint)
        }
    }
}

@Composable
private fun Verdict(a: Ask) {
    val (text, icon, color) = verdict(a)
    Row(Modifier.padding(start = 13.dp, end = 13.dp, top = 9.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Icon(painterResource(icon), null, Modifier.size(16.dp), tint = color)
        Text(text, style = MonoData.copy(fontSize = 12.sp, lineHeight = 16.sp), fontWeight = FontWeight.Medium, color = color)
    }
}

// --- open dialog: select, confirm, input, editor

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OpenAsk(a: Ask) {
    val send = LocalSend.current
    val drafts = LocalAskDrafts.current
    val sent = drafts.sent[a.key] == true
    var typing by remember { mutableStateOf(false) }
    // no patch back (link dropped, bridge said no): the buttons come back
    LaunchedEffect(sent) { if (sent) { delay(6000); drafts.sent.remove(a.key) } }
    fun answer(choice: String) {
        if (send(answerMessage(a.rid, choice))) drafts.sent[a.key] = true
    }
    AskFrame {
        Cap(stringResource(R.string.ask_asking))
        Title(a.head)
        a.meta.takeIf { it.isNotEmpty() }?.let { MonoBody(it) }
        a.body?.let { MonoBody(it) }
        What(a)
        FlowRow(
            Modifier.fillMaxWidth().padding(start = 13.dp, end = 13.dp, top = 11.dp, bottom = 13.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            val on = !sent
            val grow = Modifier.weight(1f)
            when (a.method) {
                "confirm" -> {
                    Opt(stringResource(R.string.ask_yes), Tone.YES, on, grow) { answer(AskChoice.YES) }
                    Opt(stringResource(R.string.ask_no), Tone.NO, on, grow) { answer(AskChoice.NO) }
                }
                "select" -> {
                    for (o in a.options) Opt(o, Tone.PLAIN, on, grow) { answer(o) }
                    Opt(stringResource(R.string.ask_cancel), Tone.NO, on, grow) { answer(AskChoice.CANCEL) }
                }
                else -> {
                    Opt(stringResource(R.string.ask_type), Tone.PLAIN, on, grow) { typing = true }
                    Opt(stringResource(R.string.ask_cancel), Tone.NO, on, grow) { answer(AskChoice.CANCEL) }
                }
            }
        }
    }
    if (typing) TextAnswerDialog(a, onDismiss = { typing = false }) { text ->
        typing = false
        answer(text)
    }
}

/** Written answer for input and editor (web: openModal with input/area). */
@Composable
private fun TextAnswerDialog(a: Ask, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    val c = Pi.colors
    var text by rememberSaveable { mutableStateOf(a.prefill) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val editor = a.method == "editor"
    Dialog(onDismiss) {
        val shape = RoundedCornerShape(18.dp)
        Column(
            Modifier.fillMaxWidth().clip(shape).background(c.surface).border(1.dp, c.rule, shape).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(a.titleLines.firstOrNull() ?: stringResource(R.string.ask_type), style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold, color = c.ink)
            val lines = a.titleLines.drop(1) + listOfNotNull(a.body)
            for (l in lines) Text(l, style = MaterialTheme.typography.bodySmall, color = c.dim)
            val fieldShape = RoundedCornerShape(10.dp)
            BasicTextField(
                text, { text = it },
                textStyle = (if (editor) MonoData.copy(fontSize = 13.sp, lineHeight = 19.sp) else MaterialTheme.typography.bodyMedium).copy(color = c.ink),
                cursorBrush = SolidColor(c.amber),
                singleLine = !editor, minLines = if (editor) 6 else 1, maxLines = if (editor) 14 else 1,
                keyboardOptions = KeyboardOptions(imeAction = if (editor) ImeAction.Default else ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onOk(text) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus).clip(fieldShape).background(c.raise)
                    .border(1.dp, c.rule, fieldShape).padding(horizontal = 12.dp, vertical = 10.dp),
                decorationBox = { inner ->
                    Box {
                        if (text.isEmpty()) Text(stringResource(R.string.ask_type), style = MaterialTheme.typography.bodyMedium, color = c.faint)
                        inner()
                    }
                },
            )
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Opt(stringResource(R.string.ask_cancel), Tone.PLAIN, true, Modifier.weight(1f), onDismiss)
                Opt(stringResource(R.string.ok), Tone.YES, true, Modifier.weight(1f)) { onOk(text) }
            }
        }
    }
}

// --- ask_user: one question per page

@Composable
private fun QuizCard(a: Ask, qs: List<QuizQuestion>) {
    val c = Pi.colors
    val send = LocalSend.current
    val store = LocalAskDrafts.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val n = qs.size
    val page = (store.pages[a.key] ?: 0).coerceIn(0, n - 1)
    val drafts = store.drafts[a.key]?.takeIf { it.size == n } ?: List(n) { QuizDraft() }
    val sent = store.sent[a.key] == true
    LaunchedEffect(sent) { if (sent) { delay(6000); store.sent.remove(a.key) } }
    fun go(p: Int) { store.pages[a.key] = p.coerceIn(0, n - 1) }
    fun set(d: QuizDraft) { store.drafts[a.key] = drafts.toMutableList().also { it[page] = d } }
    // a single choice moves on by itself, after a beat to see the pick
    fun forward() { if (page < n - 1) scope.launch { delay(220); go(page + 1) } }
    val skippedWord = stringResource(R.string.quiz_skipped)

    AskFrame {
        Row(Modifier.padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Cap(qs[page].header ?: stringResource(R.string.ask_asking), Modifier.weight(1f))
            if (n > 1) Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                PagerArrow(back = true, enabled = page > 0) { go(page - 1) }
                Text("${page + 1} / $n", style = MonoData.copy(fontSize = 12.sp), fontWeight = FontWeight.Medium, color = c.dim)
                PagerArrow(back = false, enabled = page < n - 1) { go(page + 1) }
            }
        }
        AnimatedContent(page, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "quiz") { p ->
            val q = qs[p]
            val d = drafts[p]
            Column {
                Title(q.question)
                Column(Modifier.padding(start = 13.dp, end = 13.dp, top = 9.dp)) {
                    q.options.forEachIndexed { i, o ->
                        QuizOptionRow(i, o.label, o.description, recommended = q.recommended == i + 1, selected = i in d.sel) {
                            if (sent) return@QuizOptionRow
                            set(d.pick(i, q.multiSelect))
                            if (!q.multiSelect) forward()
                        }
                    }
                    OtherRow(d.other, d.other.isNotBlank(), enabled = !sent, onChange = { set(d.write(it, q.multiSelect)) }) {
                        focusManager.clearFocus()
                        if (d.other.isNotBlank()) forward()
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 13.dp, end = 13.dp, top = 11.dp, bottom = 13.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Opt(stringResource(R.string.ask_cancel), Tone.NO, !sent, Modifier.weight(1f)) {
                if (send(answerMessage(a.rid, AskChoice.CANCEL))) store.sent[a.key] = true
            }
            Opt(stringResource(R.string.quiz_skip), Tone.PLAIN, !sent, Modifier.weight(1f)) {
                set(QuizDraft(skipped = true)); forward()
            }
            Opt(stringResource(R.string.quiz_send), Tone.YES, !sent && drafts.all { it.done }, Modifier.weight(1f)) {
                val r = Quiz.results(qs, drafts)
                if (send(answerMessage(a.rid, Quiz.json(r), Quiz.label(r, skippedWord)))) store.sent[a.key] = true
            }
        }
    }
}

@Composable
private fun PagerArrow(back: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val c = Pi.colors
    Box(Modifier.alpha(if (enabled) 1f else 0.3f).clip(RoundedCornerShape(6.dp))
        .then(if (enabled) Modifier.pressable(onClick = onClick) else Modifier).padding(6.dp)) {
        Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(16.dp).rotate(if (back) 180f else 0f), tint = c.dim)
    }
}

/** Numbered square, label (amber when picked), recommended mark, description (web: .qopt). */
@Composable
private fun QuizOptionRow(i: Int, label: String, description: String?, recommended: Boolean, selected: Boolean, onClick: () -> Unit) {
    val c = Pi.colors
    Column {
        Row(Modifier.fillMaxWidth().pressable(label, onClick).padding(horizontal = 4.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            Num(selected, filled = true) {
                Text("${i + 1}", style = MonoData.copy(fontSize = 12.sp), fontWeight = FontWeight.Medium,
                    color = if (selected) c.onAmber else c.dim)
            }
            Column(Modifier.weight(1f).padding(top = 3.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    buildAnnotatedString {
                        append(label)
                        if (recommended) {
                            append("  ")
                            withStyle(SpanStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp, color = c.mint)) {
                                append(stringResource(R.string.quiz_recommended).uppercase())
                            }
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.5.sp),
                    fontWeight = FontWeight.Medium, color = if (selected) c.amber else c.ink,
                )
                description?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.4.sp), color = c.dim)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.rule))
    }
}

@Composable
private fun Num(selected: Boolean, filled: Boolean, content: @Composable () -> Unit) {
    val c = Pi.colors
    val shape = RoundedCornerShape(6.dp)
    Box(
        Modifier.size(24.dp).clip(shape).background(if (selected && filled) c.amber else c.raise)
            .border(1.dp, if (selected) c.amber else c.rule, shape),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** "Something else": free text as an answer (web: .qother). */
@Composable
private fun OtherRow(value: String, selected: Boolean, enabled: Boolean, onChange: (String) -> Unit, onDone: () -> Unit) {
    val c = Pi.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        Num(selected, filled = false) {
            Icon(painterResource(R.drawable.ic_pen), null, Modifier.size(14.dp), tint = if (selected) c.amber else c.dim)
        }
        val style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp, color = c.ink)
        BasicTextField(
            value, onChange, enabled = enabled, singleLine = true, textStyle = style, cursorBrush = SolidColor(c.amber),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            modifier = Modifier.weight(1f).padding(vertical = 2.dp),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) Text(stringResource(R.string.quiz_other), style = style.copy(color = c.faint))
                    inner()
                }
            },
        )
    }
}

// --- closed: two lines, the detail inside

@Composable
private fun ClosedAsk(a: Ask, quiz: List<QuizQuestion>?) {
    val c = Pi.colors
    val store = LocalAskDrafts.current
    LaunchedEffect(a.key) {                       // closed: its working state is no longer needed
        store.pages.remove(a.key); store.drafts.remove(a.key); store.sent.remove(a.key)
    }
    var open by rememberSaveable(a.item.id) { mutableStateOf(false) }
    val (text, icon, color) = verdict(a)
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(c.surface).border(1.dp, c.rule, shape)) {
        Row(Modifier.fillMaxWidth().pressable { open = !open }.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(a.head, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    fontWeight = FontWeight.SemiBold, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(painterResource(icon), null, Modifier.size(15.dp), tint = color)
                    Text(text, style = MonoData.copy(fontSize = 12.sp, lineHeight = 17.sp), fontWeight = FontWeight.Medium,
                        color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Box(Modifier.alpha(0.7f)) { Chevron(open, c.dim) }
        }
        AnimatedVisibility(open, enter = expandVertically(tween(250, easing = PiSoft)) + fadeIn(),
            exit = shrinkVertically(tween(250, easing = PiSoft)) + fadeOut()) {
            Column {
                Cap(stringResource(R.string.ask_asking))
                if (quiz != null) {
                    QuizClosed(quiz, a)
                    if (a.quizAnswers == null) Verdict(a)
                } else {
                    a.meta.takeIf { it.isNotEmpty() }?.let { MonoBody(it) }
                    a.body?.let { MonoBody(it) }
                    What(a)
                    Verdict(a)
                }
            }
        }
    }
}

/** Each question with what was answered; nothing if cancelled or closed (web: quizClosedHtml). */
@Composable
private fun QuizClosed(qs: List<QuizQuestion>, a: Ask) {
    val c = Pi.colors
    val qa = a.quizAnswers.orEmpty()
    Column(Modifier.padding(bottom = 12.dp)) {
        qs.forEachIndexed { i, q ->
            Column(Modifier.padding(start = 13.dp, end = 13.dp, top = 9.dp)) {
                q.header?.let { Text(it, style = MonoData.copy(fontSize = 13.sp, lineHeight = 18.sp), fontWeight = FontWeight.Medium, color = c.faint) }
                Text(q.question, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    fontWeight = FontWeight.SemiBold, color = c.ink)
                val r = qa.getOrNull(i)
                if (r != null) {
                    val style: TextStyle = MonoData.copy(fontSize = 12.sp, lineHeight = 17.sp)
                    if (r.skipped) Text(stringResource(R.string.quiz_skipped), Modifier.padding(top = 3.dp), style = style,
                        fontWeight = FontWeight.Medium, color = c.faint)
                    else Row(Modifier.padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(painterResource(R.drawable.ic_done), null, Modifier.padding(top = 1.dp).size(15.dp), tint = c.mint)
                        Text(Quiz.text(r), style = style, fontWeight = FontWeight.Medium, color = c.mint)
                    }
                }
            }
        }
    }
}
