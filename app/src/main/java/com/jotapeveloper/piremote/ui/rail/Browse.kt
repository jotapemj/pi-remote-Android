package com.jotapeveloper.piremote.ui.rail

import com.jotapeveloper.piremote.ui.common.SheetProps
import com.jotapeveloper.piremote.ui.common.InputDialog
import com.jotapeveloper.piremote.ui.common.SlowClose
import com.jotapeveloper.piremote.ui.common.pillOnly
import com.jotapeveloper.piremote.ui.common.sheetVeil
import androidx.compose.foundation.lazy.rememberLazyListState
import com.jotapeveloper.piremote.ui.common.edgeFade
import com.jotapeveloper.piremote.ui.common.keepFling
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.logic.Paths
import com.jotapeveloper.piremote.protocol.arr
import com.jotapeveloper.piremote.protocol.bool
import com.jotapeveloper.piremote.protocol.str
import com.jotapeveloper.piremote.ui.chat.pressable
import com.jotapeveloper.piremote.ui.composer.Confirm
import com.jotapeveloper.piremote.ui.theme.MonoData
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** One folder of /api/browse. `mark` says why it looks like a project (git, package.json...). */
private class Dir(val path: String, val name: String, val mark: String?, val blocked: Boolean)

/** A folder listing: where, how to go up, and what's inside. */
private class Listing(val raw: JsonObject) {
    val path get() = raw.str("path") ?: ""
    val parent get() = raw.str("parent").orEmpty()
    val upBlocked get() = raw.bool("upBlocked")
    val mark get() = raw.str("mark")?.takeIf { it.isNotEmpty() }
    val dirs get() = raw.arr("dirs")?.mapNotNull { e ->
        (e as? JsonObject)?.let { Dir(it.str("path") ?: "", it.str("name") ?: "", it.str("mark")?.takeIf(String::isNotEmpty), it.bool("blocked")) }
    }.orEmpty()
}

