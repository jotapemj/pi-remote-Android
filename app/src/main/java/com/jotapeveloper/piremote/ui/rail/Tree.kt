package com.jotapeveloper.piremote.ui.rail

import com.jotapeveloper.piremote.ui.common.LocalSheetClose
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.protocol.arr
import com.jotapeveloper.piremote.protocol.bool
import com.jotapeveloper.piremote.protocol.long
import com.jotapeveloper.piremote.protocol.str
import com.jotapeveloper.piremote.ui.chat.pressable
import com.jotapeveloper.piremote.ui.common.edgeFade
import com.jotapeveloper.piremote.ui.common.keepFling
import com.jotapeveloper.piremote.ui.theme.MonoData
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** A message the conversation can branch from. */
data class ForkPoint(val entryId: String, val text: String)

/** `session_tree` row: one message, its lane; only the user's on the active branch fork. */
private class TreeRow(o: JsonObject) {
    val id = o.str("id") ?: ""
    val user = o.str("role") == "user"
    val lane = (o.long("lane") ?: 0).toInt()
    val active = o.bool("active")
    val branch = o.bool("branch")
    val fork = o.bool("fork")
    val text = o.str("text") ?: ""
}

/** Which sheet of the session is up: its tree, or the fork picker. */
enum class SessionSheet { NONE, TREE, FORK }

/** Session tree (web: /tree): a lane per branch, the active one on the left, newest at the bottom. */
@Composable
fun TreeSheet(request: suspend (String, Map<String, Any?>) -> JsonObject, onFork: (ForkPoint) -> Unit, onDismiss: () -> Unit) {
    val c = Pi.colors
    var data by remember { mutableStateOf<JsonObject?>(null) }
    var reading by remember { mutableStateOf<TreeRow?>(null) }
    LaunchedEffect(Unit) {
        data = runCatching { request("session_tree", emptyMap()) }.getOrElse { buildJsonObject { put("error", it.message ?: "—") } }
    }
    FullSheet(onDismiss) {
        BackBar(LocalSheetClose.current) { Title(stringResource(R.string.sess_tree)) }
        val d = data
        val rows = d?.arr("rows")?.mapNotNull { (it as? JsonObject)?.let(::TreeRow) }.orEmpty()
        val msg = when {
            d == null -> stringResource(R.string.git_loading)
            d.str("error") != null -> d.str("error")
            rows.isEmpty() -> stringResource(R.string.no_sub)
            else -> null
        }
        if (msg != null) {
            Text(msg, Modifier.padding(horizontal = 20.dp, vertical = 16.dp), fontSize = 13.sp, color = c.faint)
            return@FullSheet
        }
        val ls = rememberLazyListState()
        // opens looking at the end, like the chat
        LaunchedEffect(rows.size) { ls.scrollToItem(rows.size) }
        LazyColumn(Modifier.fillMaxWidth().weight(1f).keepFling().edgeFade(ls, 22.dp), ls,
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 18.dp)) {
            item("hint") {
                Text(stringResource(R.string.tree_hint), Modifier.padding(start = 2.dp, end = 2.dp, bottom = 10.dp), fontSize = 12.sp,
                    lineHeight = 17.sp, color = c.faint)
            }
            itemsIndexed(rows, key = { i, r -> r.id.ifEmpty { "i$i" } }) { _, r ->
                TreeNode(r) { if (r.fork) onFork(ForkPoint(r.id, r.text)) else reading = r }
            }
        }
    }
    reading?.let { r ->
        ReadDialog(stringResource(if (r.user) R.string.tree_you else R.string.tree_agent), r.text) { reading = null }
    }
}

@Composable
private fun Title(text: String) {
    Text(text.replaceFirstChar { it.titlecase() }, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Pi.colors.ink)
}

