package com.jotapeveloper.piremote.ui.settings

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.em
import androidx.compose.animation.animateColorAsState
import com.jotapeveloper.piremote.ui.common.PiLoader
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.protocol.arr
import com.jotapeveloper.piremote.protocol.bool
import com.jotapeveloper.piremote.protocol.long
import com.jotapeveloper.piremote.protocol.obj
import com.jotapeveloper.piremote.protocol.str
import com.jotapeveloper.piremote.ui.chat.pressable
import com.jotapeveloper.piremote.ui.theme.MonoData
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The pi.dev catalog as last seen; it outlives a visit to a README. */
class StoreModel {
    var q by mutableStateOf("")
    var type by mutableStateOf("")            // "", extension, skill, prompt, installed
    var sort by mutableStateOf("downloads")   // downloads, created, name
    var rows by mutableStateOf<List<JsonObject>>(emptyList())
    var page = 0
    var more by mutableStateOf(false)
    /** A first page on its way: the centred loader. */
    var pending by mutableStateOf(false)
    /** The next page on its way: the loader at the foot. */
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var seq = 0
    /** What the rows answer: (q, type, sort). */
    var loadedFor: Triple<String, String, String>? = null
    val installedNow = mutableStateMapOf<String, Boolean>()

    fun fields(page: Int) = mapOf("q" to q, "ptype" to (if (type == "installed") "" else type), "inst" to (type == "installed"),
        "sort" to sort, "page" to page, "seq" to seq)
}

/**
 * Asks for a page. The bridge searches in threads and answers by name, so
 * an old reply can land on this waiter: its seq says so, and it asks again.
 */
private suspend fun StoreModel.fetch(a: SettingsAccess, page: Int): JsonObject? {
    repeat(3) {
        val d = runCatching { a.requestLong("store_search", fields(page)) }.getOrElse { return null }
        if ((d["seq"] as? JsonPrimitive)?.content?.toIntOrNull() == seq || d.str("error") != null) return d
    }
    return null
}

private fun StoreModel.take(d: JsonObject) {
    d.str("error")?.let { error = it; more = false; return }
    error = null
    val p = d.long("page")?.toInt() ?: 1
    rows = (if (p == 1) emptyList() else rows) + d.objs("packages")
    page = p
    more = d.bool("hasMore")
}

@Composable
internal fun StorePage(a: SettingsAccess, m: StoreModel, go: (AgentPage) -> Unit) {
    val c = Pi.colors
    var open by remember { mutableStateOf<JsonObject?>(null) }
    // search, chip or order: a new first page. Typing waits a second, like the web
    val key = Triple(m.q, m.type, m.sort)
    val noReply = stringResource(R.string.link_lost_body)
    LaunchedEffect(key) {
        if (m.loadedFor == key && (m.rows.isNotEmpty() || m.error != null)) return@LaunchedEffect
        m.pending = true
        if (m.loadedFor != null && m.loadedFor!!.first != key.first) delay(1000)
        m.seq++
        m.busy = false
        val d = m.fetch(a, 1)
        m.pending = false
        // no answer (link down, timeout): say so, not "no match"; the next visit asks again
        if (d != null) { m.take(d); m.loadedFor = key } else { m.rows = emptyList(); m.more = false; m.error = noReply; m.loadedFor = null }
    }
    // the next page when the sheet nears its foot
    val sheet = LocalSheetScroll.current
    LaunchedEffect(sheet) {
        sheet ?: return@LaunchedEffect
        snapshotFlow { sheet.maxValue > 0 && sheet.value >= sheet.maxValue - 400 }.distinctUntilChanged().filter { it }.collect {
            if (m.busy || m.pending || !m.more) return@collect
            m.busy = true
            val d = m.fetch(a, m.page + 1)
            m.busy = false
            d?.let(m::take)
        }
    }

    SearchBox(m.q) { m.q = it }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("" to R.string.rs_all_types, "extension" to R.string.rs_type_ext, "skill" to R.string.rs_type_skill,
                "prompt" to R.string.rs_type_prompt, "installed" to R.string.rs_store_installed).forEach { (v, label) ->
                Chip(stringResource(label), m.type == v) { m.type = v }
            }
        }
        var menu by remember { mutableStateOf(false) }
        Box {
            Box(Modifier.padding(start = 6.dp).clip(CircleShape).pressable(stringResource(R.string.rs_sort_name)) { menu = true }.padding(8.dp)) {
                Icon(painterResource(R.drawable.ic_filter_list), null, Modifier.size(20.dp), tint = c.dim)
            }
            DropdownMenu(menu, { menu = false }, containerColor = c.surface) {
                listOf("downloads" to R.string.rs_sort_downloads, "created" to R.string.rs_sort_recent, "name" to R.string.rs_sort_name)
                    .forEach { (v, label) ->
                        DropdownMenuItem({ Text(stringResource(label), color = c.ink) }, { menu = false; m.sort = v },
                            leadingIcon = { Box(Modifier.size(20.dp)) { if (m.sort == v) Icon(painterResource(R.drawable.ic_check), null, tint = c.amber) } })
                    }
            }
        }
    }
    when {
        m.pending && m.rows.isEmpty() -> Spin(Modifier.fillMaxWidth().padding(vertical = 60.dp))
        m.error != null && m.rows.isEmpty() -> Warn(m.error!!)
        m.rows.isEmpty() -> Help(stringResource(R.string.rs_store_no_results))
        else -> Column(Modifier.alpha(if (m.pending) 0.35f else 1f)) {
            m.rows.forEach { p ->
                val name = p.str("name").orEmpty()
                val installed = m.installedNow[name] ?: p.bool("installed")
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).pressable(name) { open = p }.padding(horizontal = 6.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        p.str("desc")?.takeIf { it.isNotEmpty() }?.let {
                            Text(it, fontSize = 13.sp, lineHeight = 18.sp, color = c.dim, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Text(listOfNotNull(p.str("author"), p.str("downloads")).filter { it.isNotEmpty() }.joinToString(" · "),
                            fontSize = 12.sp, color = c.faint, maxLines = 1)
                    }
                    if (installed) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(20.dp), tint = c.mint)
                }
            }
            if (m.busy) Spin(Modifier.fillMaxWidth().padding(vertical = 16.dp))
        }
    }
    open?.let { p ->
        val name = p.str("name").orEmpty()
        PkgDialog(a, name, m.installedNow[name] ?: p.bool("installed"),
            onReadme = { d -> open = null; go(AgentPage.Readme(d)) },
            onChanged = { now -> m.installedNow[name] = now }) { open = null }
    }
}

