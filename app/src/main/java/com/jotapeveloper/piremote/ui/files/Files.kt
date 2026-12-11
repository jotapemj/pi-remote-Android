package com.jotapeveloper.piremote.ui.files

import com.jotapeveloper.piremote.ui.common.LocalSheetClose
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.protocol.arr
import com.jotapeveloper.piremote.protocol.bool
import com.jotapeveloper.piremote.protocol.long
import com.jotapeveloper.piremote.protocol.str
import com.jotapeveloper.piremote.ui.chat.LocalLightbox
import com.jotapeveloper.piremote.ui.chat.pressable
import com.jotapeveloper.piremote.ui.common.edgeFade
import com.jotapeveloper.piremote.ui.common.keepFling
import com.jotapeveloper.piremote.ui.rail.BackBar
import com.jotapeveloper.piremote.ui.rail.FullSheet
import com.jotapeveloper.piremote.ui.theme.MonoData
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl
import okhttp3.OkHttpClient

enum class FilesTab { CHANGES, FILES }

/** Where the files sheet reaches the bridge: rpcs, and /api/file for images and PDFs. */
class FilesAccess(
    val request: suspend (String, Map<String, Any?>) -> JsonObject,
    val http: OkHttpClient,
    val base: HttpUrl,
    val token: String,
) {
    fun fileUrl(rel: String): String = base.newBuilder().addPathSegments("api/file")
        .addQueryParameter("path", rel).addQueryParameter("token", token).build().toString()
}

/** What is open on top of a tab: a file's diff or its contents. */
private sealed interface Open {
    data class Diff(val path: String) : Open
    data class View(val path: String) : Open
}

/** 812 B, 14 KB, 3.2 MB (web: fsize). */
fun fsize(n: Long): String = when {
    n < 1024 -> "$n B"
    n < 1048576 -> "${Math.round(n / 1024.0)} KB"
    else -> "%.1f MB".format(java.util.Locale.ROOT, n / 1048576.0)
}

/**
 * Git changes and the project's files: two tabs, each its own root. Back
 * closes an open file, then climbs a folder, then closes the sheet.
 */
@Composable
fun FilesSheet(start: FilesTab, access: FilesAccess, onInsertPath: (String) -> Unit, onDismiss: () -> Unit) {
    var tab by remember { mutableStateOf(start) }
    var dir by remember { mutableStateOf("") }
    var open by remember { mutableStateOf<Open?>(null) }
    FullSheet(onDismiss) {
        val close = LocalSheetClose.current
        val back: () -> Unit = {
            when {
                open != null -> open = null
                tab == FilesTab.FILES && dir.isNotEmpty() -> dir = dir.substringBeforeLast('/', "")
                else -> close()
            }
        }
        BackHandler(open != null || (tab == FilesTab.FILES && dir.isNotEmpty())) { back() }
        BackBar(back) {
            Text(
                when (val o = open) {
                    is Open.View -> stringResource(R.string.files_files)
                    is Open.Diff, null -> stringResource(if (o == null && tab == FilesTab.FILES) R.string.files_files else R.string.files_changes)
                },
                fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Pi.colors.ink,
            )
        }
        Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp)) {
            when (val o = open) {
                is Open.Diff -> DiffPage(o.path, access)
                is Open.View -> FilePage(o.path, access) { onInsertPath(o.path) }
                null -> {
                    Tabs(tab) { tab = it; open = null }
                    if (tab == FilesTab.CHANGES) ChangesPage(access) { open = Open.Diff(it) }
                    else FolderPage(dir, access, { dir = it }) { open = Open.View(it) }
                }
            }
        }
    }
}

@Composable
private fun Tabs(on: FilesTab, pick: (FilesTab) -> Unit) {
    val c = Pi.colors
    val shape = RoundedCornerShape(10.dp)
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(shape).border(1.dp, c.rule, shape)) {
        FilesTab.entries.forEach { t ->
            val sel = t == on
            Box(Modifier.weight(1f).background(if (sel) c.amber else c.raise).pressable { if (!sel) pick(t) }.padding(vertical = 9.dp),
                contentAlignment = Alignment.Center) {
                Text(stringResource(if (t == FilesTab.CHANGES) R.string.files_changes else R.string.files_files),
                    fontSize = 13.sp, fontWeight = FontWeight.Medium, color = if (sel) c.onAmber else c.ink)
            }
        }
    }
}