@Composable
private fun TreeNode(r: TreeRow, onClick: () -> Unit) {
    val c = Pi.colors
    val rule = c.rule
    Row(
        Modifier.fillMaxWidth()
            .drawBehind {
                // the trunk stays visible while reading a branch; and this lane's line
                val w = 1.dp.toPx()
                val trunk = 8.dp.toPx()
                drawLine(rule, Offset(trunk, 0f), Offset(trunk, size.height), w)
                if (r.lane > 0) {
                    val x = (8 + r.lane * 16).dp.toPx()
                    drawLine(rule, Offset(x, 0f), Offset(x, size.height), w)
                }
            }
            .clip(RoundedCornerShape(6.dp)).pressable(r.text.take(40), onClick)
            .padding(start = (4 + r.lane * 16).dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(Modifier.padding(top = 4.dp).size(9.dp).alpha(if (r.active) 1f else 0.5f).clip(CircleShape)
            .background(if (r.user) c.amber else c.dim))
        Column(Modifier.weight(1f)) {
            if (r.branch) Text(stringResource(R.string.tree_branch).uppercase(), Modifier.padding(bottom = 2.dp),
                style = MonoData.copy(fontSize = 12.sp, lineHeight = 14.sp, letterSpacing = 0.4.sp), fontWeight = FontWeight.Medium, color = c.faint)
            Text(r.text, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = when { !r.active -> c.faint; r.user -> c.ink; else -> c.dim })
        }
        if (r.fork) Icon(painterResource(R.drawable.ic_chevron), null, Modifier.align(Alignment.CenterVertically).size(16.dp), tint = c.faint)
    }
}

/** /fork: tall cards with the whole message, newest at the bottom (web: forkPicker). */
@Composable
fun ForkPicker(request: suspend (String, Map<String, Any?>) -> JsonObject, onFork: (ForkPoint) -> Unit, onDismiss: () -> Unit) {
    val c = Pi.colors
    var list by remember { mutableStateOf<List<ForkPoint>?>(null) }
    LaunchedEffect(Unit) {
        val d = runCatching { request("get_fork_messages", emptyMap()) }.getOrNull()
        list = d?.arr("messages")?.mapNotNull { e ->
            (e as? JsonObject)?.let { ForkPoint(it.str("entryId") ?: "", it.str("text") ?: "") }
        }.orEmpty()
    }
    FullSheet(onDismiss) {
        BackBar(LocalSheetClose.current) { Title(stringResource(R.string.fork_from)) }
        val l = list ?: return@FullSheet Text(stringResource(R.string.git_loading), Modifier.padding(20.dp), fontSize = 13.sp, color = c.faint)
        if (l.isEmpty()) return@FullSheet Text(stringResource(R.string.no_sub), Modifier.padding(20.dp), fontSize = 13.sp, color = c.faint)
        val ls = rememberLazyListState()
        LaunchedEffect(l.size) { ls.scrollToItem(l.size - 1) }
        LazyColumn(Modifier.fillMaxWidth().weight(1f).keepFling().edgeFade(ls, 22.dp), ls,
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(l, key = { i, p -> p.entryId.ifEmpty { "i$i" } }) { _, p ->
                val shape = RoundedCornerShape(12.dp)
                Text(p.text, Modifier.fillMaxWidth().clip(shape).background(c.raise).border(1.dp, c.rule, shape)
                    .pressable(p.text.take(40)) { onFork(p) }.padding(14.dp), fontSize = 14.sp, lineHeight = 20.sp, color = c.ink)
            }
        }
    }
}

/** The message in a box that scrolls, so long ones don't grow the card without end. */
@Composable
private fun MessageBox(text: String) {
    val c = Pi.colors
    val shape = RoundedCornerShape(10.dp)
    val max = (LocalConfiguration.current.screenHeightDp * 0.4f).dp
    Text(text, Modifier.fillMaxWidth().heightIn(max = max).clip(shape).background(c.raise).border(1.dp, c.rule, shape)
        .verticalScroll(rememberScrollState()).padding(12.dp), fontSize = 13.sp, lineHeight = 19.sp, color = c.ink)
}

@Composable
private fun ReadDialog(title: String, text: String, onDismiss: () -> Unit) {
    val c = Pi.colors
    Dialog(onDismiss) {
        val shape = RoundedCornerShape(18.dp)
        Column(Modifier.fillMaxWidth().clip(shape).background(c.surface).border(1.dp, c.rule, shape).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = c.ink)
            MessageBox(text)
            DialogBtn(stringResource(R.string.close), primary = false, Modifier.fillMaxWidth(), onDismiss)
        }
    }
}

/**
 * Confirm the fork: a copy up to this message, optionally the original to
 * the trash. The message goes back into the composer of the new branch.
 */
@Composable
fun ForkConfirm(p: ForkPoint, onDismiss: () -> Unit, onFork: (trashOriginal: Boolean) -> Unit) {
    val c = Pi.colors
    var trash by remember { mutableStateOf(false) }
    Dialog(onDismiss) {
        val shape = RoundedCornerShape(18.dp)
        Column(Modifier.fillMaxWidth().clip(shape).background(c.surface).border(1.dp, c.rule, shape).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.fork_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = c.ink)
            MessageBox(p.text)
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).pressable(stringResource(R.string.fork_trash)) { trash = !trash },
                verticalAlignment = Alignment.CenterVertically) {
                Checkbox(trash, { trash = it }, colors = CheckboxDefaults.colors(checkedColor = c.amber, checkmarkColor = c.onAmber,
                    uncheckedColor = c.dim))
                Text(stringResource(R.string.fork_trash), fontSize = 13.sp, color = c.dim)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DialogBtn(stringResource(R.string.ask_cancel), primary = false, Modifier.weight(1f), onDismiss)
                DialogBtn(stringResource(R.string.fork_do), primary = true, Modifier.weight(1f)) { onDismiss(); onFork(trash) }
            }
        }
    }
}

@Composable
private fun DialogBtn(text: String, primary: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Pi.colors
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier.clip(shape).background(if (primary) c.amber else c.raise)
            .then(if (primary) Modifier else Modifier.border(1.dp, c.rule, shape))
            .pressable(text, onClick).padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text.replaceFirstChar { it.titlecase() }, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
            color = if (primary) c.onAmber else c.ink)
    }
}

fun forkMessage(p: ForkPoint, trashOriginal: Boolean) = buildJsonObject {
    put("type", "fork")
    put("entryId", p.entryId)
    put("trashOriginal", trashOriginal)
}
