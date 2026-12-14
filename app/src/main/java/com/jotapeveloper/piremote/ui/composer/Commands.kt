package com.jotapeveloper.piremote.ui.composer

import androidx.compose.foundation.lazy.rememberLazyListState
import com.jotapeveloper.piremote.ui.common.edgeFade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.logic.kilo
import com.jotapeveloper.piremote.protocol.BridgeState
import com.jotapeveloper.piremote.protocol.Item
import com.jotapeveloper.piremote.ui.chat.pressable
import com.jotapeveloper.piremote.ui.theme.MonoData
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.Locale

/**
 * Notes the app writes into the chat itself (web: note()): command output,
 * "nothing waiting"... Each sits after the item that was last when it was
 * made; negative ids never clash with the bridge's.
 */
@Stable
class LocalNotes {
    val list = mutableStateListOf<Pair<Long?, Item>>()
    private var next = -1L

    fun add(text: String, after: Long?) {
        list += after to Item(next--, buildJsonObject {
            put("kind", "note")
            put("level", "info")
            put("text", text)
        })
    }

    fun clear() = list.clear()

    /** The transcript with the notes in place. */
    fun merge(items: List<Item>): List<Item> {
        if (list.isEmpty()) return items
        val byAfter = list.groupBy({ it.first }, { it.second })
        return buildList {
            addAll(byAfter[null].orEmpty())
            for (it in items) { add(it); addAll(byAfter[it.id].orEmpty()) }
        }
    }
}

/** A question before something that can't be undone (web: confirmModal / openModal). */
data class Confirm(
    val title: String,
    val body: String = "",
    val ok: String? = null,
    val onOk: () -> Unit,
    val extra: Pair<String, () -> Unit>? = null,
    /** A ticked box under the text; [onOk] then gets nothing and [onChecked] the box. */
    val check: String? = null,
    val onChecked: ((Boolean) -> Unit)? = null,
    /** The OK is destructive: red. */
    val bad: Boolean = false,
    /** Just telling: OK only, no Cancel. */
    val info: Boolean = false,
)

/** What a command can do. */
class CmdContext(
    val state: BridgeState,
    val cwd: String,
    val linked: Boolean,
    val send: (JsonObject) -> Boolean,
    val note: (String) -> Unit,
    val confirm: (Confirm) -> Unit,
    val pend: () -> Unit,
    val tree: () -> Unit,
    val fork: () -> Unit,
    val strings: (Int) -> String,
    val aggressive: Boolean = false,
    /** An incognito chat with messages: leaving asks on its own (the send gate). */
    val leavingIncog: Boolean = false,
)

/** One "/command": English and Spanish hints only, as in the web. */
class Cmd(
    val n: String,
    private val h: String,
    private val hEs: String,
    private val arg: String? = null,
    private val argEs: String? = null,
    val run: CmdContext.(String) -> Unit,
) {
    val needsArg get() = arg != null
    fun hint(lang: String) = if (lang == "es") hEs else h
    fun argName(lang: String) = if (lang == "es" && argEs != null) argEs else arg
}

private fun msg(type: String, vararg kv: Pair<String, Any>) = buildJsonObject {
    put("type", type)
    for ((k, v) in kv) when (v) {
        is String -> put(k, v)
        is Boolean -> put(k, v)
        is Number -> put(k, v)
    }
}

/**
 * The web's CMDS that work without sheets of later phases. project, resume,
 * fork, model, think, changes, files, tasks, tree, sessdir and help come
 * with their screens.
 */
