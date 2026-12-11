package com.jotapeveloper.piremote.ui.rail

import com.jotapeveloper.piremote.ui.common.LocalSheetClose
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import com.jotapeveloper.piremote.ui.common.InputDialog
import com.jotapeveloper.piremote.ui.common.edgeFade
import com.jotapeveloper.piremote.ui.common.keepFling
import com.jotapeveloper.piremote.ui.composer.Confirm
import com.jotapeveloper.piremote.ui.theme.MonoData
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** `wt_list` row: the first one is the main worktree, which can't be removed. */
private class Worktree(o: JsonObject) {
    val path = o.str("path") ?: ""
    val branch = o.str("branch")
    val main = o.bool("main")
    val current = o.bool("current")
}

/**
 * Worktrees of a rail project's repo: list, create from a branch, open,
 * remove (without --force: git's refusal is the answer).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WorktreeSheet(
    repo: String,
    home: String?,
    request: suspend (String, Map<String, Any?>) -> JsonObject,
    send: (JsonObject) -> Boolean,
    confirm: (Confirm) -> Unit,
    strings: (Int) -> String,
    onDismiss: () -> Unit,
) {
    val c = Pi.colors
    var data by remember { mutableStateOf<JsonObject?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var gen by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(gen) {
        data = runCatching { request("wt_list", mapOf("cwd" to repo)) }.getOrNull() ?: buildJsonObject { put("repo", false) }
    }
    // add and remove answer with an error or nothing; then the list is read again
    fun change(type: String, vararg kv: Pair<String, String>) = scope.launch {
        val d = runCatching { request(type, mapOf("cwd" to repo) + kv) }.getOrNull()
        error = d?.str("error")
        if (error == null) gen++
    }
    FullSheet(onDismiss) {
        val close = LocalSheetClose.current
        BackBar(close) {
            Text(stringResource(R.string.worktrees).replaceFirstChar { it.titlecase() }, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                color = c.ink)
        }
        val d = data
        val msg: String? = when {
            d == null -> stringResource(R.string.git_loading)
            !d.bool("repo") -> stringResource(R.string.not_repo)
            else -> null
        }
        if (msg != null || d == null) {
            Text(msg.orEmpty(), Modifier.padding(horizontal = 20.dp, vertical = 16.dp), fontSize = 13.sp, color = c.faint)
            return@FullSheet
        }
        error?.let { Text(it, Modifier.padding(horizontal = 20.dp, vertical = 6.dp), style = MonoData.copy(fontSize = 12.sp), color = c.coral) }
        val list = d.arr("worktrees")?.mapNotNull { (it as? JsonObject)?.let(::Worktree) }.orEmpty()
        val ls = rememberLazyListState()
        LazyColumn(Modifier.fillMaxWidth().weight(1f).keepFling().edgeFade(ls, 22.dp), ls,
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item("add") {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).pressable(stringResource(R.string.new_worktree)) { adding = true }
                    .padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(painterResource(R.drawable.ic_add), null, Modifier.size(20.dp), tint = c.amber)
                    Text(stringResource(R.string.new_worktree), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.amber)
                }
            }
            items(list, key = { it.path }) { w ->
                var menu by remember { mutableStateOf(false) }
                val shape = RoundedCornerShape(10.dp)
                Box {
                    Row(
                        Modifier.fillMaxWidth().clip(shape).background(c.raise).border(1.dp, c.rule, shape)
                            .combinedClickable(onClick = {
                                close()
                                if (!w.current) send(buildJsonObject { put("type", "open_project"); put("path", w.path) })
                            }, onLongClick = { if (!w.main) menu = true })
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(painterResource(R.drawable.ic_folder), null, Modifier.size(20.dp), tint = c.faint)
                        Column(Modifier.weight(1f)) {
                            Text(w.branch ?: stringResource(R.string.wt_detached), fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(Paths.tilde(w.path, home), style = MonoData.copy(fontSize = 13.sp), color = c.faint, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                        }
                        val tag = when { w.current -> R.string.wt_open; w.main -> R.string.wt_main; else -> null }
                        if (tag != null) {
                            val ts = RoundedCornerShape(4.dp)
                            Text(stringResource(tag), Modifier.border(1.dp, if (w.current) c.mint else c.rule, ts).padding(horizontal = 6.dp, vertical = 3.dp),
                                style = MonoData.copy(fontSize = 12.sp), color = if (w.current) c.mint else c.faint)
                        }
                    }
                    DropdownMenu(menu, { menu = false }, containerColor = c.surface, shape = RoundedCornerShape(12.dp)) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.wt_remove), color = c.coral, fontSize = 14.sp) },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_remove), null, Modifier.size(20.dp), tint = c.coral) },
                            onClick = {
                                menu = false
                                confirm(Confirm(strings(R.string.wt_remove_q).format(w.branch ?: w.path), strings(R.string.wt_remove_b),
                                    strings(R.string.wt_remove), onOk = { change("wt_remove", "path" to w.path) }))
                            },
                        )
                    }
                }
            }
        }
    }
    if (adding) InputDialog(stringResource(R.string.new_worktree), stringResource(R.string.branch_name), stringResource(R.string.create),
        onDismiss = { adding = false }) { change("wt_add", "branch" to it) }
}
