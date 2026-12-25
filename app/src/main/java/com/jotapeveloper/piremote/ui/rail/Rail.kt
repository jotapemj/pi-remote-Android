package com.jotapeveloper.piremote.ui.rail

import com.jotapeveloper.piremote.ui.common.pressPoint
import com.jotapeveloper.piremote.ui.common.PressItem
import com.jotapeveloper.piremote.ui.common.PressMenuState
import com.jotapeveloper.piremote.ui.common.PressMenu
import androidx.compose.material3.LocalTextStyle
import com.jotapeveloper.piremote.ui.common.MarqueeText
import androidx.compose.foundation.lazy.rememberLazyListState
import com.jotapeveloper.piremote.ui.common.edgeFade
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.logic.Paths
import com.jotapeveloper.piremote.protocol.BridgeState
import com.jotapeveloper.piremote.protocol.Project
import com.jotapeveloper.piremote.protocol.arr
import com.jotapeveloper.piremote.protocol.long
import com.jotapeveloper.piremote.protocol.str
import com.jotapeveloper.piremote.protocol.bool
import androidx.compose.ui.draw.alpha
import com.jotapeveloper.piremote.ui.chat.PiEase
import com.jotapeveloper.piremote.ui.chat.pressable
import com.jotapeveloper.piremote.ui.composer.Confirm
import com.jotapeveloper.piremote.ui.theme.MonoData
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A conversation on disk: from /api/sessions (its project known) or /api/search (cwd given). */
data class SessionRef(val path: String, val label: String, val mtime: Long, val cwd: String) {
    companion object {
        fun of(o: JsonObject, cwd: String? = null) = SessionRef(
            o.str("path") ?: "", o.str("label") ?: "", o.long("mtime") ?: 0, cwd ?: o.str("cwd") ?: "",
        )
    }
}

/** The bridge's REST side the rail reads (token in the query, like the web). */
class BridgeApi(private val http: OkHttpClient, private val base: HttpUrl, private val token: String) {
    private suspend fun get(path: String, vararg q: Pair<String, String>): JsonObject? = withContext(Dispatchers.IO) {
        val url = base.newBuilder().addPathSegments(path).addQueryParameter("token", token)
            .apply { for ((k, v) in q) addQueryParameter(k, v) }.build()
        runCatching {
            http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                if (!r.isSuccessful) null else Json.parseToJsonElement(r.body?.string().orEmpty()) as? JsonObject
            }
        }.getOrNull()
    }

    suspend fun sessions(project: String): List<SessionRef>? =
        get("api/sessions", "path" to project)?.arr("sessions")?.mapNotNull { (it as? JsonObject)?.let { o -> SessionRef.of(o, project) } }

    /** A folder for the project picker; null when blocked or unreachable. */
    suspend fun browse(path: String): JsonObject? = get("api/browse", "path" to path)

    /** Creates a folder in the picker (bridge 0.139). Null when done, else the code and the bridge's error. */
    suspend fun mkdir(path: String, name: String): Pair<Int, String>? = withContext(Dispatchers.IO) {
        val url = base.newBuilder().addPathSegments("api/mkdir").addQueryParameter("token", token).build()
        val body = buildJsonObject { put("path", path); put("name", name) }.toString()
            .toRequestBody("application/json".toMediaType())
        runCatching {
            http.newCall(Request.Builder().url(url).post(body).build()).execute().use { r ->
                if (r.isSuccessful) null
                else r.code to (runCatching { (Json.parseToJsonElement(r.body?.string().orEmpty()) as? JsonObject)?.str("error") }.getOrNull()
                    ?: "HTTP ${r.code}")
            }
        }.getOrElse { 0 to (it.message?.takeIf(String::isNotBlank) ?: it.javaClass.simpleName) }
    }

    /** The trash of the known projects. Null if it couldn't be read. */
    suspend fun trash(): List<SessionRef>? =
        get("api/trash")?.arr("results")?.mapNotNull { (it as? JsonObject)?.let(SessionRef::of) }

    /** Empty q: the newest conversations across projects. scope "chats": only chats, up to 500. */
    suspend fun search(q: String = "", scope: String = ""): List<SessionRef>? =
        get("api/search", *(listOf("q" to q) + listOfNotNull(scope.takeIf { it.isNotEmpty() }?.let { "scope" to it })).toTypedArray())
            ?.arr("results")?.mapNotNull { (it as? JsonObject)?.let(SessionRef::of) }
}

