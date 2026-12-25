package com.jotapeveloper.piremote.ui.settings

import com.jotapeveloper.piremote.ui.common.MarqueeText
import com.jotapeveloper.piremote.ui.theme.chatSp
import androidx.compose.ui.text.withStyle
import com.jotapeveloper.piremote.ui.common.close
import com.jotapeveloper.piremote.ui.common.SheetProps
import com.jotapeveloper.piremote.ui.common.SlowClose
import com.jotapeveloper.piremote.ui.common.pillOnly
import com.jotapeveloper.piremote.ui.common.sheetVeil
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.composed
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.unit.em
import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jotapeveloper.piremote.BuildConfig
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.data.Behaviour
import com.jotapeveloper.piremote.data.Lang
import com.jotapeveloper.piremote.data.Look
import com.jotapeveloper.piremote.data.Prefs
import com.jotapeveloper.piremote.logic.Paths
import com.jotapeveloper.piremote.markdown.Markdown
import com.jotapeveloper.piremote.protocol.BridgeState
import com.jotapeveloper.piremote.protocol.arr
import com.jotapeveloper.piremote.protocol.bool
import com.jotapeveloper.piremote.protocol.long
import com.jotapeveloper.piremote.protocol.obj
import com.jotapeveloper.piremote.protocol.str
import com.jotapeveloper.piremote.ui.chat.MarkdownBlocks
import com.jotapeveloper.piremote.ui.chat.pressable
import com.jotapeveloper.piremote.ui.common.edgeFade
import com.jotapeveloper.piremote.ui.common.keepFling
import com.jotapeveloper.piremote.ui.composer.COMMANDS
import com.jotapeveloper.piremote.ui.composer.shown
import com.jotapeveloper.piremote.ui.composer.Confirm
import com.jotapeveloper.piremote.ui.rail.BackBar
import com.jotapeveloper.piremote.ui.rail.FullSheet
import com.jotapeveloper.piremote.ui.theme.JakartaFamily
import com.jotapeveloper.piremote.ui.theme.MonoData
import com.jotapeveloper.piremote.ui.theme.Pi
import com.jotapeveloper.piremote.ui.theme.ReadingFont
import com.jotapeveloper.piremote.ui.theme.ThemeFamily
import com.jotapeveloper.piremote.ui.theme.ThemeMode
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal enum class Page { ROOT, APPEARANCE, LANGUAGE, PREMOTE, FUNCTIONS, BGMODE, BGWAKE, TRUSTED, HELP, ABOUT, UPDATE, VOICE, GENANIM, STT_WHERE, STT_MODEL, STT_LANG, STT_SERVER }

private const val PAYPAL = "https://www.paypal.com/donate/?hosted_button_id=7XGEUCU59RRE4"

internal val Glide = androidx.compose.animation.core.CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

/**
 * A card that answers the finger: the edge lights amber and it gives a
 * little while pressed (web: .pick:hover, :active).
 */
internal fun Modifier.tapCard(shape: androidx.compose.ui.graphics.Shape, bg: Color, label: String?, border: Boolean = true, onClick: () -> Unit) = composed {
    val c = Pi.colors
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val edge by animateColorAsState(if (pressed) c.amber else c.rule, tween(if (pressed) 90 else 260), label = "edge")
    val fill by animateColorAsState(if (pressed && !border) c.raise else bg, tween(if (pressed) 90 else 260), label = "fill")
    val k by animateFloatAsState(if (pressed) 0.985f else 1f, tween(if (pressed) 90 else 260, easing = Glide), label = "k")
    graphicsLayer { scaleX = k; scaleY = k }.clip(shape).background(fill)
        .then(if (border) Modifier.border(1.dp, edge, shape) else Modifier)
        .clickable(src, null, role = androidx.compose.ui.semantics.Role.Button, onClickLabel = label, onClick = onClick)
}

/** A sheet's context wraps the activity's: walk up to it. */
internal tailrec fun android.content.Context.activity(): Activity? = when (this) {
    is Activity -> this
    is android.content.ContextWrapper -> baseContext.activity()
    else -> null
}

/** What the settings reach: the bridge, the dialogs, this phone's prefs. */
class SettingsAccess(
    val state: BridgeState,
    val prefs: Prefs,
    val send: (JsonObject) -> Boolean,
    val request: suspend (String, Map<String, Any?>) -> JsonObject,
    val confirm: (Confirm) -> Unit,
    val strings: (Int) -> String,
    val pickFolder: (onPick: (String) -> Unit) -> Unit,
    val logOut: () -> Unit,
    /** For what may take minutes (a package install). */
    val requestLong: suspend (String, Map<String, Any?>) -> JsonObject = request,
    /** A README image through the bridge (/api/img); null without a link. */
    val imgUrl: ((String) -> String)? = null,
    val voice: com.jotapeveloper.piremote.voice.Voice? = null,
    val dictation: com.jotapeveloper.piremote.voice.Dictation? = null,
)

/** The sheet's scroll, for pages that load more at the bottom (the store). */
internal val LocalSheetScroll = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.foundation.ScrollState?> { null }

internal fun msg(type: String, vararg kv: Pair<String, Any?>) = buildJsonObject {
    put("type", type)
    for ((k, v) in kv) when (v) {
        is kotlinx.serialization.json.JsonElement -> put(k, v)
        is Boolean -> put(k, v)
        is Number -> put(k, v)
        is String -> put(k, v)
    }
}