@Composable
private fun Spin(modifier: Modifier) = Box(modifier, contentAlignment = Alignment.Center) { PiLoader(cell = 7f) }

@Composable
private fun SearchBox(value: String, onChange: (String) -> Unit) {
    val c = Pi.colors
    val focus = LocalFocusManager.current
    val shape = RoundedCornerShape(12.dp)
    Row(Modifier.fillMaxWidth().clip(shape).background(c.raise).border(1.dp, c.rule, shape).padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_search), null, Modifier.size(18.dp), tint = c.faint)
        // the search runs while typing: Enter only puts the keyboard away
        BasicTextField(value, onChange, Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 12.dp), singleLine = true,
            textStyle = androidx.compose.material3.LocalTextStyle.current.copy(fontSize = 14.sp, color = c.ink), cursorBrush = SolidColor(c.amber),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions { focus.clearFocus() },
            decorationBox = { inner -> Box { if (value.isEmpty()) Text(stringResource(R.string.rs_store_search_hint), fontSize = 14.sp, color = c.faint); inner() } })
        AnimatedVisibility(value.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.clip(CircleShape).pressable(stringResource(R.string.cancel)) { onChange("") }.padding(8.dp)) {
                Icon(painterResource(R.drawable.ic_close), null, Modifier.size(18.dp), tint = c.dim)
            }
        }
    }
}

@Composable
private fun Chip(label: String, on: Boolean, onClick: () -> Unit) {
    val c = Pi.colors
    val shape = RoundedCornerShape(999.dp)
    // the amber tint glides in and out (web: .chip transition)
    val bg by animateColorAsState(if (on) c.amber else c.raise, tween(220), label = "bg")
    val edge by animateColorAsState(if (on) c.amber else c.rule, tween(220), label = "edge")
    val ink by animateColorAsState(if (on) c.onAmber else c.ink, tween(220), label = "ink")
    Text(label, Modifier.tapCard(shape, bg, label, border = false, onClick = onClick).border(1.dp, edge, shape)
        .padding(horizontal = 12.dp, vertical = 6.dp),
        fontSize = 13.sp, fontWeight = FontWeight.Medium, color = ink, maxLines = 1)
}

// --- the package dialog: details, then confirm with a 3 s wait, then the work

