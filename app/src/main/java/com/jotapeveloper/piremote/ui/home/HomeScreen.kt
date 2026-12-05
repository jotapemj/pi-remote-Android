package com.jotapeveloper.piremote.ui.home

import com.jotapeveloper.piremote.ui.rail.SessionSheet
import com.jotapeveloper.piremote.ui.rail.ForkPoint
import com.jotapeveloper.piremote.ui.rail.TreeSheet
import com.jotapeveloper.piremote.ui.rail.ForkPicker
import com.jotapeveloper.piremote.ui.rail.ForkConfirm
import com.jotapeveloper.piremote.ui.rail.forkMessage
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import com.jotapeveloper.piremote.ui.rail.WorktreeSheet
import com.jotapeveloper.piremote.ui.rail.BrowseSheet
import com.jotapeveloper.piremote.ui.rail.RailSheet
import com.jotapeveloper.piremote.ui.rail.SearchSheet
import com.jotapeveloper.piremote.ui.rail.TrashModel
import com.jotapeveloper.piremote.ui.rail.TrashSheet
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.RectangleShape
import kotlinx.coroutines.launch
import com.jotapeveloper.piremote.ui.rail.BridgeApi
import com.jotapeveloper.piremote.ui.rail.RailActions
import com.jotapeveloper.piremote.ui.rail.RailContent
import com.jotapeveloper.piremote.ui.rail.RailModel
import com.jotapeveloper.piremote.ui.composer.MacroModel
import com.jotapeveloper.piremote.ui.composer.MacroSheet
import com.jotapeveloper.piremote.ui.composer.Uploads
import androidx.compose.ui.platform.LocalContext
import com.jotapeveloper.piremote.protocol.ServerMessage
import com.jotapeveloper.piremote.protocol.str
import com.jotapeveloper.piremote.ui.composer.CmdContext
import com.jotapeveloper.piremote.ui.composer.Confirm
import com.jotapeveloper.piremote.ui.composer.ConfirmDialog
import com.jotapeveloper.piremote.ui.composer.LocalNotes
import com.jotapeveloper.piremote.ui.composer.PendRequest
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.rememberUpdatedState
import com.jotapeveloper.piremote.ui.composer.Composer
import com.jotapeveloper.piremote.ui.composer.ComposerFeed
import com.jotapeveloper.piremote.ui.composer.ComposerModel
import com.jotapeveloper.piremote.ui.composer.LocalSubmit
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jotapeveloper.piremote.AppContainer
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.protocol.Conversation
import com.jotapeveloper.piremote.protocol.link.LinkStatus
import com.jotapeveloper.piremote.ui.chat.ChatList
import com.jotapeveloper.piremote.ui.chat.LightboxHost
import com.jotapeveloper.piremote.ui.chat.LocalMedia
import com.jotapeveloper.piremote.ui.chat.LocalSend
import com.jotapeveloper.piremote.ui.chat.MediaLinks
import androidx.compose.runtime.CompositionLocalProvider
import com.jotapeveloper.piremote.ui.chat.ReadoutBar
import com.jotapeveloper.piremote.ui.chat.ReadoutFeed
import com.jotapeveloper.piremote.ui.chat.ReadoutModel
import com.jotapeveloper.piremote.ui.chat.appLang
import com.jotapeveloper.piremote.ui.theme.MonoData
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.coroutines.delay

/** Web: the cut is only said after this, under the title (LINK_GRACE). */
private const val LINK_GRACE_MS = 1_500L
/** Web: with nothing shown yet, the No link card after this (OFFLINE_AFTER). */
private const val OFFLINE_AFTER_MS = 8_000L

/** What the header says about the link, derived like the web client does. */
sealed interface LinkView {
    data object Fine : LinkView
    /** Chat stays; the line under the title counts the seconds. */
    data class Lagging(val seconds: Long) : LinkView
    /** Nothing to show and it keeps failing: card with retry. */
    data object Lost : LinkView
    data object Refused : LinkView
}