val COMMANDS: List<Cmd> = listOf(
    Cmd("new", "Start a new session", "Empezar una sesión nueva") {
        if (leavingIncog) send(msg("new_session"))      // the gate asks instead
        else confirm(Confirm(strings(R.string.cmd_new_q), strings(R.string.cmd_new_b), onOk = { send(msg("new_session")) }))
    },
    Cmd("name", "Set the session name", "Poner nombre a la sesión", "label", "etiqueta") { a ->
        if (a.isNotEmpty()) send(msg("set_session_name", "name" to a))
    },
    Cmd("stats", "Tokens, cost, context usage", "Tokens, coste y uso de contexto") {
        send(msg("get_session_stats"))                 // refreshes the meter
        val c = state.context
        val p = c?.percent?.let { String.format(Locale.ROOT, "%.1f%%  ·  ", it) }.orEmpty()
        val t = c?.tokens?.let { kilo(it) + "/" + (c.window?.let(::kilo) ?: "") } ?: "—"
        val cost = c?.raw?.get("cost")?.toString()?.toDoubleOrNull()?.let { String.format(Locale.ROOT, "  ·  $%.4f", it) }.orEmpty()
        note(p + t + cost)
    },
    Cmd("state", "Current session, model, thinking", "Sesión, modelo y nivel actuales") {
        send(msg("get_state"))
        note("${state.sessionName ?: "—"}  ·  ${state.model ?: "—"}  ·  ${state.thinking ?: "off"}")
    },
    Cmd("compact", "Shrink the context now", "Compactar el contexto ahora") {
        confirm(Confirm(strings(R.string.cmd_compact_q), strings(R.string.cmd_compact_b), onOk = { send(msg("compact")) }))
    },
    Cmd("last", "Repeat the last reply", "Repetir la última respuesta") { send(msg("get_last_assistant_text")) },
    Cmd("export", "Write an html transcript", "Guardar el transcripto en html") { send(msg("export_html")) },
    Cmd("steer", "Redirect the running turn", "Corregir el turno en curso", "instruction", "instrucción") { a ->
        if (a.isNotEmpty()) send(msg("steer", "message" to a))
    },
    // same stop as the button
    Cmd("abort", "Stop the current turn", "Parar el turno actual") { send(msg("abort", "aggressive" to aggressive)) },
    Cmd("restart", "Restart pi remote", "Reiniciar pi remote") {
        if (state.running) confirm(Confirm(
            strings(R.string.restart_busy_q), strings(R.string.restart_busy_b), strings(R.string.restart_anyway),
            onOk = { send(msg("restart", "force" to true)) },
            extra = strings(R.string.wait_lbl) to { send(msg("restart")); Unit },
        ))
        else confirm(Confirm(strings(R.string.cmd_restart_q), onOk = { send(msg("restart")) }))
    },
    Cmd("queue", "Show queued messages", "Ver los mensajes en cola") {
        val q = state.raw["queue"] as? JsonObject
        fun n(k: String) = (q?.get(k) as? kotlinx.serialization.json.JsonArray)?.size ?: 0
        note("steering: ${n("steering")}   follow-up: ${n("followUp")}")
    },
    Cmd("clearq", "Drop queued messages", "Vaciar la cola de mensajes") {
        confirm(Confirm(strings(R.string.cmd_clearq_q), onOk = { send(msg("clear_queue")) }))
    },
    Cmd("bash", "Run a command, skipping the model", "Ejecutar un comando saltando el modelo", "command", "comando") { a ->
        if (a.isNotEmpty()) send(msg("bash", "id" to "web", "command" to a))
    },
    Cmd("tree", "See every branch of the session", "Ver todas las ramas de la sesión") { tree() },
    Cmd("fork", "Branch from an earlier message", "Ramificar desde un mensaje anterior") { fork() },
    Cmd("cwd", "Show the working directory", "Mostrar el directorio de trabajo") { note(cwd.ifEmpty { "unknown" }) },
    Cmd("pend", "Jump to a waiting approval", "Ir a la aprobación pendiente") { pend() },
    Cmd("ping", "Check the bridge is alive", "Comprobar que el puente responde") {
        note("socket ${if (linked) "open" else "down"} - agent ${if (state.running) "working" else "idle"} - pi ${if (state.alive) "up" else "gone"}")
    },
).sortedBy { it.n }

/** Need a project: out of a chat (list, help and typed). */
private val NOT_IN_CHAT = setOf("bash", "changes", "files", "tasks", "project", "cwd", "sessdir", "tree", "pend", "state", "ping")
/** Fixed title, nothing on disk: out of an incognito chat too. */
private val NOT_IN_INCOG = setOf("name", "export", "fork")
fun Cmd.shown(s: BridgeState) = !(s.chat && n in NOT_IN_CHAT) && !(s.incognito && n in NOT_IN_INCOG)

/** In read-only mode the bridge refuses anything that acts; shown dimmed (honesty, not security). */
private val READ_CMDS = setOf("stats", "state", "help", "cwd", "sessdir", "ping")
fun Cmd.locked(state: BridgeState) = state.readOnly && n !in READ_CMDS