private sealed interface Step {
    data object Detail : Step
    data class Ask(val install: Boolean) : Step
    data class Busy(val install: Boolean) : Step
    data class Done(val text: String, val restart: Boolean) : Step
}

private val LINK_HOSTS = listOf("npmjs.com" to R.drawable.ic_brand_npm, "github.com" to R.drawable.ic_brand_github,
    "gitlab.com" to R.drawable.ic_brand_gitlab, "codeberg.org" to R.drawable.ic_brand_codeberg, "bitbucket.org" to R.drawable.ic_brand_bitbucket)

/** The logo of the site a link goes to, by its domain; the unknown get the globe. */
private fun linkIcon(kind: String, url: String): Int {
    val host = runCatching { android.net.Uri.parse(url).host?.lowercase() }.getOrNull().orEmpty()
    return LINK_HOSTS.firstOrNull { (h) -> host == h || host.endsWith(".$h") }?.second
        ?: if (kind == "npm") R.drawable.ic_brand_npm else R.drawable.ic_public
}

@Composable
private fun PkgDialog(a: SettingsAccess, name: String, installed: Boolean, onReadme: (JsonObject) -> Unit, onChanged: (Boolean) -> Unit,
                      onDismiss: () -> Unit) {
    val c = Pi.colors
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JsonObject?>(null) }
    var step by remember { mutableStateOf<Step>(Step.Detail) }
    LaunchedEffect(name) {
        d = runCatching { a.requestLong("store_detail", mapOf("name" to name)) }.getOrElse { JsonObject(mapOf("error" to JsonPrimitive(it.message ?: "?"))) }
    }
    val inst = d?.bool("installed") ?: installed
    val busy = step is Step.Busy
    Dialog({ if (!busy) onDismiss() }) {
        val shape = RoundedCornerShape(18.dp)
        Column(Modifier.fillMaxWidth().heightIn(max = 640.dp).clip(shape).background(c.surface).border(1.dp, c.rule, shape).padding(20.dp)) {
            val title = when (val s = step) {
                Step.Detail -> R.string.rs_package_details
                is Step.Ask -> if (s.install) R.string.rs_install_title else R.string.rs_remove_title
                is Step.Busy -> if (s.install) R.string.rs_install_title else R.string.rs_remove_title
                is Step.Done -> if (inst) R.string.rs_install_title else R.string.rs_remove_title
            }
            Text(stringResource(title), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
            Spacer(Modifier.height(12.dp))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                when (val s = step) {
                    Step.Detail -> Detail(name, d, onReadme)
                    is Step.Ask -> Text(stringResource(if (s.install) R.string.rs_install_q else R.string.rs_pkg_remove_q, name),
                        fontSize = 14.sp, lineHeight = 20.sp, color = c.ink)
                    is Step.Busy -> Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Spin(Modifier.padding(vertical = 14.dp))
                        Text(stringResource(if (s.install) R.string.rs_installing else R.string.rs_removing), fontSize = 14.sp, color = c.dim)
                    }
                    is Step.Done -> Text(s.text, fontSize = 14.sp, lineHeight = 20.sp, color = c.ink)
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                when (val s = step) {
                    Step.Detail -> {
                        Btn(stringResource(R.string.cancel), false, onClick = onDismiss)
                        if (d != null && d?.str("error") == null)
                            Btn(stringResource(if (inst) R.string.rs_uninstall else R.string.rs_install), true) { step = Step.Ask(!inst) }
                    }
                    is Step.Ask -> {
                        // three seconds before it can be pressed (web: storeCountdown)
                        var n by remember(s) { mutableIntStateOf(3) }
                        LaunchedEffect(s) { while (n > 0) { delay(1000); n-- } }
                        val label = stringResource(if (s.install) R.string.rs_install else R.string.rs_uninstall)
                        Btn(stringResource(R.string.cancel), false, onClick = onDismiss)
                        Btn(if (n > 0) "$label ($n)" else label, true, enabled = n == 0) {
                            step = Step.Busy(s.install)
                            scope.launch {
                                val r = runCatching { a.requestLong(if (s.install) "store_install" else "store_remove", mapOf("name" to name)) }
                                    .getOrElse { JsonObject(mapOf("error" to JsonPrimitive(it.message ?: "?"))) }
                                if (step !is Step.Busy) return@launch          // cancelled
                                val err = r.str("error")
                                step = if (err != null) Step.Done(err, false) else {
                                    onChanged(s.install)
                                    val residue = r.arr("residue").orEmpty().mapNotNull { (it as? JsonPrimitive)?.content }
                                    val text = a.strings(if (s.install) R.string.rs_installed_msg else R.string.rs_removed_msg).format(name) +
                                        if (residue.isNotEmpty()) "\n\n" + a.strings(R.string.rs_residue_msg).format(residue.joinToString("; ")) else ""
                                    Step.Done(text, true)
                                }
                                d = d?.let { JsonObject(it + ("installed" to JsonPrimitive(s.install))) }
                            }
                        }
                    }
                    is Step.Busy -> Btn(stringResource(R.string.cancel), false) {
                        a.send(msg("store_cancel")); onDismiss()
                    }
                    is Step.Done -> {
                        // applies on restart: offered here as well
                        if (s.restart) Btn(stringResource(R.string.set_restart_now), false) { onDismiss(); a.restartNow() }
                        Btn(stringResource(R.string.ok), true, onClick = onDismiss)
                    }
                }
            }
        }
    }
}

