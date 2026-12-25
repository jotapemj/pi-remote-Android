package com.jotapeveloper.piremote.ui.home

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import com.jotapeveloper.piremote.ui.common.MarqueeText
import com.jotapeveloper.piremote.ui.theme.chatSp
import com.jotapeveloper.piremote.ui.common.LocalVeil
import com.jotapeveloper.piremote.ui.common.Veil
import com.jotapeveloper.piremote.ui.common.VeilLayer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import kotlinx.serialization.json.JsonObject
import com.jotapeveloper.piremote.protocol.obj
import com.jotapeveloper.piremote.protocol.bool
import com.jotapeveloper.piremote.logic.turnSaid
import com.jotapeveloper.piremote.ui.chat.VoiceUi
import com.jotapeveloper.piremote.ui.chat.LocalVoice
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.jotapeveloper.piremote.ui.settings.SettingsSheet
import com.jotapeveloper.piremote.ui.settings.SettingsAccess
import com.jotapeveloper.piremote.ui.chat.LocalBehaviour
import com.jotapeveloper.piremote.ui.chat.LocalVisuals
import com.jotapeveloper.piremote.ui.chat.SentFile
import com.jotapeveloper.piremote.ui.chat.LocalSentOpen
import com.jotapeveloper.piremote.ui.files.SentSheet
import com.jotapeveloper.piremote.ui.files.FilesTab
import com.jotapeveloper.piremote.ui.files.FilesAccess
import com.jotapeveloper.piremote.ui.files.FilesSheet
import com.jotapeveloper.piremote.protocol.long
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import com.jotapeveloper.piremote.logic.BgTask
import com.jotapeveloper.piremote.protocol.arr
import com.jotapeveloper.piremote.ui.bg.BgAccess
import com.jotapeveloper.piremote.ui.bg.BgLine
import com.jotapeveloper.piremote.ui.bg.BgListSheet
import com.jotapeveloper.piremote.ui.bg.BgTaskSheet
import com.jotapeveloper.piremote.ui.bg.LocalBg
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.os.Build
import android.Manifest
import com.jotapeveloper.piremote.bg.Notices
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
import androidx.compose.animation.AnimatedVisibility
import com.jotapeveloper.piremote.ui.chat.PiEase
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
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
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
    // one veil for every sheet the screen opens
    val veil = remember { Veil() }
    androidx.compose.runtime.CompositionLocalProvider(LocalVeil provides veil) { HomeBody(app) }
}