/** What the rail shows; old lists stay up while new ones load (no flash of "loading"). */
@Stable
class RailModel {
    var recents by mutableStateOf<List<SessionRef>>(emptyList())
    /** The newest chats; more than 5 brings "see all". */
    var chats by mutableStateOf<List<SessionRef>>(emptyList())
    val sessions = mutableStateMapOf<String, List<SessionRef>>()
    var openProject by mutableStateOf("")
    /** Bumped when lists may be old: a turn ended, a delete, a rename... */
    var gen by mutableIntStateOf(0)
        private set

    fun stale() { gen++ }

    /** Everything gone (a delete or restore): the tree is refetched. */
    fun dropAll() { sessions.clear(); gen++ }

    suspend fun refresh(api: BridgeApi) {
        api.search()?.let { recents = it.take(4) }
        api.search(scope = "chats")?.let { chats = it }
        openProject.takeIf { it.isNotEmpty() }?.let { p -> api.sessions(p)?.let { sessions[p] = it } }
    }

    suspend fun toggle(path: String, api: BridgeApi) {
        if (openProject == path) { openProject = ""; return }
        openProject = path
        if (path !in sessions) api.sessions(path)?.let { sessions[path] = it }
    }
}

/** dd/mm/yyyy hh:mm in the app's language (web: when). */
fun whenText(seconds: Long, locale: Locale = Locale.getDefault()): String {
    val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "ddMMyyyyHHmm")
    return SimpleDateFormat(pattern, locale).format(Date(seconds * 1000))
}

private fun msg(type: String, vararg kv: Pair<String, String>) = buildJsonObject {
    put("type", type)
    for ((k, v) in kv) put(k, v)
}

/** What a row of the rail can do. */
class RailActions(
    val send: (JsonObject) -> Boolean,
    val confirm: (Confirm) -> Unit,
    val strings: (Int) -> String,
    val close: () -> Unit,
    val state: () -> BridgeState,
    /** An incognito chat with messages: the send gate asks instead of the turn warning. */
    val leavingIncog: () -> Boolean,
    val addProject: () -> Unit,
    val search: () -> Unit,
    val searchChats: () -> Unit,
    val trash: () -> Unit,
    val worktrees: (String) -> Unit,
    /** A scheduled task's sheet, or the editor for a new one (null). */
    val openTask: (String?) -> Unit = {},
) {
    /** Another conversation relaunches pi: a running turn is cut, so it asks first. */
    private fun guard(go: () -> Unit) {
        if (state().running && !leavingIncog()) confirm(Confirm(strings(R.string.cut_q), strings(R.string.cut_b), onOk = go)) else go()
    }

    fun open(s: SessionRef) { close(); guard { send(msg("open_project", "path" to s.cwd, "session" to s.path)) } }

    /** In the open project pi is alive: a new session; elsewhere, opening the project starts one. */
    fun newSession(project: String, cwd: String) {
        close()
        if (project == cwd) send(msg("new_session")) else guard { send(msg("open_project", "path" to project)) }
    }

    /** A chat; incognito isn't saved. Same mode already open: a new session in the same pi. */
    fun newChat(incognito: Boolean) {
        close()
        val st = state()
        if (st.chat && st.incognito == incognito) { send(msg("new_session")); return }
        if (st.chatDir.isEmpty()) return
        guard { send(buildJsonObject { put("type", "open_project"); put("path", st.chatDir); put("incognito", incognito) }) }
    }

    /** Where a conversation lives: its project's name, or "Chat". */
    fun place(cwd: String): String = if (state().isChat(cwd)) strings(R.string.chat_kind) else Paths.name(cwd)

    fun delete(s: SessionRef) = confirm(Confirm(strings(R.string.delete_session_q), strings(R.string.delete_session_b),
        strings(R.string.delete_session), onOk = {
            // the open one: a new session takes its place, so the rail goes to show its greeting
            if (s.path == state().sessionFile) close()
            send(msg("delete_session", "path" to s.path))
        }))

    fun forget(p: Project) = confirm(Confirm(strings(R.string.remove_project_q), strings(R.string.remove_project_b),
        strings(R.string.remove_project), onOk = { send(msg("forget_project", "path" to p.path)) }))
}