// --- the list above the field

/** Commands matching what's typed after "/" (web: .palette). */
@Composable
fun Palette(query: String, state: BridgeState, lang: String, onPick: (Cmd) -> Unit) {
    val c = Pi.colors
    val shown = COMMANDS.filter { it.n.startsWith(query.lowercase()) && it.shown(state) }
    val maxH = (LocalConfiguration.current.screenHeightDp * 0.52f).dp
    val head = if (query.isEmpty()) stringResource(R.string.palette_commands)
    else "${stringResource(R.string.palette_commands)} ${stringResource(R.string.palette_matching)} /$query"
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).heightIn(max = maxH)) {
        Text(head.uppercase(), Modifier.padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 8.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, lineHeight = 12.sp, letterSpacing = 1.1.sp),
            fontWeight = FontWeight.Bold, color = c.faint)
        if (shown.isEmpty()) {
            Text("no command matches /$query", Modifier.padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 12.dp),
                style = MonoData.copy(fontSize = 12.sp), color = c.faint)
            return@Column
        }
        val ls = rememberLazyListState()
        LazyColumn(Modifier.weight(1f, fill = false).edgeFade(ls), ls) {
            items(shown, key = { it.n }) { cmd ->
                val off = cmd.locked(state)
                Row(
                    Modifier.fillMaxWidth().alpha(if (off) 0.42f else 1f)
                        .then(if (off) Modifier else Modifier.pressable("/${cmd.n}") { onPick(cmd) })
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("/${cmd.n}" + (cmd.argName(lang)?.let { " <$it>" } ?: ""),
                        style = MonoData.copy(fontSize = 13.sp, lineHeight = 17.sp), fontWeight = FontWeight.SemiBold,
                        color = if (off) c.faint else c.ink, maxLines = 1)
                    Text(if (off) stringResource(R.string.cmd_needs_token) else cmd.hint(lang),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp), color = c.faint,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// --- confirmation

@Composable
fun ConfirmDialog(q: Confirm, onDismiss: () -> Unit) {
    val c = Pi.colors
    Dialog(onDismiss) {
        val shape = RoundedCornerShape(18.dp)
        Column(
            Modifier.fillMaxWidth().clip(shape).background(c.surface).border(1.dp, c.rule, shape).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(q.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = c.ink)
            if (q.body.isNotEmpty()) Text(q.body, style = MaterialTheme.typography.bodyMedium, color = c.dim)
            var ticked by remember { mutableStateOf(true) }
            q.check?.let { label ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).pressable { ticked = !ticked },
                    verticalAlignment = Alignment.Top) {
                    androidx.compose.material3.Checkbox(ticked, { ticked = it }, colors = androidx.compose.material3.CheckboxDefaults.colors(
                        checkedColor = c.amber, checkmarkColor = c.onAmber, uncheckedColor = c.dim))
                    Text(label, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp), color = c.ink)
                }
            }
            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DialogButton(q.ok ?: stringResource(R.string.ok), primary = true, bad = q.bad) {
                    onDismiss(); q.onChecked?.invoke(ticked) ?: q.onOk()
                }
                q.extra?.let { (label, run) -> DialogButton(label, primary = false) { onDismiss(); q.onChecked?.invoke(ticked); run() } }
                if (!q.info) DialogButton(stringResource(R.string.ask_cancel), primary = false, onClick = onDismiss)
            }
        }
    }
}

@Composable
private fun DialogButton(text: String, primary: Boolean, bad: Boolean = false, onClick: () -> Unit) {
    val c = Pi.colors
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.fillMaxWidth().clip(shape).background(if (primary) (if (bad) c.coral else c.amber) else c.raise)
            .then(if (primary) Modifier else Modifier.border(1.dp, c.rule, shape))
            .pressable(text, onClick).padding(vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text.replaceFirstChar { it.titlecase() }, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
            color = if (primary) (if (bad) androidx.compose.ui.graphics.Color.White else c.onAmber) else c.ink)
    }
}

/** Counter the chat watches to jump to the waiting approval. */
@Stable
class PendRequest {
    var tick by mutableIntStateOf(0)
        private set
    fun ask() { tick++ }
}