/**
 * Add a project (web: browse): one tap walks in, the button picks. Blocked
 * folders show dimmed and don't open. Before opening, pi's trust question
 * if the folder has .pi resources behind it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseSheet(
    api: BridgeApi?,
    home: String?,
    request: suspend (String, Map<String, Any?>) -> JsonObject,
    send: (JsonObject) -> Boolean,
    confirm: (Confirm) -> Unit,
    strings: (Int) -> String,
    /** Picking for a list (trusted paths): the folder goes there, nothing opens. */
    onPick: ((String) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val c = Pi.colors
    var at by remember { mutableStateOf("") }
    var listing by remember { mutableStateOf<Listing?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var naming by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(at, api, reload) {
        // a blocked folder answers 403: stay where we are
        api?.browse(at)?.let { listing = Listing(it) }
    }
    fun open(path: String) {
        if (onPick != null) { onDismiss(); onPick(path); return }
        val go = { onDismiss(); send(buildJsonObject { put("type", "open_project"); put("path", path) }); Unit }
        scope.launch {
            val d = runCatching { request("trust_status", mapOf("path" to path)) }.getOrNull()
            val decided = (d?.get("decision") as? JsonPrimitive)?.booleanOrNull
            // decided either way, or nothing .pi behind the gate: pi trusts by default
            if (d == null || decided != null || !d.bool("needsTrust")) return@launch go()
            confirm(Confirm(
                strings(R.string.trust_title), Paths.tilde(path, home) + "\n\n" + strings(R.string.trust_body), strings(R.string.trust_yes),
                onOk = { send(buildJsonObject { put("type", "trust_set"); put("path", path); put("decision", true) }); go() },
                extra = strings(R.string.trust_no) to { go() },
            ))
        }
    }
    val state = com.jotapeveloper.piremote.ui.common.rememberPiSheetState()
    ModalBottomSheet(
        onDismiss, sheetState = state, containerColor = c.surface, scrimColor = androidx.compose.ui.graphics.Color.Transparent, properties = SheetProps,
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(c.rule)) },
    ) {
        SlowClose(state)
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f).sheetVeil(state).pillOnly().navigationBarsPadding()) {
            Text(strings(R.string.browse_title).replaceFirstChar { it.titlecase() }, Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
            val l = listing
            if (l == null) {
                Box(Modifier.fillMaxWidth().padding(44.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(22.dp), color = c.amber, strokeWidth = 2.dp)
                }
                return@Column
            }
            // where we are, and up
            Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 20.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                val canUp = l.parent.isNotEmpty() && !l.upBlocked
                Box(Modifier.alpha(if (canUp) 1f else 0.35f).clip(RoundedCornerShape(8.dp))
                    .then(if (canUp) Modifier.pressable(stringResource(R.string.folder_up)) { at = l.parent } else Modifier).padding(8.dp)) {
                    Icon(painterResource(R.drawable.ic_up), null, Modifier.size(20.dp), tint = c.dim)
                }
                Text(Paths.tilde(l.path, home), Modifier.weight(1f).padding(start = 6.dp), style = MonoData.copy(fontSize = 13.sp),
                    color = c.dim, maxLines = 2, overflow = TextOverflow.Ellipsis)
                // new folder here: it shows up in the list, nothing opens
                Box(Modifier.padding(start = 6.dp).clip(RoundedCornerShape(8.dp))
                    .pressable(stringResource(R.string.mkdir_title)) { naming = true }.padding(8.dp)) {
                    Icon(painterResource(R.drawable.ic_new_folder), stringResource(R.string.mkdir_title), Modifier.size(20.dp), tint = c.dim)
                }
            }
            if (naming) InputDialog(strings(R.string.mkdir_title), strings(R.string.mkdir_name), strings(R.string.set_confirm),
                onDismiss = { naming = false }) { name ->
                val where = l.path
                scope.launch {
                    val err = if (api == null) 0 to "" else api.mkdir(where, name)
                    if (err == null) { reload++; return@launch }
                    val (code, e) = err
                    val body = when {
                        code == 409 && "exists" in e -> strings(R.string.mkdir_exists)
                        code == 400 && ("name" in e || "character" in e) -> strings(R.string.mkdir_bad)
                        else -> e
                    }
                    confirm(Confirm(strings(R.string.mkdir_fail), body, onOk = {}, info = true))
                }
            }
            val shape = RoundedCornerShape(10.dp)
            Box(
                Modifier.padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth().clip(shape).background(c.amber)
                    .pressable(strings(R.string.use_folder)) { open(l.path) }.padding(vertical = 13.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(strings(R.string.use_folder).replaceFirstChar { it.titlecase() } + (l.mark?.let { "  ($it)" } ?: ""),
                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.onAmber)
            }
            AnimatedContent(l, Modifier.weight(1f), transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "dir") { now ->
                if (now.dirs.isEmpty()) {
                    Text(stringResource(R.string.no_sub), Modifier.padding(horizontal = 20.dp, vertical = 16.dp), fontSize = 13.sp, color = c.faint)
                } else {
                    val ls = rememberLazyListState()
                    LazyColumn(Modifier.fillMaxSize().keepFling().edgeFade(ls, 22.dp), ls,
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(now.dirs, key = { it.path }) { d -> DirRow(d) { at = d.path } }
                    }
                }
            }
        }
    }
}

@Composable
private fun DirRow(d: Dir, onClick: () -> Unit) {
    val c = Pi.colors
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(if (d.blocked) c.surface else c.raise).border(1.dp, c.rule, shape)
            .then(if (d.blocked) Modifier.alpha(0.5f) else Modifier.pressable(d.name, onClick))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(painterResource(R.drawable.ic_folder), null, Modifier.size(20.dp), tint = if (d.mark != null) c.amber else c.faint)
        Column(Modifier.weight(1f)) {
            Text(d.name, fontSize = 14.sp, color = if (d.blocked) c.dim else c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            d.mark?.let { Text(it, style = MonoData.copy(fontSize = 13.sp), color = c.amber) }
        }
        if (!d.blocked) Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(16.dp), tint = c.faint)
    }
}