/** The side rail (web: .rail): add and search on top, recents and projects, trash at the foot. */
@Composable
fun RailContent(state: BridgeState, model: RailModel, api: BridgeApi?, open: Boolean, act: RailActions) {
    val c = Pi.colors
    LaunchedEffect(open, model.gen, api) { if (open && api != null) model.refresh(api) }
    val projects = state.recent
    Column(Modifier.fillMaxHeight().statusBarsPadding().padding(start = 11.dp, end = 11.dp, top = 15.dp)) {
        Text("pi remote", Modifier.padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 15.dp),
            style = MonoData.copy(fontSize = 20.sp, lineHeight = 24.sp), fontWeight = FontWeight.SemiBold, color = c.ink)
        // a new chat is THE action; the ghost beside it opens one that isn't saved
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TopButton(R.drawable.ic_kind_chat, stringResource(R.string.new_chat), solid = true, Modifier.weight(1f)) { act.newChat(false) }
            GhostButton(state.incognito) { act.newChat(true) }
        }
        TopButton(R.drawable.ic_add, stringResource(R.string.add_project), solid = false, Modifier.padding(top = 8.dp), act.addProject)
        TopButton(R.drawable.ic_search, stringResource(R.string.search_conv), solid = false, Modifier.padding(top = 8.dp), act.search)
        val ls = rememberLazyListState()
        // every opening starts at the top, never where the last one was left
        LaunchedEffect(open) { if (open) ls.scrollToItem(0) }
        LazyColumn(Modifier.weight(1f).padding(top = 20.dp).edgeFade(ls), ls) {
            // the anchor: lists that load late go in under it, so the top stays the top
            item("top") { Box(Modifier.fillMaxWidth().height(1.dp)) }
            if (model.recents.isNotEmpty()) {
                item("hr") { Head(stringResource(R.string.rail_recent)) }
                // projects and chats mixed: the icon says which (only here)
                items(model.recents, key = { "r:" + it.path }) { s ->
                    val chat = state.isChat(s.cwd)
                    SessionRow(s, act.place(s.cwd) + "  ·  " + whenText(s.mtime), indent = false, act,
                        kind = if (chat) R.drawable.ic_kind_chat else R.drawable.ic_kind_code)
                }
            }
            if (model.chats.isNotEmpty()) {
                item("hc") { Head(stringResource(R.string.chats_head)) }
                items(model.chats.take(5), key = { "c:" + it.path }) { s ->
                    SessionRow(s, whenText(s.mtime), indent = false, act, current = s.path == state.sessionFile)
                }
                if (model.chats.size > 5) item("ca") { SeeAll(act.searchChats) }
            }
            // scheduled tasks, between chats and projects (web: #schedHead)
            if (state.schedOn) {
                item("hs") { Head(stringResource(R.string.sched_head)) }
                item("sn") { NewRow(stringResource(R.string.sched_new), Modifier.padding(start = 12.dp)) { act.close(); act.openTask(null) } }
                items(state.schedules, key = { "s:" + it.str("id") }) { t -> TaskRow(t, state, act) }
            }
            if (projects.isNotEmpty()) item("hp") { Head(stringResource(R.string.rail_projects)) }
            for (p in projects) {
                item("p:" + p.path) {
                    ProjectGroup(p, state, model, api, act)
                }
            }
        }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(top = 12.dp, bottom = 10.dp), horizontalArrangement = Arrangement.End) {
            Box(Modifier.clip(RoundedCornerShape(8.dp)).pressable(stringResource(R.string.trash_title), act.trash).padding(8.dp)) {
                Icon(painterResource(R.drawable.ic_remove), null, Modifier.size(22.dp), tint = c.dim)
            }
        }
    }
}

@Composable
private fun TopButton(icon: Int, label: String, solid: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Pi.colors
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier.fillMaxWidth().height(44.dp).clip(shape).background(if (solid) c.amber else Color.Transparent)
            .then(if (solid) Modifier else Modifier.border(1.dp, c.rule, shape))
            .pressable(label, onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        val ink = if (solid) c.onAmber else c.amber
        Icon(painterResource(icon), null, Modifier.size(17.dp), tint = ink)
        Text(label.replaceFirstChar { it.titlecase() }, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ink)
    }
}