/** "Applies on restart" dialogs get a third button that saves and restarts now (web: opts.restart). */
internal fun SettingsAccess.restartNow() {
    if (state.running) confirm(Confirm(
        strings(R.string.restart_busy_q), strings(R.string.restart_busy_b), strings(R.string.restart_anyway),
        onOk = { send(msg("restart", "force" to true)) },
        extra = strings(R.string.wait_lbl) to { send(msg("restart")); Unit },
    ))
    else send(msg("restart"))
}

internal fun SettingsAccess.confirmRestart(title: String, body: String, ok: String, onOk: () -> Unit) =
    confirm(Confirm(title, body, ok, onOk = onOk, extra = strings(R.string.set_restart_now) to { onOk(); restartNow() }))

/**
 * The menu (web: the sheet's root page and its notebook of pages). Back
 * goes one page up; on the root it closes.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(a: SettingsAccess, start: SchedPage? = null, onDismiss: () -> Unit) {
    // closing from a row slides the sheet out too, it doesn't vanish
    val sheet = com.jotapeveloper.piremote.ui.common.rememberPiSheetState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val close: () -> Unit = { sheet.close(scope, onDismiss) }
    // a task's pages open straight from the rail, without the menu under them
    val stack = remember { mutableStateListOf<Any>(start ?: Page.ROOT) }
    val page = stack.last()
    // which way the pages turn: forward slides left, back slides right (web: turnTo)
    var dir by remember { mutableIntStateOf(1) }
    // help and about are modals over the sheet, as on the web
    var info by remember { mutableStateOf<Page?>(null) }
    val go: (Page) -> Unit = { if (it == Page.HELP || it == Page.ABOUT) info = it else { dir = 1; stack.add(it) } }
    info?.let { p ->
        com.jotapeveloper.piremote.ui.common.PiModal(stringResource(if (p == Page.HELP) R.string.set_help else R.string.set_about),
            stringResource(R.string.ok), { info = null }) { if (p == Page.HELP) HelpPage(a.state) else AboutPage(a.state) }
    }
    val goAgent: (AgentPage) -> Unit = { dir = 1; stack.add(it) }
    val pop: () -> Unit = { if (stack.size > 1) { dir = -1; stack.removeAt(stack.lastIndex) } else close() }
    val ok = remember { OkSlot() }
    val cache = remember { AgentCache() }
    val forms = remember { AgentForms() }
    val sched = remember { SchedForms().also { if (start is SchedPage.Edit) it.draft = SchedDraft(null) } }
    val goSched: (SchedPage) -> Unit = { dir = 1; stack.add(it) }
    // a form with changes asks before going back (web: compGuard, instrGuard)
    val back: () -> Unit = {
        if (ok.action != null && stack.size > 1) a.confirm(Confirm(a.strings(R.string.ag_discard_q), ok = a.strings(R.string.ag_yes),
            onOk = { ok.action = null; pop() }))
        else pop()
    }
    MenuSheet(sheet, onDismiss, tall = page == AgentPage.Store) {
        BackHandler(stack.size > 1) { back() }
        // the root has no back: only the title (web: .sbar, h2 in small caps)
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 12.dp).heightIn(min = 34.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            if (stack.size > 1) Box(Modifier.clip(RoundedCornerShape(8.dp)).pressable(stringResource(R.string.close), back).padding(4.dp)) {
                Icon(painterResource(R.drawable.ic_arrow_back), null, Modifier.size(22.dp), tint = Pi.colors.dim)
            }
            Text((when (page) { is AgentPage -> agentTitle(page); is SchedPage -> schedTitle(page, a, sched); else -> title(page as Page, a.state) }).uppercase(), Modifier.weight(1f),
                fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.1.em, color = Pi.colors.faint,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            // the page's save: the only way to disk
            ok.action?.let { run ->
                Box(Modifier.clip(CircleShape).background(Pi.colors.amber).pressable(stringResource(R.string.set_confirm), run).padding(7.dp)) {
                    Icon(painterResource(R.drawable.ic_check), null, Modifier.size(20.dp), tint = Pi.colors.onAmber)
                }
            }
        }
        val shift = with(androidx.compose.ui.platform.LocalDensity.current) { 12.dp.roundToPx() }
        AnimatedContent(page, Modifier.fillMaxWidth().weight(1f, fill = false), transitionSpec = {
            val d = dir
            // one thing at a time: the old page goes, the sheet takes its new height, then the new page comes
            (fadeIn(tween(170, delayMillis = 260)) + slideInHorizontally(tween(220, delayMillis = 260, easing = Glide)) { shift * d }) togetherWith
                (fadeOut(tween(110)) + slideOutHorizontally(tween(110)) { -shift * d }) using
                SizeTransform(clip = true) { _, _ -> tween(220, delayMillis = 90, easing = androidx.compose.animation.core.FastOutSlowInEasing) }
        }, label = "page") { page ->
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxWidth().keepFling().edgeFade(scroll, 22.dp).verticalScroll(scroll)
            .padding(start = 14.dp, end = 14.dp, bottom = 18.dp)) {
            if (page is AgentPage) androidx.compose.runtime.CompositionLocalProvider(LocalOk provides ok, LocalSheetScroll provides scroll) {
                AgentPages(page, a, cache, forms, goAgent, pop)
            } else if (page is SchedPage) androidx.compose.runtime.CompositionLocalProvider(LocalOk provides ok) {
                SchedPages(page, a, sched, cache, goSched, pop, close)
            } else when (page as Page) {
                Page.ROOT -> RootPage(a, go, goAgent, close)
                Page.APPEARANCE -> AppearancePage(a.prefs)
                Page.LANGUAGE -> LanguagePage()
                Page.PREMOTE -> {
                    PickRow(R.drawable.ic_tool, stringResource(R.string.set_functions), chevron = true) { go(Page.FUNCTIONS) }
                    PickRow(R.drawable.ic_verified, stringResource(R.string.set_trusted_paths), chevron = true) { go(Page.TRUSTED) }
                }
                Page.FUNCTIONS -> FunctionsPage(a, go)
                Page.BGMODE -> BgModePage(a)
                Page.BGWAKE -> BgWakePage(a)
                Page.TRUSTED -> TrustedPage(a)
                Page.HELP, Page.ABOUT -> Unit
                Page.UPDATE -> UpdatePage(a.state)
                Page.VOICE -> VoicePage(a, go)
                Page.STT_WHERE -> SttWherePage(a, go)
                Page.STT_MODEL -> SttModelPage(a)
                Page.STT_LANG -> SttLangPage(a)
                Page.STT_SERVER -> androidx.compose.runtime.CompositionLocalProvider(LocalOk provides ok) { SttServerPage(a, pop) }
                Page.GENANIM -> {
                    val b by a.prefs.behaviour.collectAsStateLocal()
                    com.jotapeveloper.piremote.data.Motion.entries.forEach { m ->
                        ChoiceRow(m.label, b.motion == m) { if (b.motion != m) a.prefs.setBehaviour(b.copy(motion = m)) }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun title(p: Page, s: BridgeState): String = when (p) {
    Page.ROOT -> stringResource(R.string.set_menu).replaceFirstChar { it.titlecase() }
    Page.APPEARANCE -> stringResource(R.string.set_appearance)
    Page.LANGUAGE -> stringResource(R.string.set_language)
    Page.PREMOTE -> stringResource(R.string.set_pi_remote_settings).replaceFirstChar { it.titlecase() }
    Page.FUNCTIONS -> stringResource(R.string.set_functions)
    Page.BGMODE -> stringResource(R.string.bg_tasks)
    Page.BGWAKE -> stringResource(R.string.set_bg_wake)
    Page.TRUSTED -> stringResource(R.string.set_trusted_paths)
    Page.HELP -> stringResource(R.string.set_help)
    Page.ABOUT -> stringResource(R.string.set_about)
    Page.VOICE -> stringResource(R.string.vo_voice)
    Page.GENANIM -> stringResource(R.string.mo_gen_anim)
    Page.STT_WHERE -> stringResource(R.string.stt_where)
    Page.STT_MODEL -> stringResource(R.string.stt_model)
    Page.STT_LANG -> stringResource(R.string.stt_lang)
    Page.STT_SERVER -> stringResource(R.string.stt_server)
    Page.UPDATE -> "pi remote v" + (s.raw.obj("update")?.str("version") ?: "")
}

// --- building blocks (web: pickBtn, .fcard)

/** The sheet of the menu: as tall as its page, 78 % at most; the store always 78 % (web: .sheet .card, .fullh). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun MenuSheet(state: androidx.compose.material3.SheetState, onDismiss: () -> Unit, tall: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val c = Pi.colors
    val h = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp * 0.78f
    androidx.compose.material3.ModalBottomSheet(
        onDismiss, sheetState = state, properties = SheetProps,
        containerColor = c.surface, scrimColor = Color.Transparent, shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 8.dp).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(c.rule)) },
    ) {
        SlowClose(state)
        Column(Modifier.fillMaxWidth().sheetVeil(state).pillOnly().then(if (tall) Modifier.height(h) else Modifier.heightIn(max = h))
            .navigationBarsPadding().imePadding()) { content() }
    }
}

/** A menu card (web: .pick): raised, hairline, rounded; [end] is a trailing icon in place of the chevron. */
@Composable
internal fun PickRow(
    icon: Int?, label: String, value: String? = null, chevron: Boolean = false, hint: String? = null,
    tint: Color? = null, check: Boolean = false, end: Int? = null, down: Boolean = false, iconTint: Color? = null,
    mono: Boolean = false, onClick: () -> Unit,
) {
    val c = Pi.colors
    val shape = RoundedCornerShape(12.dp)
    Row(Modifier.padding(bottom = 7.dp).fillMaxWidth().heightIn(min = 50.dp).tapCard(shape, c.raise, label, onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(22.dp), tint = iconTint ?: tint ?: c.ink)
        else if (check) Box(Modifier.width(22.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MarqueeText(label, Modifier.weight(1f, fill = false), if (mono) MonoData.copy(fontSize = 14.sp) else androidx.compose.material3.LocalTextStyle.current.copy(fontSize = 14.sp), tint ?: c.ink)
                value?.let { Text("  $it", fontSize = 14.sp, color = c.faint, maxLines = 1) }
            }
            hint?.let { MarqueeText(it, Modifier.padding(top = 3.dp), MonoData.copy(fontSize = 12.sp, lineHeight = 17.sp), c.faint) }
        }
        if (down) DownDot()
        if (end != null) Icon(painterResource(end), null, Modifier.size(18.dp), tint = c.faint)
        else if (chevron) Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(18.dp), tint = c.faint)
    }
}