@Composable
private fun Btn(text: String, primary: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val c = Pi.colors
    TextButton(onClick, enabled = enabled) {
        Text(text, color = if (!enabled) c.faint else if (primary) c.amber else c.dim, fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
private fun Detail(name: String, d: JsonObject?, onReadme: (JsonObject) -> Unit) {
    val c = Pi.colors
    Text(name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
    if (d == null) return Skeleton()
    d.str("error")?.let { return Warn(it) }
    d.str("desc")?.takeIf { it.isNotEmpty() }?.let { Text(it, Modifier.padding(top = 6.dp), fontSize = 14.sp, lineHeight = 20.sp, color = c.dim) }
    Row(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.coralWash).padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(painterResource(R.drawable.ic_warn), null, Modifier.size(18.dp), tint = c.coral)
        Text(stringResource(R.string.rs_security_note), fontSize = 12.sp, lineHeight = 17.sp, color = c.ink)
    }
    Code("pi install npm:$name")
    listOf("version" to R.string.rs_version, "published" to R.string.rs_published, "downloads" to R.string.rs_downloads,
        "author" to R.string.rs_author, "license" to R.string.rs_license, "types" to R.string.rs_types, "size" to R.string.rs_size,
        "dependencies" to R.string.rs_dependencies).forEach { (k, label) ->
        val v = d.str(k)?.takeIf { it.isNotEmpty() && it != "0" } ?: return@forEach
        Row(Modifier.padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(label), Modifier.width(110.dp), fontSize = 13.sp, color = c.faint)
            Text(v, fontSize = 13.sp, color = c.ink)
        }
    }
    d.str("manifest")?.let {
        Text(stringResource(R.string.rs_pi_manifest), Modifier.padding(top = 12.dp), fontSize = 12.sp, color = c.faint)
        Code(it)
    }
    d.obj("links")?.let { links ->
        val uri = LocalUriHandler.current
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            listOf("npm" to "npm", "repo" to stringResource(R.string.rs_repo), "home" to stringResource(R.string.rs_home)).forEach { (k, label) ->
                val url = links.str(k) ?: return@forEach
                Row(Modifier.clip(RoundedCornerShape(6.dp)).pressable(label) { uri.openUri(url) }.padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(painterResource(linkIcon(k, url)), null, Modifier.size(16.dp), tint = c.dim)
                    Text(label, fontSize = 13.sp, color = c.amber)
                }
            }
        }
    }
    if (!d.str("readme").isNullOrEmpty()) Box(Modifier.padding(top = 8.dp)) {
        PickRow(R.drawable.ic_read, stringResource(R.string.rs_readme), chevron = true) { onReadme(d) }
    }
}

@Composable
private fun Code(t: String) {
    val c = Pi.colors
    Text(t, Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(c.panel).padding(10.dp)
        .horizontalScroll(rememberScrollState()), style = MonoData.copy(fontSize = 12.sp, lineHeight = 17.sp), color = c.ink, softWrap = false)
}

/** Bars where the details will be, with a slow pulse. */
@Composable
private fun Skeleton() {
    val c = Pi.colors
    val pulse by rememberInfiniteTransition(label = "skel").animateFloat(0.35f, 0.75f,
        infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "a")
    @Composable fun bar(w: Float, h: Int, top: Int = 0) =
        Box(Modifier.padding(top = top.dp).fillMaxWidth(w).height(h.dp).clip(RoundedCornerShape(4.dp)).background(c.rule.copy(alpha = pulse)))
    bar(0.82f, 14, 8); bar(0.55f, 14, 6)
    bar(0.96f, 13, 18); bar(0.72f, 13, 8)
    bar(1f, 34, 18)
    repeat(6) { i ->
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.width(90.dp).height(13.dp).clip(RoundedCornerShape(4.dp)).background(c.rule.copy(alpha = pulse)))
            Box(Modifier.fillMaxWidth(if (i % 2 == 1) 0.45f else 1f).height(13.dp).clip(RoundedCornerShape(4.dp)).background(c.rule.copy(alpha = pulse)))
        }
    }
}