/** Incognito chat: a square outlined button, amber while one is open. */
@Composable
private fun GhostButton(on: Boolean, onClick: () -> Unit) {
    val c = Pi.colors
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier.size(44.dp).clip(shape).border(1.dp, if (on) c.amber else c.rule, shape)
            .pressable(stringResource(R.string.incog_chat), onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.ic_ghost), stringResource(R.string.incog_chat), Modifier.size(19.dp), tint = if (on) c.amber else c.dim)
    }
}

@Composable
private fun SeeAll(onClick: () -> Unit) {
    val label = stringResource(R.string.see_all)
    Text(label, Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).pressable(label, onClick)
        .padding(horizontal = 12.dp, vertical = 10.dp), fontSize = 12.sp, color = Pi.colors.dim)
}

@Composable
private fun Head(text: String) {
    Text(text.uppercase(), Modifier.padding(start = 13.dp, top = 14.dp, bottom = 6.dp),
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, letterSpacing = 1.sp), fontWeight = FontWeight.Bold,
        color = Pi.colors.faint)
}

@Composable
private fun ProjectGroup(p: Project, state: BridgeState, model: RailModel, api: BridgeApi?, act: RailActions) {
    val c = Pi.colors
    val here = p.path == state.cwd
    val isOpen = model.openProject == p.path
    var toggle by remember { mutableIntStateOf(0) }
    LaunchedEffect(toggle) { if (toggle > 0 && api != null) model.toggle(p.path, api) }
    val turn by animateFloatAsState(if (isOpen) 90f else 0f, tween(260, easing = PiEase), label = "ch")
    Column {
        RowWithMenu(
            onClick = { toggle++ },
            label = p.name,
            menu = listOf(
                MenuEntry(R.drawable.ic_newchat, stringResource(R.string.new_session)) { act.newSession(p.path, state.cwd) },
                MenuEntry(R.drawable.ic_subdir, stringResource(R.string.worktrees)) { act.close(); act.worktrees(p.path) },
                MenuEntry(R.drawable.ic_remove, stringResource(R.string.remove_project), bad = true) { act.forget(p) },
            ),
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (here) c.raise else Color.Transparent)
                .padding(horizontal = 13.dp, vertical = 10.dp),
        ) {
            Icon(painterResource(R.drawable.ic_folder), null, Modifier.size(20.dp), tint = if (here) c.amber else c.faint)
            Column(Modifier.weight(1f)) {
                MarqueeText(p.name, style = LocalTextStyle.current.copy(fontSize = 12.sp, lineHeight = 16.sp,
                    fontWeight = if (here) FontWeight.SemiBold else FontWeight.Medium), color = c.ink)
                MarqueeText(Paths.tilde(p.path, state.home), Modifier.padding(top = 3.dp), MonoData.copy(fontSize = 11.sp, lineHeight = 15.sp), c.faint)
            }
            Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(16.dp).rotate(turn), tint = c.faint)
        }
        AnimatedVisibility(isOpen, enter = expandVertically(tween(280, easing = PiEase)) + fadeIn(tween(200)),
            exit = shrinkVertically(tween(280, easing = PiEase)) + fadeOut(tween(200))) {
            Column {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).pressable(stringResource(R.string.new_session)) {
                        act.newSession(p.path, state.cwd)
                    }.padding(start = 30.dp, end = 12.dp, top = 9.dp, bottom = 9.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_add), null, Modifier.size(15.dp), tint = c.amber)
                    Text(stringResource(R.string.new_session).replaceFirstChar { it.titlecase() }, fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold, color = c.amber)
                }
                val list = model.sessions[p.path]
                when {
                    list == null -> Faint(stringResource(R.string.loading))
                    list.isEmpty() -> Faint(stringResource(R.string.no_sessions_yet))
                    else -> for (s in list) SessionRow(s, whenText(s.mtime), indent = true, act, current = s.path == state.sessionFile)
                }
            }
        }
    }
}

/** Create, first and in amber (web: .sess.new). */
@Composable
private fun NewRow(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Pi.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).pressable(label, onClick).then(modifier).padding(end = 12.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Icon(painterResource(R.drawable.ic_add), null, Modifier.size(15.dp), tint = c.amber)
        Text(label.replaceFirstChar { it.titlecase() }, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.amber)
    }
}