/** A row with a check in front when it's the current choice (web: ttsRow, language). */
@Composable
internal fun ChoiceRow(label: String, on: Boolean, down: Boolean = false, onClick: () -> Unit) {
    val c = Pi.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).tapCard(RoundedCornerShape(10.dp), Color.Transparent, label, border = false, onClick = onClick)
        .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        // the check moves to the new choice with a pop
        Box(Modifier.size(22.dp)) {
            androidx.compose.animation.AnimatedVisibility(on, enter = fadeIn(tween(180)) + scaleIn(tween(220, easing = Glide), 0.6f),
                exit = fadeOut(tween(140)) + scaleOut(tween(140), 0.6f)) {
                Icon(painterResource(R.drawable.ic_check), null, Modifier.size(22.dp), tint = c.amber)
            }
        }
        Text(label, Modifier.weight(1f), fontSize = 14.sp, color = c.ink)
        if (down) DownDot()
    }
}

/** A provider that does not answer: a still coral dot (web: .hdot, never pulses). */
@Composable
internal fun DownDot() {
    val label = stringResource(R.string.model_down_a)
    Box(Modifier.padding(start = 10.dp).size(8.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Pi.colors.coral)
        .semantics { contentDescription = label })
}

/** Picking a model whose provider does not answer asks first (web: modelGuard). */
internal fun SettingsAccess.modelGuard(provider: String?, name: String, go: () -> Unit) {
    if (!state.providerDown(provider)) return go()
    confirm(Confirm(strings(R.string.model_down_q), strings(R.string.model_down_b).format(name), strings(R.string.model_down_ok), onOk = go))
}