fun linkView(status: LinkStatus, conv: Conversation, now: Long): LinkView = when (status) {
    LinkStatus.Rejected -> LinkView.Refused
    is LinkStatus.Down -> {
        val ms = now - status.sinceMs
        when {
            conv.ready && ms >= LINK_GRACE_MS -> LinkView.Lagging(ms / 1000)
            !conv.ready && status.failures > 0 && ms >= OFFLINE_AFTER_MS -> LinkView.Lost
            else -> LinkView.Fine
        }
    }
    else -> LinkView.Fine
}

/** Header with session and link state, the chat, and the readout. */
@Composable
fun HomeScreen(app: AppContainer) {
    val c = Pi.colors
    val conv by app.link.conversation.collectAsStateWithLifecycle()
    val status by app.link.status.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) { now = System.currentTimeMillis(); delay(500) }
    }
    val view = linkView(status, conv, now)
    val logOut = {
        app.link.stop()
        app.credentials.clear()
    }

    val lang by rememberUpdatedState(appLang())
    val composer = remember(app) { ComposerModel(app.link::send, app.scope) { lang } }
    val creds by app.credentials.current.collectAsStateWithLifecycle()
    val resolver = LocalContext.current.contentResolver
    composer.uploads = { creds?.let { Uploads(app.http, it.address.base, it.token, resolver) } }
    val macros = remember { MacroModel() }
    ComposerFeed(composer, app.link.events)

    // the side rail: projects and conversations
    val rail = remember { RailModel() }
    val trash = remember { TrashModel() }
    var railSheet by remember { mutableStateOf(RailSheet.NONE) }
    var worktreeRepo by remember { mutableStateOf<String?>(null) }
    var sessionSheet by remember { mutableStateOf(SessionSheet.NONE) }
    var forking by remember { mutableStateOf<ForkPoint?>(null) }
    // the fork's message lands in the new branch, not as a draft of the old one
    LaunchedEffect(conv.state.sessionFile) {
        composer.prefill?.let { composer.field = TextFieldValue(it, TextRange(it.length)); composer.prefill = null }
    }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val api = remember(creds) { creds?.let { BridgeApi(app.http, it.address.base, it.token) } }
    // a rename, a turn that ended, another project: the lists may be old
    LaunchedEffect(conv.state.sessionName, conv.state.running, conv.cwd, conv.state.recent) { rail.stale() }

    // what commands reach: notes in the chat, confirmations, the jump to a waiting approval
    val notes = remember { LocalNotes() }
    val pend = remember { PendRequest() }
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    val res = LocalContext.current.resources
    val convNow by rememberUpdatedState(conv)
    val linked by rememberUpdatedState(view is LinkView.Fine)
    composer.commands = {
        CmdContext(
            state = convNow.state, cwd = convNow.cwd, linked = linked, send = app.link::send,
            note = { notes.add(it, convNow.items.lastOrNull()?.id) },
            confirm = { confirm = it }, pend = pend::ask, strings = res::getString,
            tree = { sessionSheet = SessionSheet.TREE }, fork = { sessionSheet = SessionSheet.FORK },
        )
    }
    LaunchedEffect(conv.cwd) { notes.clear() }
    LaunchedEffect(app.link.events) {
        app.link.events.collect { m ->
            when (m) {
                is ServerMessage.Cleared -> { notes.clear(); rail.stale() }
                // a note in the chat, not a raw alert (web)
                is ServerMessage.Rpc -> when (m.command) {
                    "get_last_assistant_text" ->
                        notes.add(m.data.str("text")?.takeIf { it.isNotEmpty() } ?: "—", convNow.items.lastOrNull()?.id)
                    "prompts_list" -> {
                        macros.onList(m.data)
                        m.data.str("error")?.let { notes.add(it, convNow.items.lastOrNull()?.id) }
                    }
                    "prompt_run" -> m.data.str("error")?.let { notes.add(it, convNow.items.lastOrNull()?.id) }
                    // the tree kept the deleted one: everything is fetched again
                    "delete_session" -> if (m.data.str("error") == null) rail.dropAll()
                    "restore_session", "purge_session" -> {
                        val err = m.data.str("error")
                        if (err == null) {
                            m.data.str("path")?.let(trash::drop)
                            if (m.command == "restore_session") rail.dropAll()     // back in the tree
                        } else notes.add(res.getString(R.string.restore_fail), convNow.items.lastOrNull()?.id)
                    }
                    else -> Unit
                }
                else -> Unit
            }
        }
    }
    confirm?.let { q -> ConfirmDialog(q) { confirm = null } }
    MacroSheet(macros, app.link::send)
    val items = remember(conv.items, notes.list.toList()) { notes.merge(conv.items) }
    val readout = remember { ReadoutModel() }
    ReadoutFeed(readout, app.link.events) { app.link.conversation.value }
    // the readout appears with the first turn and then stays (web: barShown)
    var barShown by remember { mutableStateOf(false) }
    if (conv.state.running && !conv.state.waiting) barShown = true

    val closeRail: () -> Unit = { scope.launch { drawer.close() } }
    val railActs = RailActions(
        send = app.link::send, confirm = { confirm = it }, strings = res::getString, close = closeRail,
        addProject = { closeRail(); railSheet = RailSheet.BROWSE },
        search = { closeRail(); railSheet = RailSheet.SEARCH },
        trash = { closeRail(); trash.reload(); railSheet = RailSheet.TRASH },
        worktrees = { worktreeRepo = it },
    )
    when (railSheet) {
        RailSheet.SEARCH -> SearchSheet(api, conv.state.home, railActs) { railSheet = RailSheet.NONE }
        RailSheet.TRASH -> TrashSheet(api, trash, railActs) { railSheet = RailSheet.NONE }
        RailSheet.BROWSE -> BrowseSheet(api, conv.state.home, app.link::request, app.link::send, { confirm = it }, res::getString) {
            railSheet = RailSheet.NONE
        }
        RailSheet.NONE -> Unit
    }
    val pickFork: (ForkPoint) -> Unit = { sessionSheet = SessionSheet.NONE; forking = it }
    when (sessionSheet) {
        SessionSheet.TREE -> TreeSheet(app.link::request, pickFork) { sessionSheet = SessionSheet.NONE }
        SessionSheet.FORK -> ForkPicker(app.link::request, pickFork) { sessionSheet = SessionSheet.NONE }
        SessionSheet.NONE -> Unit
    }
    forking?.let { p ->
        ForkConfirm(p, onDismiss = { forking = null }) { trashOriginal ->
            if (app.link.send(forkMessage(p, trashOriginal))) composer.prefill = p.text
        }
    }
    worktreeRepo?.let { repo ->
        WorktreeSheet(repo, conv.state.home, app.link::request, app.link::send, { confirm = it }, res::getString) { worktreeRepo = null }
    }
    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = conv.ready,
        scrimColor = c.veil,
        drawerContent = {
            ModalDrawerSheet(
                Modifier.fillMaxWidth(0.82f).widthIn(max = 320.dp),
                drawerContainerColor = c.surface, drawerShape = RectangleShape, windowInsets = WindowInsets(0),
            ) {
                RailContent(conv.state, rail, api, drawer.targetValue == DrawerValue.Open, railActs)
            }
        },
    ) {
    Column(Modifier.fillMaxSize().background(c.panel)) {
        Header(conv, view, onLogOut = logOut, onRail = { scope.launch { drawer.open() } })
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            AnimatedContent(view is LinkView.Lost || view is LinkView.Refused,
                transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "body") { blocked ->
                when {
                    blocked && view is LinkView.Refused -> Notice(
                        R.string.rejected_title, R.string.rejected_body, R.string.log_out, logOut,
                    )
                    blocked -> Notice(
                        R.string.link_lost_title, R.string.link_lost_body, R.string.retry, app.link::checkAlive,
                    )
                    !conv.ready -> Box(Modifier.fillMaxSize())
                    conv.cwd.isEmpty() -> Hint(R.string.no_project_body)
                    items.isEmpty() -> Hint(R.string.empty_chat)
                    else -> {
                        val links = remember(creds) { creds?.let { MediaLinks(it.address.base, it.token) } }
                        CompositionLocalProvider(LocalMedia provides links, LocalSend provides app.link::send, LocalSubmit provides { composer.submit(it) }) {
                            val nothing = stringResource(R.string.nothing_waiting)
                            LightboxHost {
                                ChatList(conv, items, pend, { notes.add(nothing, conv.items.lastOrNull()?.id) }, Modifier.fillMaxSize())
                            }
                        }
                    }
                }
            }
        }
        // the footer is a sheet: surface, a hairline on top, round top corners (web: footer::before)
        Column(
            Modifier.fillMaxWidth().footerSheet(c.surface, c.rule)
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                .padding(start = 14.dp, end = 14.dp, top = 9.dp, bottom = 9.dp),
        ) {
            ReadoutBar(conv.state, readout, appLang(), now, shown = barShown && conv.ready)
            Composer(conv, composer, { macros.show(app.link::send) }, Modifier.weight(1f, fill = false))
        }
    }
    }
}