/** A task: tap opens its sheet, long press runs, pauses or deletes it (web: schedMenu). */
@Composable
private fun TaskRow(t: kotlinx.serialization.json.JsonObject, state: BridgeState, act: RailActions) {
    val c = Pi.colors
    val id = t.str("id").orEmpty()
    val name = t.str("name").orEmpty()
    val on = t.bool("enabled")
    RowWithMenu(
        onClick = { act.close(); act.openTask(id) },
        label = name,
        menu = listOf(
            MenuEntry(R.drawable.ic_play_o, stringResource(R.string.sched_run_now)) { act.send(com.jotapeveloper.piremote.ui.settings.msg("sched_run", "id" to id)) },
            MenuEntry(if (on) R.drawable.ic_pause else R.drawable.ic_play, stringResource(if (on) R.string.sched_pause else R.string.sched_resume)) {
                act.send(com.jotapeveloper.piremote.ui.settings.msg("sched_enable", "id" to id, "on" to !on))
            },
            MenuEntry(R.drawable.ic_remove, stringResource(R.string.ag_delete_lbl), bad = true) {
                act.confirm(Confirm(act.strings(R.string.sched_del_q), name, act.strings(R.string.ag_delete_lbl), bad = true,
                    onOk = { act.send(com.jotapeveloper.piremote.ui.settings.msg("sched_delete", "id" to id)) }))
            },
        ),
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).padding(start = 12.dp, end = 12.dp, top = 9.dp, bottom = 9.dp),
    ) {
        Icon(painterResource(R.drawable.ic_sched), null, Modifier.size(17.dp), tint = c.faint)
        // paused: dimmed (web: .sched.paused)
        Column(Modifier.weight(1f).alpha(if (on) 1f else 0.55f)) {
            MarqueeText(name, style = LocalTextStyle.current.copy(fontSize = 12.sp, lineHeight = 16.sp), color = c.dim)
            MarqueeText(com.jotapeveloper.piremote.ui.settings.schedHint(state, t), Modifier.padding(top = 2.dp),
                MonoData.copy(fontSize = 11.sp, lineHeight = 15.sp), c.faint)
        }
    }
}

@Composable
private fun Faint(text: String) {
    Text(text, Modifier.padding(start = 30.dp, end = 12.dp, top = 8.dp, bottom = 10.dp), fontSize = 12.sp, color = Pi.colors.faint)
}

@Composable
private fun SessionRow(s: SessionRef, hint: String, indent: Boolean, act: RailActions, current: Boolean = false, kind: Int? = null) {
    val c = Pi.colors
    RowWithMenu(
        onClick = { act.open(s) },
        label = s.label,
        menu = listOf(
            MenuEntry(R.drawable.ic_session, stringResource(R.string.open_session)) { act.open(s) },
            MenuEntry(R.drawable.ic_remove, stringResource(R.string.delete_session), bad = true) { act.delete(s) },
        ),
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (current) c.raise else Color.Transparent)
            .padding(start = if (indent) 30.dp else 12.dp, end = 12.dp, top = 9.dp, bottom = 9.dp),
    ) {
        kind?.let { Icon(painterResource(it), null, Modifier.size(17.dp), tint = c.faint) }
        Column(Modifier.weight(1f)) {
            // one size for every row, measured against Claude Code's drawer
            MarqueeText(s.label, style = LocalTextStyle.current.copy(fontSize = 12.sp, lineHeight = 16.sp),
                color = if (current) c.ink else c.dim)
            MarqueeText(hint, Modifier.padding(top = 2.dp), MonoData.copy(fontSize = 11.sp, lineHeight = 15.sp), c.faint)
        }
    }
}

class MenuEntry(val icon: Int, val label: String, val bad: Boolean = false, val run: () -> Unit)

/** A row: tap does its thing, long press opens its menu (web: the ⋯ and right click). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RowWithMenu(
    onClick: () -> Unit,
    label: String,
    menu: List<MenuEntry>,
    modifier: Modifier,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val c = Pi.colors
    val press = remember { PressMenuState() }
    Box {
        Row(
            Modifier.fillMaxWidth().pressPoint(press).clip(RoundedCornerShape(10.dp))
                .combinedClickable(onClickLabel = label, onClick = onClick, onLongClick = { press.shown = true })
                .then(modifier),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
        // at the finger, to its right (the drawer's left edge has no room)
        PressMenu(press, menu.map { PressItem(it.icon, it.label, it.bad, it.run) })
    }
}