@Composable
internal fun SwitchCard(label: String, on: Boolean, sub: String? = null, tag: String? = null, enabled: Boolean = true, onToggle: (Boolean) -> Unit) {
    val c = Pi.colors
    val shape = RoundedCornerShape(12.dp)
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).tapCard(shape, c.raise, label) { if (enabled) onToggle(!on) }
        .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = if (enabled) c.ink else c.faint)
                tag?.let { Text("  $it", fontSize = 13.sp, color = c.faint) }
            }
            sub?.let { Text(it, fontSize = 12.sp, color = c.faint) }
        }
        Switch(on, { if (enabled) onToggle(it) }, enabled = enabled, colors = SwitchDefaults.colors(
            checkedThumbColor = c.onAmber, checkedTrackColor = c.amber, uncheckedThumbColor = c.dim, uncheckedTrackColor = c.panel,
            uncheckedBorderColor = c.rule))
    }
}

@Composable
internal fun Divider() {
    Box(Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 18.dp).height(1.dp).background(Pi.colors.rule))
}

// --- pages

@Composable
private fun ColumnScope.RootPage(a: SettingsAccess, go: (Page) -> Unit, goAgent: (AgentPage) -> Unit, close: () -> Unit) {
    val c = Pi.colors
    val ctx = LocalContext.current
    PickRow(R.drawable.ic_palette, stringResource(R.string.set_appearance), chevron = true) { go(Page.APPEARANCE) }
    PickRow(R.drawable.ic_lang, stringResource(R.string.set_language), chevron = true) { go(Page.LANGUAGE) }
    PickRow(R.drawable.pi_cube_mask, stringResource(R.string.set_pi_remote_settings), chevron = true) { go(Page.PREMOTE) }
    PickRow(R.drawable.pi_agent_mask, stringResource(R.string.set_pi_agent_settings), chevron = true) { goAgent(AgentPage.Home) }
    Divider()
    // a new version: the card stays while there is one (to read the notes again)
    if (a.state.raw.obj("update") != null)
        PickRow(R.drawable.ic_info, stringResource(R.string.set_new_version), hint = stringResource(R.string.set_see_notes), chevron = true,
            tint = c.amber) { go(Page.UPDATE) }
    PickRow(R.drawable.ic_help, stringResource(R.string.set_help)) { go(Page.HELP) }
    PickRow(R.drawable.ic_info, stringResource(R.string.set_about)) { go(Page.ABOUT) }
    PickRow(R.drawable.ic_donate, stringResource(R.string.set_donate), end = R.drawable.ic_external) {
        close(); runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PAYPAL))) }
    }
    Divider()
    PickRow(R.drawable.ic_logout, stringResource(R.string.log_out), tint = c.coral) { close(); a.logOut() }
}