@Composable
private fun Hint(text: Int) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(stringResource(text), Modifier.padding(32.dp), color = Pi.colors.dim, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Header(conv: Conversation, view: LinkView, onLogOut: () -> Unit, onRail: () -> Unit) {
    val c = Pi.colors
    var menu by remember { mutableStateOf(false) }
    val project = conv.cwd.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\')
    val title = when {
        !conv.ready -> stringResource(R.string.app_name)
        conv.cwd.isEmpty() -> stringResource(R.string.app_name)
        else -> conv.state.sessionName ?: stringResource(R.string.untitled)
    }
    Row(
        Modifier.fillMaxWidth().background(c.plate).statusBarsPadding()
            .padding(start = 4.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onRail, enabled = conv.ready) {
            Icon(painterResource(R.drawable.ic_menu), stringResource(R.string.rail_projects), tint = c.dim)
        }
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = if (conv.ready) c.ink else c.dim,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            // the link state replaces the project line, never covers the chat (JP's call on the web)
            val sub = when {
                view is LinkView.Lagging -> stringResource(R.string.link_down, view.seconds)
                !conv.ready -> null
                project.isEmpty() -> stringResource(R.string.no_project)
                else -> project
            }
            if (sub != null) {
                Text(sub, style = MonoData.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                    color = if (view is LinkView.Lagging) c.amber else c.dim, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(painterResource(R.drawable.ic_more_vert), stringResource(R.string.more), tint = c.dim)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.log_out)) },
                    onClick = { menu = false; onLogOut() },
                )
            }
        }
    }
}

