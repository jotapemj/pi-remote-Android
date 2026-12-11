package com.jotapeveloper.piremote.ui.rail

import com.jotapeveloper.piremote.ui.common.LocalSheetClose
import com.jotapeveloper.piremote.ui.common.close
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import com.jotapeveloper.piremote.ui.common.SheetProps
import com.jotapeveloper.piremote.ui.common.SlowClose
import com.jotapeveloper.piremote.ui.common.pillOnly
import com.jotapeveloper.piremote.ui.common.sheetVeil
import androidx.compose.foundation.lazy.rememberLazyListState
import com.jotapeveloper.piremote.ui.common.edgeFade
import com.jotapeveloper.piremote.ui.common.keepFling
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.logic.Paths
import com.jotapeveloper.piremote.ui.chat.pressable
import com.jotapeveloper.piremote.ui.composer.Confirm
import com.jotapeveloper.piremote.ui.theme.MonoData
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Which full sheet over the rail is up (web: #searchView / #trashView). */
enum class RailSheet { NONE, SEARCH, SEARCH_CHATS, TRASH, BROWSE }

@Stable
class TrashModel {
    /** Null while reading the disk; empty when there is nothing. */
    var list by mutableStateOf<List<SessionRef>?>(null)
    var failed by mutableStateOf(false)
    var gen by mutableIntStateOf(0)
        private set

    fun reload() { gen++ }
    fun drop(path: String) { list = list?.filterNot { it.path == path } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FullSheet(onDismiss: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val c = Pi.colors
    val state = com.jotapeveloper.piremote.ui.common.rememberPiSheetState()
    ModalBottomSheet(
        onDismiss, sheetState = state, containerColor = c.surface, properties = SheetProps,
        scrimColor = androidx.compose.ui.graphics.Color.Transparent,
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(c.rule)) },
    ) {
        SlowClose(state)
        // the sheet's own back/close buttons slide it out too, not just drop it
        val scope = rememberCoroutineScope()
        CompositionLocalProvider(LocalSheetClose provides { state.close(scope, onDismiss) }) {
            Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f).sheetVeil(state).pillOnly().navigationBarsPadding().imePadding()) { content() }
        }
    }
}

@Composable
internal fun BackBar(onBack: () -> Unit, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.clip(RoundedCornerShape(8.dp)).pressable(stringResource(R.string.close), onBack).padding(8.dp)) {
            Icon(painterResource(R.drawable.ic_arrow_back), null, Modifier.size(22.dp), tint = Pi.colors.dim)
        }
        content()
    }
}