@Composable
private fun ColumnScope.AppearancePage(prefs: Prefs) {
    val c = Pi.colors
    val look by prefs.look.collectAsStateLocal()
    var theme by remember { mutableStateOf(false) }
    PickRow(R.drawable.ic_palette, stringResource(R.string.set_theme), value = familyName(look.family), chevron = true) { theme = true }
    if (theme) ThemeDialog(prefs) { theme = false }
    // reading font: the short name, five don't fit with the long ones
    Card(stringResource(R.string.set_font)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (f in listOf(ReadingFont.JAKARTA, ReadingFont.INTER, ReadingFont.SYSTEM, ReadingFont.SOURCE_SERIF, ReadingFont.PLEX_MONO)) {
                val on = f == look.font
                val shape = RoundedCornerShape(10.dp)
                Column(Modifier.weight(1f).clip(shape).background(if (on) c.amber else c.panel).border(1.dp, if (on) c.amber else c.rule, shape)
                    .pressable { prefs.setLook(look.copy(font = f)) }.padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Aa", fontFamily = f.family, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = if (on) c.onAmber else c.ink)
                    Text(when (f) {
                        ReadingFont.JAKARTA -> "Jakarta"; ReadingFont.INTER -> "Inter"; ReadingFont.SOURCE_SERIF -> "Serif"
                        ReadingFont.PLEX_MONO -> "Plex Mono"; ReadingFont.SYSTEM -> stringResource(R.string.set_font_system)
                    }, fontSize = 11.sp, color = if (on) c.onAmber else c.dim, maxLines = 1)  // 5 cards in a row: "Plex Mono" must fit
                }
            }
        }
    }
    Card(stringResource(R.string.set_font_size)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("A", fontSize = 12.sp, color = c.dim)
            Slider(look.chatSp.toFloat(), { prefs.setLook(look.copy(chatSp = Math.round(it))) }, Modifier.weight(1f),
                valueRange = Prefs.SIZES.first().toFloat()..Prefs.SIZES.last().toFloat(), steps = Prefs.SIZES.size - 2,
                colors = SliderDefaults.colors(thumbColor = c.amber, activeTrackColor = c.amber, inactiveTrackColor = c.rule,
                    activeTickColor = c.onAmber, inactiveTickColor = c.dim))
            Text("A", fontSize = 20.sp, color = c.dim)
        }
    }
}

@Composable
internal fun Card(label: String, content: @Composable ColumnScope.() -> Unit) {
    val c = Pi.colors
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(shape).background(c.raise).border(1.dp, c.rule, shape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = c.dim)
        content()
    }
}

private fun familyName(f: ThemeFamily) = when (f) {
    ThemeFamily.PI -> "pi remote"; ThemeFamily.KLAUDE -> "Klaude"; ThemeFamily.JIPITI -> "Jipiti"; ThemeFamily.GEMMA -> "Gemma"
}

/** Family and mode, previewed live; cancel puts the old ones back (web: themeModal). */
@Composable
private fun ThemeDialog(prefs: Prefs, onDismiss: () -> Unit) {
    val c = Pi.colors
    val before = remember { prefs.look.value }
    val look by prefs.look.collectAsStateLocal()
    val sysDark = androidx.compose.foundation.isSystemInDarkTheme()
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { prefs.setLook(before); onDismiss() }, containerColor = c.surface,
        title = { Text(stringResource(R.string.set_theme), color = c.ink, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ThemeFamily.entries.forEach { f ->
                    val on = f == look.family
                    val shape = RoundedCornerShape(10.dp)
                    Row(Modifier.fillMaxWidth().clip(shape).background(if (on) c.raise else Color.Transparent)
                        .border(1.dp, if (on) c.amber else Color.Transparent, shape)
                        .pressable { prefs.setLook(look.copy(family = f)) }.padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(painterResource(R.drawable.ic_palette), null, Modifier.size(20.dp), tint = if (on) c.amber else c.dim)
                        Text(familyName(f), fontSize = 14.sp, color = c.ink)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.set_auto).replaceFirstChar { it.titlecase() }, Modifier.weight(1f), fontSize = 14.sp, color = c.ink)
                    Switch(look.mode == ThemeMode.AUTO, { auto ->
                        prefs.setLook(look.copy(mode = if (auto) ThemeMode.AUTO else if (sysDark) ThemeMode.DARK else ThemeMode.LIGHT))
                    }, colors = SwitchDefaults.colors(checkedThumbColor = c.onAmber, checkedTrackColor = c.amber,
                        uncheckedThumbColor = c.dim, uncheckedTrackColor = c.panel, uncheckedBorderColor = c.rule))
                }
                val auto = look.mode == ThemeMode.AUTO
                val effDark = if (auto) sysDark else look.mode == ThemeMode.DARK
                val shape = RoundedCornerShape(10.dp)
                Row(Modifier.fillMaxWidth().padding(top = 6.dp).clip(shape).border(1.dp, c.rule, shape)) {
                    listOf(false to R.string.set_light, true to R.string.set_dark).forEach { (dark, label) ->
                        val on = dark == effDark
                        Box(Modifier.weight(1f).background(if (on) c.amber else c.raise).then(if (auto) Modifier else Modifier.pressable {
                            prefs.setLook(look.copy(mode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT))
                        }).padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                            Text(stringResource(label).replaceFirstChar { it.titlecase() }, fontSize = 13.sp,
                                color = (if (on) c.onAmber else c.ink).copy(alpha = if (auto) 0.5f else 1f))
                        }
                    }
                }
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onDismiss) { Text(stringResource(R.string.ok), color = c.amber, fontWeight = FontWeight.SemiBold) } },
        dismissButton = { androidx.compose.material3.TextButton({ prefs.setLook(before); onDismiss() }) { Text(stringResource(R.string.cancel), color = c.dim) } },
    )
}

@Composable
private fun LanguagePage() {
    val ctx = LocalContext.current
    val cur = Lang.chosen(ctx) ?: androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language
    Lang.ALL.forEach { l -> ChoiceRow(Lang.NAMES.getValue(l), l == cur) { if (l != cur) ctx.activity()?.let { Lang.set(it, l) } } }
}