@Composable
private fun Msg(text: String) = Text(text, Modifier.padding(horizontal = 2.dp, vertical = 6.dp), fontSize = 13.sp, lineHeight = 19.sp, color = Pi.colors.dim)

@Composable
private fun Loading() = Msg(stringResource(R.string.git_loading))

/** A row with a hairline on top (web: .chrow). */
@Composable
private fun RowLine(label: String, onClick: () -> Unit, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val rule = Pi.colors.rule
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .drawBehind { drawLine(rule, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) }
            .pressable(label, onClick).padding(horizontal = 2.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), content = content,
    )
}

private fun JsonObject.err(): String? = str("error")

@Composable
private fun <T> rpc(type: String, fields: Map<String, Any?>, access: FilesAccess, key: Any?, parse: (JsonObject) -> T): Pair<T?, String?> {
    var got by remember(key) { mutableStateOf<Pair<T?, String?>>(null to null) }
    LaunchedEffect(key) {
        val r = runCatching { access.request(type, fields) }
        got = r.fold({ parse(it) to null }, { null to (it.message ?: "error") })
    }
    return got
}

// --- changes

private val MARK = mapOf("modified" to "M", "added" to "A", "new" to "U", "deleted" to "D", "renamed" to "R", "conflict" to "!")

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.ChangesPage(access: FilesAccess, onOpen: (String) -> Unit) {
    val c = Pi.colors
    val (data, err) = rpc("git_status", emptyMap(), access, Unit) { it }
    if (err != null) return Msg(err)
    val d = data ?: return Loading()
    if (!d.bool("repo")) return Msg(stringResource(R.string.files_not_repo))
    d.err()?.let { return Msg(it) }
    d.str("branch")?.takeIf { it.isNotEmpty() }?.let {
        Text(it, Modifier.padding(start = 2.dp, top = 2.dp, bottom = 8.dp), style = MonoData.copy(fontSize = 13.sp),
            fontWeight = FontWeight.Medium, color = c.dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    val files = d.arr("files").orEmpty().mapNotNull { it as? JsonObject }
    if (files.isEmpty()) return Msg(stringResource(R.string.files_no_changes))
    val ls = rememberLazyListState()
    LazyColumn(Modifier.fillMaxWidth().weight(1f).keepFling().edgeFade(ls, 22.dp), ls, contentPadding = PaddingValues(bottom = 18.dp)) {
        itemsIndexed(files, key = { _, f -> f.str("path").orEmpty() }) { _, f ->
            val path = f.str("path").orEmpty()
            val kind = f.str("kind").orEmpty()
            val name = path.substringAfterLast('/')
            val sub = f.str("from")?.let { "$it →" } ?: path.dropLast(name.length)
            RowLine(name, { onOpen(path) }) {
                Text(MARK[kind] ?: "?", Modifier.width(16.dp), style = MonoData.copy(fontSize = 12.sp), fontWeight = FontWeight.SemiBold,
                    color = when (kind) { "modified" -> c.amber; "added", "new" -> c.mint; "deleted", "conflict" -> c.coral; else -> c.dim },
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(name, style = MonoData.copy(fontSize = 13.sp), fontWeight = FontWeight.Medium, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (sub.isNotEmpty()) Text(sub, style = MonoData.copy(fontSize = 13.sp), color = c.faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    val mono = MonoData.copy(fontSize = 12.sp)
                    f.long("added")?.takeIf { it > 0 }?.let { Text("+$it", style = mono, fontWeight = FontWeight.Medium, color = c.add) }
                    f.long("removed")?.takeIf { it > 0 }?.let { Text("−$it", style = mono, fontWeight = FontWeight.Medium, color = c.del) }
                }
            }
        }
    }
}

@Composable
private fun PathLine(path: String) =
    Text(path, Modifier.padding(start = 2.dp, end = 2.dp, bottom = 8.dp), style = MonoData.copy(fontSize = 13.sp, lineHeight = 18.sp), color = Pi.colors.faint)

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.DiffPage(path: String, access: FilesAccess) {
    val c = Pi.colors
    PathLine(path)
    val (d, err) = rpc("git_diff", mapOf("path" to path), access, path) { it }
    if (err != null) return Msg(err)
    if (d == null) return Loading()
    d.err()?.let { return Msg(it) }
    if (d.bool("binary")) return Msg(stringResource(R.string.files_binary))
    if (d.bool("big")) return Msg(stringResource(R.string.files_big))
    val lines = d.arr("lines").orEmpty().map { (it as? JsonPrimitive)?.content.orEmpty() }
    if (lines.isEmpty()) return Msg(stringResource(R.string.files_no_changes))
    val ls = rememberLazyListState()
    val shape = RoundedCornerShape(6.dp)
    val mono = MonoData.copy(fontSize = 12.sp, lineHeight = 18.6.sp)
    val cut = d.bool("truncated")
    LazyColumn(Modifier.fillMaxWidth().weight(1f).keepFling().edgeFade(ls, 22.dp), ls, contentPadding = PaddingValues(bottom = 18.dp)) {
        itemsIndexed(lines) { i, l ->
            val (fg, bg) = when (l.firstOrNull()) {
                '+' -> c.add to c.mintWash
                '-' -> c.del to c.coralWash
                '@' -> c.faint to Color.Transparent
                else -> c.ink to Color.Transparent
            }
            // one frame around all the lines: sides on each, top and bottom on the ends
            val first = i == 0
            val last = i == lines.lastIndex
            val rule = c.rule
            Text(l.ifEmpty { " " }, Modifier.fillMaxWidth()
                .drawBehind {
                    val w = 1.dp.toPx()
                    drawLine(rule, Offset(w / 2, 0f), Offset(w / 2, size.height), w)
                    drawLine(rule, Offset(size.width - w / 2, 0f), Offset(size.width - w / 2, size.height), w)
                    if (first) drawLine(rule, Offset(0f, w / 2), Offset(size.width, w / 2), w)
                    if (last) drawLine(rule, Offset(0f, size.height - w / 2), Offset(size.width, size.height - w / 2), w)
                }
                .background(bg).padding(horizontal = 11.dp, vertical = 1.dp), style = mono, color = fg)
        }
        if (cut) item { Msg(stringResource(R.string.files_diff_cut)) }
    }
}

// --- files

private val IMG = Regex("""\.(png|jpe?g|gif|webp|bmp|ico)$""", RegexOption.IGNORE_CASE)

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.FolderPage(dir: String, access: FilesAccess, onDir: (String) -> Unit, onFile: (String) -> Unit) {
    val c = Pi.colors
    val (d, err) = rpc("fs_list", mapOf("path" to dir), access, dir) { it }
    if (err != null) return Msg(err)
    if (d == null) return Loading()
    // crumbs: the root and each folder, all tappable
    val parts = if (dir.isEmpty()) emptyList() else dir.split('/')
    FlowRow(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalArrangement = Arrangement.Center) {
        (listOf(d.str("root") ?: "/") + parts).forEachIndexed { i, name ->
            if (i > 0) Text("/", Modifier.align(Alignment.CenterVertically), style = MonoData.copy(fontSize = 13.sp), color = c.faint)
            val target = parts.take(i).joinToString("/")
            Text(name, Modifier.clip(RoundedCornerShape(4.dp)).pressable(name) { onDir(target) }.padding(horizontal = 3.dp, vertical = 4.dp),
                style = MonoData.copy(fontSize = 13.sp), fontWeight = FontWeight.Medium, color = if (i == parts.size) c.ink else c.dim)
        }
    }
    d.err()?.let { return Msg(it) }
    val entries = d.arr("entries").orEmpty().mapNotNull { it as? JsonObject }
    if (entries.isEmpty()) return Msg(stringResource(R.string.files_empty_dir))
    val more = d.long("more") ?: 0
    val ls = rememberLazyListState()
    LaunchedEffect(dir) { ls.scrollToItem(0) }
    LazyColumn(Modifier.fillMaxWidth().weight(1f).keepFling().edgeFade(ls, 22.dp), ls, contentPadding = PaddingValues(bottom = 18.dp)) {
        itemsIndexed(entries, key = { _, e -> dir + "/" + e.str("name") }) { _, e ->
            val name = e.str("name").orEmpty()
            val isDir = e.bool("dir")
            val rel = if (dir.isEmpty()) name else "$dir/$name"
            RowLine(name, { if (isDir) onDir(rel) else onFile(rel) }) {
                Icon(painterResource(when { isDir -> R.drawable.ic_folder; IMG.containsMatchIn(name) -> R.drawable.ic_image; else -> R.drawable.ic_read }),
                    null, Modifier.size(18.dp), tint = if (isDir) c.amber else c.faint)
                Text(name, Modifier.weight(1f), style = MonoData.copy(fontSize = 13.sp), fontWeight = FontWeight.Medium, color = c.ink,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (isDir) Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(18.dp), tint = c.faint)
                else Text(fsize(e.long("size") ?: 0), style = MonoData.copy(fontSize = 13.sp), color = c.faint)
            }
        }
        if (more > 0) item { Msg(stringResource(R.string.files_more, more.toString())) }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.FilePage(path: String, access: FilesAccess, onInsert: () -> Unit) {
    val c = Pi.colors
    PathLine(path)
    val (d, err) = rpc("fs_read", mapOf("path" to path), access, path) { it }
    if (err != null) return Msg(err)
    if (d == null) return Loading()
    d.err()?.let { return Msg(it) }
    // the path to the composer: what you ask from the phone is "look at this file"
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.End) {
        val shape = RoundedCornerShape(999.dp)
        Text(stringResource(R.string.files_insert_path), Modifier.clip(shape).border(1.dp, c.rule, shape)
            .pressable(onClick = onInsert).padding(horizontal = 14.dp, vertical = 7.dp), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = c.ink)
    }
    when {
        d.bool("big") -> Msg(stringResource(R.string.files_big))
        d.bool("binary") -> Msg(stringResource(R.string.files_binary))
        d.bool("pdf") -> PdfView(access.http, access.fileUrl(path), Modifier.fillMaxWidth().weight(1f).padding(bottom = 18.dp))
        d.bool("image") -> {
            val url = access.fileUrl(path)
            val lightbox = LocalLightbox.current
            AsyncImage(url, path, Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).pressable { lightbox(url) },
                contentScale = ContentScale.FillWidth)
        }
        else -> TextLines(d.arr("lines").orEmpty().map { (it as? JsonPrimitive)?.content.orEmpty() }, d.bool("truncated"))
    }
}

/** Text with line numbers in a gutter (web: .fview). */
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.TextLines(lines: List<String>, cut: Boolean) {
    val c = Pi.colors
    if (lines.isEmpty()) return Msg(stringResource(R.string.files_empty))
    val ls = rememberLazyListState()
    val mono = MonoData.copy(fontSize = 12.sp, lineHeight = 18.sp)
    val gutter = (lines.size.toString().length * 7.3f + 18).dp
    val shape = RoundedCornerShape(6.dp)
    Box(Modifier.fillMaxWidth().weight(1f, fill = false).padding(bottom = 18.dp).clip(shape).background(c.panel).border(1.dp, c.rule, shape)) {
        LazyColumn(Modifier.fillMaxWidth().keepFling().edgeFade(ls, 22.dp), ls, contentPadding = PaddingValues(vertical = 8.dp)) {
            itemsIndexed(lines) { i, l ->
                Row(Modifier.fillMaxWidth()) {
                    Text("${i + 1}", Modifier.width(gutter).padding(end = 10.dp), style = mono, color = c.faint,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End)
                    Text(l.ifEmpty { " " }, Modifier.weight(1f).padding(end = 12.dp), style = mono, color = c.ink)
                }
            }
            if (cut) item { Box(Modifier.padding(horizontal = 12.dp)) { Msg(stringResource(R.string.files_cut)) } }
        }
    }
}