@Composable
private fun HomeBody(app: AppContainer) {
    val c = Pi.colors
    val conv by app.link.conversation.collectAsStateWithLifecycle()
    // the first snapshot lets the boot curtain go (web: boot())
    LaunchedEffect(conv.ready) { if (conv.ready) com.jotapeveloper.piremote.ui.common.Boot.ready = true }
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

    // notices of a turn that ends or asks while the app is away (Android 13+ asks once)
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val ctx = LocalContext.current
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && !Notices.allowed(ctx)) notify.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    val lang by rememberUpdatedState(appLang())
    val composer = remember(app) {
        ComposerModel(app.link::send, app.scope, { lang }, { app.prefs.behaviour.value }, { app.link.conversation.value.state.running })
    }
    val behaviour by app.prefs.behaviour.collectAsStateWithLifecycle()
    val voicePrefs by app.prefs.voice.collectAsStateWithLifecycle()
    val voicePlaying by app.voice.playing.collectAsStateWithLifecycle()
    val voiceLoading by app.voice.loading.collectAsStateWithLifecycle()
    val look by app.prefs.look.collectAsStateWithLifecycle()
    var settings by remember { mutableStateOf(false) }
    // a scheduled task's pages, opened from the rail or its notification
    var schedOpen by remember { mutableStateOf<com.jotapeveloper.piremote.ui.settings.SchedPage?>(null) }
    val openSched by app.openSched.collectAsStateWithLifecycle()
    LaunchedEffect(openSched) {
        openSched?.let { id -> schedOpen = com.jotapeveloper.piremote.ui.settings.SchedPage.Task(id); app.openSched.value = null }
    }
    var pickFolder by remember { mutableStateOf<((String) -> Unit)?>(null) }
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
    // background tasks: the list, or one task
    var bgList by remember { mutableStateOf(false) }
    var bgTask by remember { mutableStateOf<Long?>(null) }
    // git changes and project files
    var filesTab by remember { mutableStateOf<FilesTab?>(null) }
    var sent by remember { mutableStateOf<SentFile?>(null) }
    val bg = remember(conv.state.raw) { BgTask.list(conv.state.raw.arr("bg")) }
    // the fork's message lands in the new branch, not as a draft of the old one
    LaunchedEffect(conv.state.sessionFile) {
        composer.prefill?.let { composer.field = TextFieldValue(it, TextRange(it.length)); composer.prefill = null }
    }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    // the rail coming in (button or swipe) puts the keyboard away
    val keys = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focusMgr = androidx.compose.ui.platform.LocalFocusManager.current
    LaunchedEffect(drawer) {
        androidx.compose.runtime.snapshotFlow { drawer.targetValue == DrawerValue.Open }.collect { if (it) { keys?.hide(); focusMgr.clearFocus() } }
    }
    val scope = rememberCoroutineScope()
    composer.covered = { drawer.currentValue != DrawerValue.Closed || drawer.targetValue != DrawerValue.Closed || drawer.isAnimationRunning }
    val api = remember(creds) { creds?.let { BridgeApi(app.http, it.address.base, it.token) } }
    // a rename, a turn that ended, another project: the lists may be old
    LaunchedEffect(conv.state.sessionName, conv.state.running, conv.cwd, conv.state.recent) { rail.stale() }

    // what commands reach: notes in the chat, confirmations, the jump to a waiting approval
    val notes = remember { LocalNotes() }
    val pend = remember { PendRequest() }
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    val restartScope = rememberCoroutineScope()
    val restart = remember { RestartModel(restartScope) }
    // /restart from here: the touch lock goes up with the send
    val sendR: (JsonObject) -> Boolean = { m -> if (m.str("type") == "restart") restart.lock(); app.link.send(m) }
    val res = LocalContext.current.resources
    val convNow by rememberUpdatedState(conv)
    val linked by rememberUpdatedState(view is LinkView.Fine)
    composer.down = { app.link.conversation.value.state.modelDown || !linked }
    // an incognito chat with messages: every way out asks first, in one place (web: the socket's send)
    val leavingIncog: () -> Boolean = {
        val cv = app.link.conversation.value
        cv.state.incognito && cv.items.any { it.kind == "user" }
    }
    DisposableEffect(app.link) {
        app.link.gate = { m ->
            if (m.str("type") !in LEAVING || !leavingIncog()) true
            else {
                confirm = Confirm(res.getString(R.string.incog_q), res.getString(R.string.incog_b), res.getString(R.string.incog_ok),
                    onOk = { app.link.sendNow(m) }, bad = true)
                false
            }
        }
        onDispose { app.link.gate = null }
    }
    composer.commands = {
        CmdContext(
            state = convNow.state, cwd = convNow.cwd, linked = linked, send = sendR,
            note = { notes.add(it, convNow.items.lastOrNull()?.id) },
            confirm = { confirm = it }, pend = pend::ask, strings = res::getString,
            aggressive = app.prefs.behaviour.value.aggressiveAbort,
            tree = { sessionSheet = SessionSheet.TREE }, fork = { sessionSheet = SessionSheet.FORK },
            leavingIncog = leavingIncog(),
        )
    }
    LaunchedEffect(conv.cwd) { notes.clear() }
    val ttsState = conv.state.raw.obj("tts")
    LaunchedEffect(ttsState) {
        app.voice.sync(ttsState) { err -> notes.add(res.getString(R.string.vo_tts_inst_fail) + (err?.let { ": $it" } ?: ""), convNow.items.lastOrNull()?.id) }
    }
    val voiceUi = VoiceUi(
        on = voicePrefs.on && ttsState?.bool("ready") == true, playing = voicePlaying, loading = voiceLoading,
        toggle = { item ->
            app.voice.toggle(item.id, turnSaid(app.link.conversation.value.items, item.id)) {
                notes.add(res.getString(R.string.vo_tts_fail), convNow.items.lastOrNull()?.id)
            }
        },
        warm = { id -> app.voice.warm(id, app.link::send) },
    )
    val dictate = rememberDictate(app, conv.state, voicePrefs, notes = { notes.add(it, convNow.items.lastOrNull()?.id) },
        blank = { composer.field.text.isBlank() && composer.attachments.isEmpty() }) { lang }
    composer.mic = app.dictation
    SideEffect { app.dictation.onText = composer::dictated }
    LaunchedEffect(app.link.events) {
        app.link.events.collect { m ->
            when (m) {
                is ServerMessage.Cleared -> { notes.clear(); rail.stale() }
                // a new turn: its play goes away
                is ServerMessage.ItemAdded -> {
                    if (m.item.kind == "user") app.voice.stop()
                    when (m.item.data.str("key")) {
                        "restarting" -> restart.begin(m.item)
                        // the restart won't happen: the lock (and curtain) go now
                        "read_only", "restart_fail" -> restart.cancel()
                    }
                }
                is ServerMessage.Snapshot -> restart.snapshot {
                    val s = app.link.conversation.value
                    !s.state.raw.bool("loading") && (s.state.raw.str("model") != null || s.cwd.isEmpty())
                }
                // a note in the chat, not a raw alert (web)
                is ServerMessage.Rpc -> when (m.command) {
                    "get_last_assistant_text" ->
                        notes.add(m.data.str("text")?.takeIf { it.isNotEmpty() } ?: "—", convNow.items.lastOrNull()?.id)
                    "prompts_list" -> {
                        macros.onList(m.data)
                        m.data.str("error")?.let { notes.add(it, convNow.items.lastOrNull()?.id) }
                    }
                    "prompt_run" -> m.data.str("error")?.let { notes.add(it, convNow.items.lastOrNull()?.id) }
                    // saved or deleted: the list is asked again
                    "prompt_save", "prompt_delete" -> m.data.str("error")?.let { notes.add(it, convNow.items.lastOrNull()?.id) }
                        ?: run { app.link.send(buildJsonObject { put("type", "prompts_list") }) }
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
    MacroSheet(macros, app.link::send, { confirm = it }, res::getString, conv.cwd)
    var naming by remember { mutableStateOf(false) }      // the title dialog
    // "sent to the trash" after deleting the open session: never shown, the new session keeps its greeting
    val items = remember(conv.items, notes.list.toList()) {
        notes.merge(conv.items).filter { it.data.str("key") != "del_ok" }
    }
    val readout = remember { ReadoutModel() }
    ReadoutFeed(readout, app.link.events) { app.link.conversation.value }
    // the readout appears with the first turn and then stays (web: barShown)
    var barShown by remember { mutableStateOf(false) }
    // another session (a new one too): the bar waits for its first turn
    LaunchedEffect(conv.state.sessionFile) { barShown = false }
    if (conv.state.running && !conv.state.waiting) barShown = true

    val closeRail: () -> Unit = { scope.launch { drawer.close() } }
    val railActs = RailActions(
        send = app.link::send, confirm = { confirm = it }, strings = res::getString, close = closeRail,
        state = { convNow.state }, leavingIncog = leavingIncog,
        addProject = { closeRail(); railSheet = RailSheet.BROWSE },
        search = { closeRail(); railSheet = RailSheet.SEARCH },
        searchChats = { closeRail(); railSheet = RailSheet.SEARCH_CHATS },
        trash = { closeRail(); trash.reload(); railSheet = RailSheet.TRASH },
        worktrees = { worktreeRepo = it },
        openTask = { id ->
            schedOpen = if (id == null) com.jotapeveloper.piremote.ui.settings.SchedPage.Edit(home = true)
                        else com.jotapeveloper.piremote.ui.settings.SchedPage.Task(id)
        },
    )
    when (railSheet) {
        RailSheet.SEARCH -> SearchSheet(api, conv.state.home, railActs) { railSheet = RailSheet.NONE }
        RailSheet.SEARCH_CHATS -> SearchSheet(api, conv.state.home, railActs, "chats") { railSheet = RailSheet.NONE }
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
    if (bgList) BgListSheet(bg, app.link::request, app.link::send, { confirm = it }, res::getString,
        onOpen = { bgList = false; bgTask = it }) { bgList = false }
    bgTask?.let { id -> BgTaskSheet(id, bg, app.link::request, app.link::send, { confirm = it }, res::getString) { bgTask = null } }
    filesTab?.let { tab ->
        creds?.let { cr ->
            val access = remember(cr) { FilesAccess(app.link::request, app.http, cr.address.base, cr.token) }
            FilesSheet(tab, access, onInsertPath = { p ->
                filesTab = null
                composer.input.edit { replace(selection.min, selection.max, "$p ") }
            }) { filesTab = null }
        }
    }
    sent?.let { f ->
        creds?.let { cr ->
            val links = remember(cr) { MediaLinks(cr.address.base, cr.token) }
            SentSheet(f, links, app.http) { sent = null }
        }
    }
    if (settings || schedOpen != null) key(schedOpen) { SettingsSheet(SettingsAccess(
        conv.state, app.prefs, sendR, app.link::request, { confirm = it }, res::getString,
        pickFolder = { pickFolder = it }, logOut = logOut,
        requestLong = { t, f -> app.link.request(t, f, 180_000) },
        voice = app.voice,
        dictation = app.dictation,
        imgUrl = creds?.let { cr -> { u: String ->
            cr.address.base.newBuilder().addPathSegments("api/img").addQueryParameter("token", cr.token).addQueryParameter("u", u).build().toString()
        } },
    ), start = schedOpen) { settings = false; schedOpen = null } }
    pickFolder?.let { onPick ->
        BrowseSheet(api, conv.state.home, app.link::request, app.link::send, { confirm = it }, res::getString, onPick = onPick) { pickFolder = null }
    }
    worktreeRepo?.let { repo ->
        WorktreeSheet(repo, conv.state.home, app.link::request, app.link::send, { confirm = it }, res::getString) { worktreeRepo = null }
    }
    LaunchedEffect(status) { if (status is LinkStatus.Down) restart.linkDown() }
    // the curtain covers the screen, not the sheets: they go
    LaunchedEffect(restart.lock) { if (restart.lock) settings = false }
    val flight = remember { com.jotapeveloper.piremote.ui.chat.SendFlight() }
    Box(Modifier.fillMaxSize()) {
    CompositionLocalProvider(com.jotapeveloper.piremote.ui.chat.LocalFlight provides flight) {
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
        Header(conv, view, onLogOut = logOut, onRail = { scope.launch { drawer.open() } }, onMenu = { settings = true },
            onFiles = { filesTab = if (conv.state.raw["changes"] == null || conv.state.raw["changes"] is kotlinx.serialization.json.JsonNull) FilesTab.FILES else FilesTab.CHANGES },
            onTitle = { naming = true }, covered = composer.covered)
        if (naming) TitleDialog(conv.state.sessionName.orEmpty(), { t ->
            app.link.send(buildJsonObject { put("type", "set_session_name"); put("name", t) })
        }, { naming = false })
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
                    items.isEmpty() -> Greeting(conv.state.sessionFile ?: conv.cwd)
                    else -> {
                        val links = remember(creds) { creds?.let { MediaLinks(it.address.base, it.token) } }
                        CompositionLocalProvider(LocalVoice provides voiceUi, LocalBehaviour provides behaviour, LocalVisuals provides conv.state.raw.bool("visuals"), LocalMedia provides links, LocalSend provides app.link::send, LocalSubmit provides { composer.submit(it) },
                            LocalBg provides BgAccess(bg) { bgTask = it }, LocalSentOpen provides { sent = it }) {
                            val nothing = stringResource(R.string.nothing_waiting)
                            // the reading font and size are the chat's, not the whole app's (web: --chat-font, --chat-size)
                            val t = MaterialTheme.typography
                            val body = t.bodyMedium.copy(fontFamily = look.font.family, fontSize = chatSp(look.chatSp).sp, lineHeight = (chatSp(look.chatSp) * 1.5f).sp)
                            MaterialTheme(typography = t.copy(bodyMedium = body, bodyLarge = body)) {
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
            if (!conv.state.chat) BgLine(bg) { bgList = true }
            ReadoutBar(conv.state, readout, appLang(), now, shown = barShown && conv.ready)
            Composer(conv, composer, { macros.show(app.link::send) }, Modifier.weight(1f, fill = false), linkOk = view is LinkView.Fine,
                dictate = dictate)
        }
    }
    }
    }
    // the sent text flying to its bubble, above the chat and the composer
    com.jotapeveloper.piremote.ui.chat.FlightLayer(flight)
    VeilLayer(LocalVeil.current)
    RestartLayer(restart, appLang())
    }
}

/** What leaves the open conversation. */
private val LEAVING = setOf("open_project", "new_session", "switch_session", "fork")

@Composable
private fun Hint(text: Int) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(stringResource(text), Modifier.padding(32.dp), color = Pi.colors.dim, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Header(conv: Conversation, view: LinkView, onLogOut: () -> Unit, onRail: () -> Unit, onMenu: () -> Unit, onFiles: () -> Unit, onTitle: () -> Unit, covered: () -> Boolean = { false }) {
    val c = Pi.colors
    var menu by remember { mutableStateOf(false) }
    val project = conv.cwd.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\')
    val title = when {
        !conv.ready -> stringResource(R.string.app_name)
        conv.cwd.isEmpty() -> stringResource(R.string.app_name)
        // incognito: fixed title, never named
        conv.state.incognito -> stringResource(R.string.incog_chat)
        conv.state.sessionName != null -> conv.state.sessionName!!
        // "Chat" until a name can come: the bridge names before pi gets the prompt, so a
        // reply with no name means autoname failed; only then the fallback (renamable by hold)
        conv.state.chat && conv.items.none { it.kind == "assistant" } -> stringResource(R.string.chat_kind)
        else -> stringResource(R.string.untitled)
    }
    val bareChat = conv.state.chat && !conv.state.incognito && conv.state.sessionName == null && conv.items.none { it.kind == "assistant" }
    Row(
        Modifier.fillMaxWidth().background(c.plate).statusBarsPadding()
            .padding(start = 4.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onRail, enabled = conv.ready) {
            Icon(painterResource(R.drawable.ic_menu), stringResource(R.string.rail_projects), tint = c.dim)
        }
        val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
        val named = conv.ready && conv.cwd.isNotEmpty() && !conv.state.incognito
        // long press on the title: name the session
        Column(Modifier.weight(1f).padding(start = 4.dp).pointerInput(named) {
            if (named) detectTapGestures(onLongPress = {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); onTitle()
            })
        }) {
            val ink = if (conv.ready) c.ink else c.dim
            Row(verticalAlignment = Alignment.CenterVertically) {
                // ghost and title change as one: the old goes first, the new rises in (never both on top)
                // changed from the rail: the swap waits until it's gone, to be seen
                val now = title to (conv.ready && conv.state.incognito)
                var shown by remember { mutableStateOf(now) }
                LaunchedEffect(now) {
                    if (covered()) { androidx.compose.runtime.snapshotFlow { covered() }.first { !it }; kotlinx.coroutines.delay(60) }
                    shown = now
                }
                AnimatedContent(shown, transitionSpec = {
                    (fadeIn(tween(240, 110)) + androidx.compose.animation.slideInVertically(tween(320, 110, PiEase)) { it / 3 } +
                        androidx.compose.animation.scaleIn(tween(320, 110, PiEase), 0.9f)) togetherWith fadeOut(tween(110)) using androidx.compose.animation.SizeTransform(clip = false)
                }, contentAlignment = Alignment.CenterStart, label = "title") { (t, ghost) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (ghost) Icon(painterResource(R.drawable.ic_ghost), null, Modifier.padding(end = 7.dp).size(17.dp), tint = ink)
                        MarqueeText(t, style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.5.sp, lineHeight = 20.sp), color = ink)
                    }
                }
            }
            // the link state is the cloud at the right now, not this line
            val sub = when {
                !conv.ready -> null
                project.isEmpty() -> stringResource(R.string.no_project)
                conv.state.incognito -> null
                bareChat -> null                                   // the title already says "Chat"
                conv.state.task -> stringResource(R.string.sched_feature)   // a task's session (web: state.task)
                conv.state.chat -> stringResource(R.string.chat_kind)
                else -> project
            }
            // incognito has no line: it folds away instead of jumping
            var lastSub by remember { mutableStateOf("") }
            if (sub != null) lastSub = sub
            AnimatedVisibility(sub != null, enter = androidx.compose.animation.expandVertically(tween(260, easing = PiEase)) + fadeIn(tween(220)),
                exit = androidx.compose.animation.shrinkVertically(tween(260, easing = PiEase)) + fadeOut(tween(160))) {
                MarqueeText(lastSub, style = MonoData.copy(fontSize = 11.sp), color = c.dim)
            }
        }
        // no link: a red cloud, no counter (every theme: coral)
        AnimatedVisibility(view is LinkView.Lagging, enter = fadeIn(tween(200)) + androidx.compose.animation.scaleIn(tween(240, easing = PiEase), 0.6f),
            exit = fadeOut(tween(180)) + androidx.compose.animation.scaleOut(tween(200), 0.6f)) {
            Icon(painterResource(R.drawable.ic_cloud_off), stringResource(R.string.link_lost_title),
                Modifier.padding(horizontal = 8.dp).size(20.dp), tint = c.coral)
        }
        // git changes, with their count (web: #changesBtn)
        // a chat has no project: no git changes, no files
        if (conv.ready && conv.cwd.isNotEmpty() && !conv.state.chat) Box {
            IconButton(onClick = onFiles) {
                Icon(painterResource(R.drawable.ic_diff), stringResource(R.string.files_changes), tint = c.dim)
            }
            val n = conv.state.raw.long("changes") ?: 0
            if (n > 0) Text(if (n > 99) "99+" else "$n",
                Modifier.align(Alignment.TopEnd).padding(top = 7.dp, end = 5.dp).heightIn(min = 16.dp).widthIn(min = 16.dp)
                    .clip(RoundedCornerShape(8.dp)).background(c.amber).padding(horizontal = 4.dp),
                style = MonoData.copy(fontSize = 12.sp, lineHeight = 16.sp), fontWeight = FontWeight.SemiBold, color = c.panel,
                textAlign = TextAlign.Center)
        }
        // the menu: settings, help, about, log out (web: the gear)
        IconButton(onClick = onMenu) {
            Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.set_menu), tint = c.dim)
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

/**
 * Dictation for the composer (web: wireMic, sttSync): null while it is off
 * or nothing can transcribe. Asks the mic permission on the first press, and
 * stops (keeping the text) when the app goes to the background.
 */
@Composable
private fun rememberDictate(
    app: com.jotapeveloper.piremote.AppContainer, state: com.jotapeveloper.piremote.protocol.BridgeState,
    v: com.jotapeveloper.piremote.data.VoicePrefs, notes: (String) -> Unit, blank: () -> Boolean, lang: () -> String,
): com.jotapeveloper.piremote.ui.composer.Dictate? {
    val ctx = LocalContext.current
    val d = app.dictation
    val denied = androidx.compose.ui.res.stringResource(R.string.stt_mic_denied)
    val failed = androidx.compose.ui.res.stringResource(R.string.stt_inst_fail)
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val view = androidx.compose.ui.platform.LocalView.current
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) android.widget.Toast.makeText(ctx, denied, android.widget.Toast.LENGTH_SHORT).show()
    }
    // the install asked from Voice ended: dictation on, or say why not
    val stt = state.stt
    LaunchedEffect(stt) {
        d.sync(stt, turnOn = { app.prefs.setVoice(app.prefs.voice.value.copy(stt = true)) }) { err -> notes(failed + (err?.let { ": $it" } ?: "")) }
    }
    // the browser cuts the mic in the background; here it stops too, keeping what was said
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) d.stop(false) }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    // switched off while recording: what was said stays
    val on = v.stt && state.sttUsable
    LaunchedEffect(on) { if (!on) d.stop(false) }
    if (!on && d.phase == com.jotapeveloper.piremote.voice.Dictation.Phase.IDLE) return null
    val start = androidx.compose.runtime.rememberUpdatedState {
        if (app.link.conversation.value.state.stt?.str("engine") != "remote")
            app.link.send(kotlinx.serialization.json.buildJsonObject { put("type", kotlinx.serialization.json.JsonPrimitive("stt_warm")) })
        // the field goes away under the panel: drop focus first, then close the IME for sure
        focus.clearFocus(force = true); keyboard?.hide()
        (ctx.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
            .hideSoftInputFromWindow(view.windowToken, 0)
        d.start(if (app.prefs.voice.value.sttUi) lang() else "", blank())
    }
    return remember(d) {
        com.jotapeveloper.piremote.ui.composer.Dictate(d,
            allowed = {
                val ok = androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.RECORD_AUDIO) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED
                if (!ok) ask.launch(android.Manifest.permission.RECORD_AUDIO)
                ok
            },
            begin = { start.value() },
        )
    }
}