@Composable
private fun FunctionsPage(a: SettingsAccess, go: (Page) -> Unit) {
    val b by a.prefs.behaviour.collectAsStateLocal()
    val s = a.state.raw
    val set: (Behaviour) -> Unit = a.prefs::setBehaviour
    val info: (Int, Int) -> Unit = { t, body -> a.confirm(Confirm(a.strings(t), a.strings(body), onOk = {})) }
    SwitchCard(stringResource(R.string.set_show_thinking), b.showThinking) { set(b.copy(showThinking = it)) }
    // without a provider URL there is no one to ask: the bridge says so
    val canSuggest = s["canSuggest"] !is JsonPrimitive || s.bool("canSuggest")
    SwitchCard(stringResource(R.string.set_suggest), b.suggest && canSuggest,
        sub = if (canSuggest) null else stringResource(R.string.set_suggest_no_model), enabled = canSuggest) {
        if (it) info(R.string.set_suggest, R.string.set_suggest_warn)
        set(b.copy(suggest = it))
    }
    SwitchCard(stringResource(R.string.set_stopsum), b.stopSummary) {
        if (it) info(R.string.set_stopsum, R.string.set_stopsum_warn)
        set(b.copy(stopSummary = it))
    }
    // kills processes: on only after Activate; off at once
    SwitchCard(stringResource(R.string.set_aggr_abort), b.aggressiveAbort) {
        if (!it) set(b.copy(aggressiveAbort = false))
        else a.confirm(Confirm(a.strings(R.string.set_aggr_abort), a.strings(R.string.set_aggr_abort_warn), a.strings(R.string.set_activate),
            onOk = { set(a.prefs.behaviour.value.copy(aggressiveAbort = true)) }))
    }
    // the bridge keeps these and pi starts with them: both ways go through the restart dialog
    SwitchCard(stringResource(R.string.set_ask_user), s.bool("askUser")) { on ->
        a.confirmRestart(a.strings(R.string.set_ask_user), a.strings(if (on) R.string.set_ask_user_warn else R.string.set_apply_restart),
            a.strings(if (on) R.string.set_activate else R.string.set_confirm)) { a.send(msg("ask_user_set", "on" to on)) }
    }
    SwitchCard(stringResource(R.string.set_send_file), s.bool("sendFile")) { on ->
        a.confirmRestart(a.strings(R.string.set_send_file), a.strings(if (on) R.string.set_send_file_warn else R.string.set_apply_restart),
            a.strings(if (on) R.string.set_activate else R.string.set_confirm)) { a.send(msg("send_file_set", "on" to on)) }
    }
    SwitchCard(stringResource(R.string.set_visuals), s.bool("visuals")) { on ->
        a.confirmRestart(a.strings(R.string.set_visuals), a.strings(if (on) R.string.set_visuals_warn else R.string.set_apply_restart),
            a.strings(if (on) R.string.set_activate else R.string.set_confirm)) { a.send(msg("visuals_set", "on" to on)) }
    }
    // scheduled tasks: no restart (the clock is the bridge's); on asks first, off at once
    SwitchCard(stringResource(R.string.sched_feature), s.bool("schedOn")) { on ->
        val set = { a.send(msg("sched_set", "on" to on)); Unit }
        if (!on) set()
        else a.confirm(Confirm(a.strings(R.string.sched_feature), a.strings(R.string.sched_warn), a.strings(R.string.set_activate), onOk = set))
    }
    PickRow(null, stringResource(R.string.bg_tasks), value = stringResource(bgModeLabel(bgMode(a.state))), chevron = true) { go(Page.BGMODE) }
    val wake = s.long("bgWakeMax")
    PickRow(null, stringResource(R.string.set_bg_wake), value = if (wake == 0L) stringResource(R.string.set_bg_wake_none) else (wake ?: 5).toString(),
        chevron = true) { go(Page.BGWAKE) }
    SwitchCard(stringResource(R.string.set_notify), b.notify) { set(b.copy(notify = it)) }
    PickRow(null, stringResource(R.string.mo_gen_anim), value = b.motion.label, chevron = true) { go(Page.GENANIM) }
    val v by a.prefs.voice.collectAsStateLocal()
    PickRow(null, stringResource(R.string.vo_voice), chevron = true,
        value = stringResource(if (v.on && s.obj("tts")?.bool("ready") == true) R.string.vo_tts_on_v else R.string.vo_tts_off_v)) { go(Page.VOICE) }
    SwitchCard(stringResource(R.string.set_autoname), b.autoName, tag = stringResource(R.string.set_experimental)) {
        if (it) info(R.string.set_autoname, R.string.set_autoname_warn)
        set(b.copy(autoName = it))
    }
}

