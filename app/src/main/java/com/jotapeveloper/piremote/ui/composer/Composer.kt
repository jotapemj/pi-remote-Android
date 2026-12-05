package com.jotapeveloper.piremote.ui.composer

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.content.MediaType
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.content.hasMediaType
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.logic.Slash
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import com.jotapeveloper.piremote.protocol.Conversation
import com.jotapeveloper.piremote.protocol.Kind
import com.jotapeveloper.piremote.protocol.ServerMessage
import com.jotapeveloper.piremote.ui.chat.PiEase
import com.jotapeveloper.piremote.ui.chat.pressable
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.putJsonArray
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.mutableStateListOf
import android.net.Uri

/**
 * The composer's text and what it sends. Lives in the screen so a
 * suggestion row can send through it too (web: submit / stopSending).
 */
@Stable
class ComposerModel(
    private val send: (JsonObject) -> Boolean,
    private val scope: CoroutineScope,
    private val lang: () -> String,
) {
    /** The box's own state: only this kind of field takes pasted images. */
    val input = TextFieldState()
    /** A plain view of the box, to read or replace whole. */
    var field: TextFieldValue
        get() = TextFieldValue(input.text.toString(), input.selection)
        set(v) = input.edit { replace(0, length, v.text); selection = v.selection }
    /** Sent, not in the chat yet: the button turns into a ring. */
    var sending by mutableStateOf(false)
        private set
    /** Bumped on each failed send, so the screen can say why once. */
    var noLink by mutableStateOf(0)
        private set

    /** Set by the screen: what commands can reach. */
    var commands: (() -> CmdContext)? = null
    /** A fork's message: goes into the box once the new branch is open. */
    var prefill: String? = null

    /** Set by the screen: where uploads go (null before login). */
    var uploads: (() -> Uploads?)? = null

    /** Images and files under the field, in the order they came. */
    val attachments = mutableStateListOf<Attachment>()
    private val nextId = java.util.concurrent.atomic.AtomicLong()

    private fun note(res: Int, vararg args: Any) {
        val ctx = commands?.invoke() ?: return
        ctx.note(if (args.isEmpty()) ctx.strings(res) else ctx.strings(res).format(*args))
    }

    /** Gallery, camera: reduce for the model, upload the original to the PC. */
    fun addImages(uris: List<Uri>) {
        val up = uploads?.invoke() ?: return
        for (uri in uris) scope.launch(Dispatchers.IO) {
            val mime = (up.resolver.getType(uri) ?: "image/png").substringBefore(';')
            if (!mime.startsWith("image/")) return@launch
            val bytes = runCatching { up.resolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull() ?: return@launch
            val img = prepareImage(bytes, mime) ?: return@launch
            val (real, _) = up.nameOf(uri)
            val a = Attachment(nextId.getAndIncrement(), imageName(real, mime), bytes.size.toLong(), img, uploads = bytes.size <= UPLOAD_MAX)
            withContext(Dispatchers.Main) { attachments += a }
            if (a.uploads) up.upload(a, mime) { bytes.inputStream() }
        }
    }

    /** Any file: straight to the PC's uploads folder, streamed. */
    fun addFiles(uris: List<Uri>) {
        val up = uploads?.invoke() ?: return
        for (uri in uris) scope.launch(Dispatchers.IO) {
            val (real, size) = up.nameOf(uri)
            val name = real ?: uri.lastPathSegment ?: "file"
            if (size > UPLOAD_MAX) return@launch withContext(Dispatchers.Main) { note(R.string.upload_big, name) }
            val a = Attachment(nextId.getAndIncrement(), name, size.coerceAtLeast(0), null, uploads = true)
            withContext(Dispatchers.Main) { attachments += a }
            up.upload(a, up.resolver.getType(uri)) { up.resolver.openInputStream(uri) ?: error("gone") }
        }
    }

    fun remove(a: Attachment) {
        a.call?.cancel()
        attachments.remove(a)
    }

    /** A prompt; while pi works the bridge queues it as a follow-up. A "/line" runs a command. */
    fun submit(text: String = field.text): Boolean {
        val t = text.trim()
        val own = text == field.text                // from the box, not a suggestion row
        val att = if (own) attachments.toList() else emptyList()
        if (t.isEmpty() && att.isEmpty()) return false
        if (t.startsWith("/") && att.isEmpty()) {
            if (own) field = TextFieldValue("")
            runLine(t)
            return true
        }
        // uploads go when picked; until they finish, nothing is sent
        if (att.any { it.busy }) { note(R.string.upload_wait); return false }
        val images = att.mapNotNull { it.image }
        val files = att.filter { it.image == null }.mapNotNull { it.key }
        val imageFiles = att.filter { it.image != null }.mapNotNull { it.key }
        if (t.isEmpty() && images.isEmpty() && files.isEmpty()) return false
        val msg = buildJsonObject {
            put("type", "prompt")
            put("message", t)
            if (images.isNotEmpty()) putJsonArray("images") {
                for (im in images) addJsonObject { put("type", "image"); put("data", im.data); put("mimeType", im.mime) }
            }
            if (files.isNotEmpty()) putJsonArray("files") { files.forEach(::add) }
            if (imageFiles.isNotEmpty()) putJsonArray("imageFiles") { imageFiles.forEach(::add) }   // each image's path
            put("lang", lang())                    // the session title, in the active language
        }
        // no link: the text and attachments stay
        if (!send(msg)) { noLink++; return false }
        if (own) { field = TextFieldValue(""); attachments.clear() }
        sending = true
        return true
    }

    /** Stop; undoes the send when the model hadn't produced anything yet. */
    fun stop() {
        send(buildJsonObject {
            put("type", "abort")
            put("undo", true)
            put("aggressive", false)
        })
    }

    fun doneSending() { sending = false }

    fun currentLang() = lang()

    /** "/name arg" typed whole and sent (web: runLine). */
    private fun runLine(line: String) {
        val ctx = commands?.invoke() ?: return
        val (name, arg) = Slash.parse(line) ?: return
        val cmd = COMMANDS.firstOrNull { it.n == name }
            ?: return ctx.note("no command called /$name. type / to see the list")
        if (cmd.locked(ctx.state)) return
        if (cmd.needsArg && arg.isEmpty()) return ctx.note("/${cmd.n} <${cmd.argName(lang())}>")
        cmd.run(ctx, arg)
    }

    /** Picked in the palette: with an argument, prefill and wait; without, run and keep the draft (web: choose). */
    fun choose(cmd: Cmd) {
        val text = field.text
        val rest = Slash.after(text, field.selection.start)
        if (cmd.needsArg) {
            val v = "/${cmd.n} $rest"
            field = TextFieldValue(v, TextRange(v.length))
            return
        }
        field = TextFieldValue(rest, TextRange(rest.length))
        commands?.invoke()?.let { cmd.run(it, "") }
    }

    /** Menu > Commands: the palette, from an empty slash. */
    fun openCommands() {
        if (!field.text.startsWith("/")) field = TextFieldValue("/" + field.text, TextRange(1))
    }

    /** The "/" key: puts a slash in front, the draft behind becomes the argument. */
    fun slash() {
        val text = field.text
        if (text.startsWith("/")) return
        field = TextFieldValue("/$text", TextRange(1))
    }

    fun onMessage(m: ServerMessage) {
        when (m) {
            is ServerMessage.Drop -> {
                // a send undone: the text comes back, unless something else was typed
                if (m.restore && field.text.isBlank()) field = TextFieldValue(m.text, TextRange(m.text.length))
                sending = false
            }
            is ServerMessage.ItemAdded -> if (m.item.kind == Kind.USER) sending = false
            else -> Unit
        }
    }
}

val LocalSubmit = staticCompositionLocalOf<(String) -> Unit> { {} }

private enum class Btn { HIDDEN, GO, HALT, WAIT, WAIT_HALT, CONFIRM }

/** Feeds the model from the link while the screen is up. */
@Composable
fun ComposerFeed(model: ComposerModel, events: SharedFlow<ServerMessage>) {
    LaunchedEffect(model, events) { events.collect(model::onMessage) }
}

/**
 * Pill field with the send/stop key inside on the right (web: .entry), and
 * the model line under it (web: .cmeta).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Composer(conv: Conversation, model: ComposerModel, onMacros: () -> Unit, modifier: Modifier = Modifier) {
    val c = Pi.colors
    val context = LocalContext.current
    val s = conv.state
    val busy = s.running && !s.waiting
    val readOnly = s.readOnly
    val has = conv.cwd.isNotEmpty()
    val enabled = conv.ready && has && !readOnly
    val typed = model.field.text.isNotBlank() || model.attachments.isNotEmpty()
    var menu by remember { mutableStateOf(false) }
    val pick = rememberPickers(model, onMacros)

    // the ring lasts until the message shows up, pi starts, or 8 s
    LaunchedEffect(busy) { if (busy) model.doneSending() }
    LaunchedEffect(model.sending) { if (model.sending) { delay(8000); model.doneSending() } }
    val linkMsg = stringResource(R.string.link_send)
    LaunchedEffect(model.noLink) { if (model.noLink > 0) Toast.makeText(context, linkMsg, Toast.LENGTH_SHORT).show() }

    val btn = when {
        typed && enabled && model.field.text.trimStart().startsWith("/") -> Btn.CONFIRM   // a command goes, busy or not
        s.summarizing -> Btn.WAIT_HALT
        typed && enabled -> Btn.GO                 // while busy it queues (Android: like Claude)
        model.sending -> Btn.WAIT
        busy -> Btn.HALT
        else -> Btn.HIDDEN
    }
    val hint = when {
        readOnly -> stringResource(R.string.composer_read_only)
        !conv.ready -> stringResource(R.string.composer_link_wait)
        !has -> stringResource(R.string.composer_pick_first)
        else -> stringResource(R.string.composer_hint)
    }

    val query = if (enabled) Slash.query(model.field.text, model.field.selection.start) else null
    Column(modifier.fillMaxWidth()) {
        // the palette takes what's left: the field must always fit, keyboard up or not
        AnimatedVisibility(query != null, Modifier.weight(1f, fill = false), enter = expandVertically(tween(220, easing = PiEase)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(220, easing = PiEase)) + fadeOut(tween(180))) {
            var last by remember { mutableStateOf("") }
            if (query != null) last = query
            Palette(last, s, model.currentLang(), model::choose)
        }
        AnimatedVisibility(model.attachments.isNotEmpty(), enter = expandVertically(tween(280, easing = PiEase)),
            exit = shrinkVertically(tween(280, easing = PiEase))) {
            AttachmentRow(model.attachments, model::remove)
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            val focus = remember { MutableInteractionSource() }
            val focused by focus.collectIsFocusedAsState()
            val border by animateColorAsState(if (focused) c.faint else c.rule, tween(180), label = "border")
            val endPad by androidx.compose.animation.core.animateDpAsState(
                if (btn == Btn.HIDDEN) 20.dp else 52.dp, tween(220, easing = PiEase), label = "pad",
            )
            val shape = RoundedCornerShape(26.dp)
            val maxH = (LocalConfiguration.current.screenHeightDp * 0.38f).dp
            val style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 1.45.em, color = c.fieldInk)
            BasicTextField(
                model.input,
                enabled = enabled, textStyle = style, cursorBrush = SolidColor(c.amber),
                interactionSource = focus,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                lineLimits = TextFieldLineLimits.MultiLine(),
                modifier = Modifier.fillMaxWidth().heightIn(max = maxH)
                    // images from the keyboard or a paste join the row (web: paste)
                    .contentReceiver { content ->
                        if (!content.hasMediaType(MediaType.Image)) return@contentReceiver content
                        val clip = content.clipEntry.clipData
                        val uris = (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
                        model.addImages(uris)
                        content.consume { it.uri != null }
                    }
                    .graphicsLayer { alpha = if (readOnly) 0.6f else 1f }
                    .clip(shape).background(c.panel).border(1.dp, border, shape)
                    .padding(start = 54.dp, end = endPad, top = 15.dp, bottom = 15.dp),
                decorator = { inner ->
                    Box {
                        if (model.input.text.isEmpty()) {
                            Text(hint, style = style.copy(color = c.faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        inner()
                    }
                },
            )
            val keyboard = LocalSoftwareKeyboardController.current
            Box(Modifier.align(Alignment.CenterStart).padding(start = 9.dp)) {
                SlashKey(enabled, query != null || menu, Modifier) {
                    // palette open: the key closes it; else the menu (and the keyboard goes)
                    if (query != null) model.field = TextFieldValue("")
                    else { keyboard?.hide(); menu = !menu }
                }
                PlusMenu(menu, { menu = false }, pick)
            }
            SendKey(btn, Modifier.padding(end = 9.dp)) {
                when (btn) {
                    Btn.GO, Btn.CONFIRM -> model.submit()
                    Btn.HALT, Btn.WAIT_HALT -> model.stop()
                    else -> Unit
                }
            }
        }
        Meta(conv)
    }
}

/** The key that opens the palette, left in the field (web: .slashb). */
@Composable
private fun SlashKey(enabled: Boolean, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Pi.colors
    val border by animateColorAsState(if (on) c.amber else c.rule, tween(180), label = "slash")
    val turn by animateFloatAsState(if (on) 45f else 0f, tween(220, easing = PiEase), label = "turn")
    Box(
        modifier.size(36.dp).graphicsLayer { alpha = if (enabled) 1f else 0.5f }.clip(CircleShape).background(c.raise)
            .border(1.dp, border, CircleShape)
            .then(if (enabled) Modifier.pressable(stringResource(R.string.palette_commands), onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.ic_add), null, Modifier.size(22.dp).rotate(turn), tint = c.amber)
    }
}

/** Send and stop share one key and cross-fade (web: .send and its states). */
@Composable
private fun SendKey(btn: Btn, modifier: Modifier, onClick: () -> Unit) {
    val c = Pi.colors
    val shown = btn != Btn.HIDDEN
    val scale by animateFloatAsState(if (shown) 1f else 0.6f, tween(200, easing = PiEase), label = "scale")
    val alpha by animateFloatAsState(if (shown) 1f else 0f, tween(180), label = "alpha")
    val muted = btn == Btn.HALT || btn == Btn.WAIT_HALT
    val bg by animateColorAsState(if (muted) c.raise else c.amber, tween(180), label = "bg")
    val ink = if (muted) c.ink else c.onAmber
    val label = stringResource(if (muted) R.string.composer_stop else R.string.composer_send)
    Box(
        modifier.size(36.dp).graphicsLayer { scaleX = scale; scaleY = scale; this.alpha = alpha }
            .clip(CircleShape).background(bg)
            .then(if (muted) Modifier.border(1.dp, c.dim, CircleShape) else Modifier)
            .then(if (shown) Modifier.pressable(label, onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(btn, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(180)) }, label = "key") { b ->
            when (b) {
                Btn.GO, Btn.HIDDEN -> Icon(painterResource(R.drawable.ic_up), label, Modifier.size(18.dp), tint = ink)
                Btn.CONFIRM -> Icon(painterResource(R.drawable.ic_check), label, Modifier.size(18.dp), tint = ink)
                Btn.HALT -> Icon(painterResource(R.drawable.ic_halt), label, Modifier.size(18.dp), tint = ink)
                Btn.WAIT, Btn.WAIT_HALT -> Ring(ink)
            }
        }
    }
}

/** Thin spinning ring in the text colour (web: .sspin). */
@Composable
private fun Ring(color: androidx.compose.ui.graphics.Color) {
    val turn by rememberInfiniteTransition(label = "ring").animateFloat(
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

/** "Global:  model  ·  thinking  ·  2 queued", small and to the right (web: .cmeta). */
@Composable
private fun Meta(conv: Conversation) {
    val c = Pi.colors
    val s = conv.state
    if (conv.cwd.isEmpty()) {
        Box(Modifier.heightIn(min = 19.dp))
        return
    }
    val parts = buildList {
        add(stringResource(if (s.projectProvenance) R.string.prov_project else R.string.prov_global) + ":  " +
            (s.model ?: stringResource(R.string.no_model)))
        add(s.thinking ?: "-")
        if (s.followUps > 0) add("${s.followUps} " + stringResource(R.string.composer_queued))
    }
    Text(
        parts.joinToString("  ·  "), Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 5.dp),
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 14.sp), color = c.faint,
        maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.End,
    )
}