// --- README: pi.dev's HTML, drawn natively

private sealed interface MdBlock {
    data class Para(val html: String) : MdBlock
    data class Heading(val html: String) : MdBlock
    data class Item(val html: String, val depth: Int) : MdBlock
    data class Pre(val text: String) : MdBlock
    data class Imgs(val srcs: List<String>) : MdBlock
    data object Rule : MdBlock
}

private val ENTITY = Regex("&(#x[0-9a-fA-F]+|#\\d+|amp|lt|gt|quot|apos|nbsp);")

private fun unescape(s: String) = ENTITY.replace(s) { m ->
    when (val e = m.groupValues[1]) {
        "amp" -> "&"; "lt" -> "<"; "gt" -> ">"; "quot" -> "\""; "apos" -> "'"; "nbsp" -> " "
        else -> runCatching { String(Character.toChars(if (e[1] == 'x') e.substring(2).toInt(16) else e.substring(1).toInt())) }.getOrDefault(m.value)
    }
}

/**
 * Splits the README into the blocks the web lays out (.storemd): headings,
 * paragraphs, list items, code, pictures. Third-party HTML: no scripts or
 * frames; inline markup is left to the text drawer.
 */
private fun readmeBlocks(html: String): List<MdBlock> {
    val clean = html
        .replace(Regex("<\\s*(script|style|iframe|object|embed)[^>]*>[\\s\\S]*?<\\s*/\\s*\\1\\s*>", RegexOption.IGNORE_CASE), "")
        .replace(Regex("<\\s*(script|style|iframe|object|embed)[^>]*>", RegexOption.IGNORE_CASE), "")
        .replace(Regex("<!--[\\s\\S]*?-->"), "")
    val out = mutableListOf<MdBlock>()
    val buf = StringBuilder()
    var kind: (String) -> MdBlock = { MdBlock.Para(it) }
    var depth = 0
    fun flush() {
        val h = buf.toString().trim()
        buf.clear()
        if (h.replace(Regex("<[^>]+>"), "").replace("&nbsp;", " ").isNotBlank()) out += kind(h)
    }
    fun img(src: String) {
        // only absolute addresses: the rest would ask the bridge for paths of its own
        if (!Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(src)) return
        // badges side by side: pictures with nothing between share a row
        val last = out.lastOrNull()
        if (buf.toString().replace(Regex("<[^>]+>"), "").isBlank() && last is MdBlock.Imgs) out[out.lastIndex] = MdBlock.Imgs(last.srcs + unescape(src))
        else { flush(); out += MdBlock.Imgs(listOf(unescape(src))) }
    }
    val tok = Regex("<pre[^>]*>([\\s\\S]*?)</pre>|<(/?)([a-zA-Z][a-zA-Z0-9]*)\\b[^>]*>", RegexOption.IGNORE_CASE)
    var at = 0
    for (m in tok.findAll(clean)) {
        buf.append(clean, at, m.range.first)
        at = m.range.last + 1
        if (m.value.startsWith("<pre", ignoreCase = true)) {
            flush(); kind = { MdBlock.Para(it) }
            out += MdBlock.Pre(unescape(m.groupValues[1].replace(Regex("<[^>]+>"), "")).trimEnd())
            continue
        }
        val close = m.groupValues[2] == "/"
        when (val tag = m.groupValues[3].lowercase()) {
            "h1", "h2", "h3", "h4", "h5", "h6" -> { flush(); kind = if (close) { { MdBlock.Para(it) } } else { { MdBlock.Heading(it) } } }
            "ul", "ol" -> { flush(); depth = (depth + if (close) -1 else 1).coerceAtLeast(0); kind = { MdBlock.Para(it) } }
            "li" -> { flush(); val d = depth; kind = if (close) { { MdBlock.Para(it) } } else { { MdBlock.Item(it, (d - 1).coerceAtLeast(0)) } } }
            "p", "div", "blockquote", "table", "thead", "tbody", "details", "summary", "dl", "dt", "dd", "picture" -> flush()
            "tr" -> if (close) flush()
            "td", "th" -> if (close) buf.append("&nbsp;&nbsp;&nbsp;")
            "hr" -> { flush(); out += MdBlock.Rule }
            "img" -> Regex("\\bsrc\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE).find(m.value)?.let { img(it.groupValues[1]) }
            "source" -> {}
            "code" -> buf.append(if (close) "</tt>" else "<tt>")
            else -> buf.append(m.value)
        }
    }
    buf.append(clean, at, clean.length)
    flush()
    return out
}

/** Inline code as the web's: mono on a tinted ground. */
private fun AnnotatedString.codeTint(bg: Color, mono: androidx.compose.ui.text.font.FontFamily?): AnnotatedString {
    val code = spanStyles.filter { it.item.fontFamily == androidx.compose.ui.text.font.FontFamily.Monospace }
    if (code.isEmpty()) return this
    return AnnotatedString.Builder(this).apply {
        code.forEach { addStyle(SpanStyle(fontFamily = mono, background = bg, fontSize = 0.92.em), it.start, it.end) }
    }.toAnnotatedString()
}

@Composable
internal fun ReadmePage(a: SettingsAccess, pkg: JsonObject) {
    val c = Pi.colors
    // leaving: the bridge forgets the README's pictures
    DisposableEffect(Unit) { onDispose { a.send(msg("store_img_clear")) } }
    // from npm (pi.dev blocked) it comes as markdown: the chat's drawer, which escapes HTML (web: md())
    if (pkg.bool("readmeMd")) {
        val md = remember(pkg) { com.jotapeveloper.piremote.markdown.Markdown.parse(pkg.str("readme").orEmpty()) }
        com.jotapeveloper.piremote.ui.chat.MarkdownBlocks(md, Modifier.padding(horizontal = 6.dp))
        return
    }
    val blocks = remember(pkg) { readmeBlocks(pkg.str("readme").orEmpty()) }
    val links = TextLinkStyles(SpanStyle(color = c.amber))
    // web .storemd: 13/1.6 sans; headings 1.15em semibold, 14 above, 8 below; paragraphs 9 apart
    val body = androidx.compose.material3.LocalTextStyle.current.copy(fontSize = 13.sp, lineHeight = 1.6.em, color = c.ink)
    @Composable fun html(h: String) = remember(h, c) { AnnotatedString.fromHtml(h, links).trimmed().codeTint(c.surface, MonoData.fontFamily) }
    Column(Modifier.padding(horizontal = 6.dp)) {
        blocks.forEachIndexed { i, b ->
            when (b) {
                is MdBlock.Para -> Text(html(b.html), Modifier.padding(bottom = 9.dp), style = body)
                is MdBlock.Heading -> Text(html(b.html), Modifier.padding(top = if (i == 0) 0.dp else 14.dp, bottom = 8.dp),
                    style = body.copy(fontSize = 15.sp, lineHeight = 1.3.em, fontWeight = FontWeight.SemiBold))
                is MdBlock.Item -> Row(Modifier.padding(start = (8 + 16 * b.depth).dp, bottom = 4.dp)) {
                    Text(if (b.depth == 0) "•" else "◦", Modifier.width(14.dp), style = body, color = c.dim)
                    Text(html(b.html), style = body)
                }
                is MdBlock.Pre -> Text(b.text, Modifier.padding(bottom = 9.dp).fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(c.surface)
                    .border(1.dp, c.rule, RoundedCornerShape(8.dp)).horizontalScroll(rememberScrollState()).padding(10.dp),
                    style = MonoData.copy(fontSize = 12.sp, lineHeight = 1.5.em), color = c.ink, softWrap = false)
                is MdBlock.Imgs -> a.imgUrl?.let { url ->
                    // not loaded (not a picture, too big): nothing, no broken icon
                    androidx.compose.foundation.layout.FlowRow(Modifier.padding(bottom = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        b.srcs.forEach { AsyncImage(url(it), null, Modifier.clip(RoundedCornerShape(8.dp))) }
                    }
                }
                MdBlock.Rule -> Box(Modifier.padding(vertical = 10.dp).fillMaxWidth().height(1.dp).background(c.rule))
            }
        }
    }
}

/** Html.fromHtml leaves blank lines around blocks. */
private fun AnnotatedString.trimmed(): AnnotatedString {
    val s = text.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
    val e = text.indexOfLast { !it.isWhitespace() } + 1
    return if (e <= s) AnnotatedString("") else subSequence(s, e)
}