/** Read aloud: the switch installs the model the first time, with its bar (web: voice). */
@Composable
private fun VoicePage(a: SettingsAccess, go: (Page) -> Unit) {
    val c = Pi.colors
    val v by a.prefs.voice.collectAsStateLocal()
    val want by (a.voice?.want ?: kotlinx.coroutines.flow.MutableStateFlow(false)).collectAsStateLocal()
    val tts = a.state.raw.obj("tts")
    val ready = tts?.bool("ready") == true
    val phase = tts?.str("phase")
    val busy = phase != null && phase != "done" && phase != "error"
    val setV: (com.jotapeveloper.piremote.data.VoicePrefs) -> Unit = { a.prefs.setVoice(it); a.voice?.stop() }
    Column(Modifier.fillMaxWidth()) {
        SwitchCard(stringResource(R.string.vo_tts_read), (v.on && ready) || want || busy) { on ->
            when {
                busy -> Unit                              // already downloading
                !on -> setV(v.copy(on = false))
                ready -> a.prefs.setVoice(v.copy(on = true))
                else -> a.confirm(Confirm(a.strings(R.string.vo_tts_dl_t), a.strings(R.string.vo_tts_dl_b), a.strings(R.string.vo_download),
                    onOk = { a.voice?.askInstall(a.send) }))
            }
        }
        if (busy) {
            val done = tts?.long("done") ?: 0
            val total = tts?.long("total") ?: 0
            androidx.compose.material3.LinearProgressIndicator(
                progress = { if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 8.dp).height(3.dp).clip(RoundedCornerShape(2.dp)),
                color = c.amber, trackColor = c.rule, drawStopIndicator = {})
        }
        Head(stringResource(R.string.vo_tts_kind))
        ChoiceRow(stringResource(R.string.vo_tts_female), !v.male) { if (v.male) setV(v.copy(male = false)) }
        ChoiceRow(stringResource(R.string.vo_tts_male), v.male) { if (!v.male) setV(v.copy(male = true)) }
        Head(stringResource(R.string.vo_tts_speed))
        com.jotapeveloper.piremote.logic.TTS_SPEEDS.forEach { x ->
            val label = (if (x == x.toInt().toFloat()) x.toInt().toString() else x.toString()) + "×"
            ChoiceRow(label, v.speed == x) { if (v.speed != x) setV(v.copy(speed = x)) }
        }
        androidx.compose.foundation.layout.Spacer(Modifier.height(14.dp))
        DictationSection(a, go)
    }
}

private fun bgMode(s: BridgeState) = when {
    !s.raw.bool("bgTasks") -> "off"
    s.raw.bool("bgWatch") -> "advanced"
    else -> "basic"
}

private fun bgModeLabel(m: String) = when (m) {
    "off" -> R.string.set_bg_mode_off; "basic" -> R.string.set_bg_mode_basic; else -> R.string.set_bg_mode_adv
}

/** Off, basic (bg_run and friends) or advanced (also bg_watch); switching on looks at the permissions first. */
@Composable
private fun BgModePage(a: SettingsAccess) {
    val cur = bgMode(a.state)
    val scope = rememberCoroutineScope()
    listOf("off", "basic", "advanced").forEach { m ->
        ChoiceRow(stringResource(bgModeLabel(m)), m == cur) {
            if (m == cur) return@ChoiceRow
            val apply = { a.send(msg("bg_mode_set", "mode" to m)); Unit }
            if (m != "off" && (cur == "off" || m == "advanced")) scope.launch {
                val d = runCatching { a.request("bg_perm_status", emptyMap()) }.getOrNull() ?: return@launch
                val perm = when {
                    d.bool("installed") && d.bool("covered") -> a.strings(R.string.set_bg_perm_covered)
                    d.bool("installed") && d.bool("editable") -> a.strings(R.string.set_bg_perm_offer)
                    d.bool("installed") -> a.strings(R.string.set_bg_perm_manual)
                    else -> a.strings(R.string.set_bg_perm_none)
                }
                val warn = listOfNotNull(
                    a.strings(R.string.set_bg_tasks_warn).takeIf { cur == "off" },
                    a.strings(R.string.set_bg_watch_warn).takeIf { m == "advanced" },
                    a.strings(R.string.set_apply_restart).takeIf { cur != "off" },
                    perm,
                ).joinToString("\n\n")
                val offer = d.bool("installed") && !d.bool("covered") && d.bool("editable")
                a.confirm(Confirm(a.strings(R.string.bg_tasks), warn, a.strings(R.string.set_activate), onOk = apply,
                    extra = a.strings(R.string.set_restart_now) to { if (!offer) apply(); a.restartNow() },
                    check = if (offer) a.strings(R.string.set_bg_perm_add) else null,
                    onChecked = if (offer) { ticked -> if (ticked) a.send(msg("bg_perm_add")); apply() } else null))
            } else a.confirmRestart(a.strings(R.string.bg_tasks), a.strings(R.string.set_apply_restart), a.strings(R.string.set_confirm), apply)
        }
    }
}

@Composable
private fun BgWakePage(a: SettingsAccess) {
    val cur = a.state.raw.long("bgWakeMax") ?: 5
    listOf(5L, 10L, 20L, 0L).forEach { n ->
        ChoiceRow(if (n == 0L) stringResource(R.string.set_bg_wake_none) else "$n", n == cur) { a.send(msg("bg_wake_set", "n" to n)) }
    }
}

/** The bridge's folder whitelist: add through the folder picker, remove the ones that aren't fixed. */
@Composable
private fun TrustedPage(a: SettingsAccess) {
    val c = Pi.colors
    var dirs by remember { mutableStateOf<List<JsonObject>?>(null) }
    var gen by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(gen) {
        runCatching { a.request("whitelist_get", emptyMap()) }.getOrNull()?.let { d -> dirs = d.arr("dirs").orEmpty().mapNotNull { it as? JsonObject } }
    }
    Text(stringResource(R.string.set_whitelist).uppercase(), Modifier.padding(start = 6.dp, top = 4.dp, bottom = 6.dp),
        style = MonoData.copy(fontSize = 12.sp, letterSpacing = 1.sp), fontWeight = FontWeight.Bold, color = c.faint)
    PickRow(R.drawable.ic_add, stringResource(R.string.set_add_dir)) {
        a.pickFolder { path -> scope.launch { runCatching { a.request("whitelist_add", mapOf("path" to path)) }; gen++ } }
    }
    val home = a.state.home
    dirs?.forEach { d ->
        val path = d.str("path").orEmpty()
        val fixed = d.bool("fixed")
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Paths.tilde(path, home), Modifier.weight(1f), style = MonoData.copy(fontSize = 13.sp), color = if (fixed) c.faint else c.ink)
            if (!fixed) Box(Modifier.clip(CircleShape).pressable(stringResource(R.string.set_remove_dir)) {
                scope.launch { runCatching { a.request("whitelist_remove", mapOf("path" to path)) }; gen++ }
            }.padding(10.dp)) {
                Icon(painterResource(R.drawable.ic_remove), null, Modifier.size(20.dp), tint = c.dim)
            }
        }
    }
}