/** Search across the known projects; empty asks for the newest ones. scope "chats": only chats ("see all"). */
@Composable
fun SearchSheet(api: BridgeApi?, home: String?, act: RailActions, scope: String = "", onDismiss: () -> Unit) {
    val c = Pi.colors
    var q by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<SessionRef>>(emptyList()) }
    LaunchedEffect(q, api) {
        if (api == null) return@LaunchedEffect
        if (q.isNotEmpty()) delay(250)                // not on every key
        api.search(q.trim(), scope)?.let { results = it }     // a newer query cancels this one
    }
    FullSheet(onDismiss) {
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { delay(300); runCatching { focus.requestFocus() } }
        BackBar(LocalSheetClose.current) {
            val shape = RoundedCornerShape(22.dp)
            Row(Modifier.weight(1f).clip(shape).background(c.panel).border(1.dp, c.rule, shape).padding(start = 16.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(q, { q = it }, singleLine = true, cursorBrush = SolidColor(c.amber),
                    textStyle = androidx.compose.material3.LocalTextStyle.current.copy(fontSize = 14.sp, color = c.ink),
                    modifier = Modifier.weight(1f).padding(vertical = 12.dp).focusRequester(focus),
                    decorationBox = { inner -> Box { if (q.isEmpty()) Text(stringResource(R.string.search_hint), fontSize = 14.sp, color = c.faint); inner() } })
                if (q.isNotEmpty()) Box(Modifier.clip(RoundedCornerShape(50)).pressable(stringResource(R.string.close)) { q = "" }.padding(8.dp)) {
                    Icon(painterResource(R.drawable.ic_close), null, Modifier.size(16.dp), tint = c.faint)
                }
            }
        }
        val ls = rememberLazyListState()
        LazyColumn(Modifier.fillMaxWidth().weight(1f).keepFling().edgeFade(ls, 22.dp), ls, contentPadding = PaddingValues(top = 6.dp, bottom = 18.dp)) {
            items(results, key = { it.path }) { s ->
                Row(Modifier.fillMaxWidth().pressable(s.label) { onDismiss(); act.open(s) }.padding(horizontal = 20.dp, vertical = 11.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(s.label, fontSize = 14.sp, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(act.place(s.cwd) + "  ·  " + whenText(s.mtime), Modifier.padding(top = 3.dp),
                            style = MonoData.copy(fontSize = 13.sp), color = c.faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** Deleted conversations: restore or purge for good. */
@Composable
fun TrashSheet(api: BridgeApi?, model: TrashModel, act: RailActions, onDismiss: () -> Unit) {
    val c = Pi.colors
    LaunchedEffect(model.gen, api) {
        if (api == null) return@LaunchedEffect
        model.list = null
        val got = api.trash()
        model.failed = got == null
        model.list = got.orEmpty()
    }
    FullSheet(onDismiss) {
        BackBar(LocalSheetClose.current) {
            Text(stringResource(R.string.trash_title).replaceFirstChar { it.titlecase() }, fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold, color = c.ink)
        }
        val list = model.list
        when {
            list == null -> Box(Modifier.fillMaxWidth().padding(44.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(22.dp), color = c.amber, strokeWidth = 2.dp)
            }
            model.failed -> Center(stringResource(R.string.load_error))
            list.isEmpty() -> Center(stringResource(R.string.no_trash))
            else -> {
                val ls = rememberLazyListState()
                LazyColumn(Modifier.fillMaxWidth().weight(1f).keepFling().edgeFade(ls, 22.dp), ls, contentPadding = PaddingValues(top = 6.dp, bottom = 18.dp)) {
                items(list, key = { it.path }) { s -> TrashRow(s, act) }
                }
            }
        }
    }
}

@Composable
private fun Center(text: String) {
    Box(Modifier.fillMaxWidth().padding(44.dp), contentAlignment = Alignment.Center) { Text(text, fontSize = 13.sp, color = Pi.colors.faint) }
}

@Composable
private fun TrashRow(s: SessionRef, act: RailActions) {
    val c = Pi.colors
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(s.label, fontSize = 14.sp, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // project and date: same-named sessions are told apart
            Text(act.place(s.cwd) + (if (s.mtime > 0) "  ·  " + whenText(s.mtime) else ""), Modifier.padding(top = 3.dp),
                style = MonoData.copy(fontSize = 13.sp), color = c.faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Act(R.drawable.ic_session, stringResource(R.string.restore), c.dim) { act.restore(s) }
        Act(R.drawable.ic_remove, stringResource(R.string.purge_do), c.coral) { act.purge(s) }
    }
}

@Composable
private fun Act(icon: Int, label: String, tint: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(8.dp)).pressable(label, onClick).padding(10.dp)) {
        Icon(painterResource(icon), label, Modifier.size(20.dp), tint = tint)
    }
}

internal fun railMsg(type: String, path: String): JsonObject = buildJsonObject { put("type", type); put("path", path) }

/** Restore asks plainly; purge is permanent and says so. */
fun RailActions.restore(s: SessionRef) = confirm(Confirm(strings(R.string.restore_q).format(s.label), ok = strings(R.string.restore),
    onOk = { send(railMsg("restore_session", s.path)) }))

fun RailActions.purge(s: SessionRef) = confirm(Confirm(strings(R.string.purge_q).format(s.label), strings(R.string.purge_b),
    strings(R.string.purge_do), onOk = { send(railMsg("purge_session", s.path)) }))