@Composable
private fun Notice(title: Int, body: Int, action: Int, onAction: () -> Unit) {
    val c = Pi.colors
    Column(
        Modifier.widthIn(max = 360.dp).padding(24.dp)
            .background(c.surface, RoundedCornerShape(14.dp)).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium, color = c.ink,
            fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(body), style = MaterialTheme.typography.bodyMedium, color = c.dim,
            textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onAction, shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = c.amber, contentColor = c.onAmber),
        ) { Text(stringResource(action), fontWeight = FontWeight.SemiBold) }
    }
}

/** Surface with an 18 dp top-rounded hairline along the top edge only. */
private fun Modifier.footerSheet(fill: androidx.compose.ui.graphics.Color, line: androidx.compose.ui.graphics.Color) =
    drawBehind {
        val r = 18.dp.toPx()
        val w = 1.dp.toPx()
        val shape = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, size.height)
            lineTo(0f, r)
            quadraticTo(0f, 0f, r, 0f)
            lineTo(size.width - r, 0f)
            quadraticTo(size.width, 0f, size.width, r)
            lineTo(size.width, size.height)
            close()
        }
        drawPath(shape, fill)
        val edge = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, r + w)
            lineTo(0f, r)
            quadraticTo(0f, 0f, r, 0f)
            lineTo(size.width - r, 0f)
            quadraticTo(size.width, 0f, size.width, r)
            lineTo(size.width, r + w)
        }
        drawPath(edge, line, style = androidx.compose.ui.graphics.drawscope.Stroke(w))
    }