// the web's .mbody: dt mono 12 amber, dd 13/1.55 dim, p 9 apart, b in ink
@Composable
private fun Dt(s: String, first: Boolean = false) = Text(s, Modifier.padding(top = if (first) 0.dp else 11.dp),
    style = MonoData.copy(fontSize = 14.sp, lineHeight = 20.sp), fontWeight = FontWeight.SemiBold, color = Pi.colors.amber)

@Composable
private fun Dd(s: String) = Text(s, Modifier.padding(top = 1.dp), fontSize = 14.sp, lineHeight = 21.sp, color = Pi.colors.dim)

@Composable
private fun HelpPage(s: BridgeState) {
    val lang = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language
    COMMANDS.filter { it.shown(s) }.forEachIndexed { i, cmd ->
        Dt("/" + cmd.n + (cmd.argName(lang)?.let { " <$it>" } ?: ""), i == 0)
        Dd(cmd.hint(lang))
    }
}

@Composable
private fun AboutPage(s: BridgeState) {
    val c = Pi.colors
    val p: @Composable (String, Color, FontWeight) -> Unit = { t, col, w ->
        Text(t, Modifier.padding(bottom = 9.dp), fontSize = 14.sp, lineHeight = 21.sp, color = col, fontWeight = w)
    }
    p("pi remote Android", c.ink, FontWeight.Bold)
    p("Jotapeveloper 2026 · MIT", c.dim, FontWeight.Normal)
    p("v${BuildConfig.VERSION_NAME} · " + stringResource(R.string.app_name) + " v${s.raw.str("version") ?: "?"}", c.faint, FontWeight.Normal)
    val off = s.raw.bool("readOnly")
    val access = when {
        off -> stringResource(R.string.set_access_off)
        s.raw.bool("tokenMade") -> stringResource(R.string.set_token_run)
        else -> stringResource(R.string.set_token_set)
    }
    val label = stringResource(R.string.set_access)
    Text(androidx.compose.ui.text.buildAnnotatedString {
        withStyle(androidx.compose.ui.text.SpanStyle(color = c.ink, fontWeight = FontWeight.Bold)) { append("$label: ") }
        withStyle(androidx.compose.ui.text.SpanStyle(color = if (off) c.coral else c.dim)) { append(access) }
    }, Modifier.padding(top = 3.dp, bottom = 9.dp), fontSize = 14.sp, lineHeight = 21.sp)
    Text(stringResource(R.string.set_third_party), Modifier.padding(top = 5.dp, bottom = 9.dp), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = c.ink)
    listOf(
        "Jetpack Compose, AndroidX, Media3" to "Apache License 2.0", "OkHttp" to "Apache License 2.0", "Coil" to "Apache License 2.0",
        "kotlinx.serialization, coroutines" to "Apache License 2.0", "ZXing" to "Apache License 2.0", "Material Icons" to "Apache License 2.0",
        "Simple Icons" to "CC0 1.0",
        "IBM Plex Mono" to "SIL Open Font License 1.1", "Plus Jakarta Sans" to "SIL Open Font License 1.1",
        "Inter" to "SIL Open Font License 1.1", "Source Serif 4" to "SIL Open Font License 1.1",
    ).forEachIndexed { i, (n, l) -> Dt(n, i == 0); Dd(l) }
}

/** The release notes and how to update the bridge (web: updateNotes). */
@Composable
private fun UpdatePage(s: BridgeState) {
    val c = Pi.colors
    val ctx = LocalContext.current
    val u = s.raw.obj("update") ?: return
    Column(Modifier.padding(horizontal = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        u.str("name")?.let { Text(it, fontSize = 13.sp, color = c.dim) }
        MarkdownBlocks(remember(u) { Markdown.parse(u.str("notes").orEmpty()) })
        Text(stringResource(R.string.set_how_update), Modifier.padding(top = 8.dp), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
        Text(stringResource(R.string.set_upd_hint), fontSize = 13.sp, color = c.dim)
        val shape = RoundedCornerShape(8.dp)
        Text("git pull\npip install -r requirements.txt", Modifier.fillMaxWidth().clip(shape).background(c.panel).border(1.dp, c.rule, shape).padding(12.dp),
            style = MonoData.copy(fontSize = 13.sp, lineHeight = 19.sp), color = c.ink)
        Text(stringResource(R.string.set_upd_restart), fontSize = 13.sp, color = c.dim)
        u.str("url")?.let { url ->
            PickRow(R.drawable.ic_external, stringResource(R.string.set_view_github)) {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            }
        }
    }
}

@Composable
internal fun <T> kotlinx.coroutines.flow.StateFlow<T>.collectAsStateLocal() = collectAsState()
