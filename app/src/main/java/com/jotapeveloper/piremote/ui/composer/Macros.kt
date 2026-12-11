package com.jotapeveloper.piremote.ui.composer

import com.jotapeveloper.piremote.ui.common.LocalSheetClose
import com.jotapeveloper.piremote.ui.common.SheetProps
import com.jotapeveloper.piremote.ui.common.SlowClose
import com.jotapeveloper.piremote.ui.common.pillOnly
import com.jotapeveloper.piremote.ui.common.sheetVeil
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import com.jotapeveloper.piremote.ui.rail.BackBar
import com.jotapeveloper.piremote.ui.rail.FullSheet
import com.jotapeveloper.piremote.ui.settings.Field
import com.jotapeveloper.piremote.ui.settings.Head
import com.jotapeveloper.piremote.ui.common.edgeFade
import com.jotapeveloper.piremote.ui.common.keepFling
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.window.Dialog
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.protocol.arr
import com.jotapeveloper.piremote.protocol.bool
import com.jotapeveloper.piremote.protocol.obj
import com.jotapeveloper.piremote.protocol.str
import com.jotapeveloper.piremote.ui.chat.pressable
import com.jotapeveloper.piremote.ui.theme.MonoData
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * Prompt templates (.md in the agent's and the project's prompts folder).
 * pi doesn't expand them over RPC, so the bridge does: prompt_run sends
 * the result as a normal prompt. Creating and editing come with settings.
 */
class Macro(val raw: JsonObject) {
    val name get() = raw.str("name") ?: ""
    val description get() = raw.str("description").orEmpty()
    val hint get() = raw.str("argumentHint").orEmpty()
    val project get() = raw.str("scope") == "project"
    val needsArgs get() = raw.bool("needsArgs")
    val body get() = raw.str("body").orEmpty()
    val scope get() = if (project) "project" else "global"
    private val slots get() = raw.obj("slots")
    /** One box takes it all ($@, $ARGUMENTS, or a single $N). */
    val oneBox get() = slots?.bool("all") == true || (slots?.arr("nums")?.size ?: 0) <= 1
    val slotCount get() = slots?.arr("nums")?.size ?: 0

    /**
     * Names for the slots: the argument-hint is free text where they are
     * already named ("<before> <after>"); what's missing falls back to $N.
     */
    fun slotNames(): List<String> {
        val named = hint.split(Regex("""\s+""")).map { it.trim('<', '[', '{', '(', '>', ']', '}', ')') }.filter { it.isNotEmpty() }
        val nums = slots?.arr("nums")?.map { (it as? JsonPrimitive)?.intOrNull ?: 0 }.orEmpty()
        return nums.mapIndexed { i, n -> named.getOrNull(i) ?: "$$n" }
    }
}

/** The macro being written; [oldName] null for a new one (web: macroDraft). */
data class MacroDraft(val scope: String, val oldName: String?, val name: String = "", val description: String = "",
                      val hint: String = "", val body: String = "")

@Stable
class MacroModel {
    /** Null until the bridge answers. */
    var list by mutableStateOf<List<Macro>?>(null)
    var open by mutableStateOf(false)
    var draft by mutableStateOf<MacroDraft?>(null)

    fun show(send: (JsonObject) -> Boolean) {
        list = null
        open = true
        send(buildJsonObject { put("type", "prompts_list") })
    }

    fun onList(data: JsonObject) {
        list = data.arr("prompts")?.mapNotNull { (it as? JsonObject)?.let(::Macro) }.orEmpty()
    }
}

/** A list: each value in its slot. A string: the bridge splits it. */
fun macroRun(m: Macro, argv: List<String>?, args: String) = buildJsonObject {
    put("type", "prompt_run")
    put("name", m.name)
    if (argv != null) putJsonArray("argv") { argv.forEach(::add) } else put("args", args)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MacroSheet(model: MacroModel, send: (JsonObject) -> Boolean, confirm: (Confirm) -> Unit, strings: (Int) -> String, cwd: String) {
    val c = Pi.colors
    var asking by remember { mutableStateOf<Macro?>(null) }
    val edit: (Macro) -> Unit = { m -> model.draft = MacroDraft(m.scope, m.name, m.name, m.description, m.hint, m.body) }
    val delete: (Macro) -> Unit = { m ->
        confirm(Confirm(strings(R.string.rs_delete_macro_q).format(m.name), ok = strings(R.string.ag_delete_lbl),
            onOk = { send(buildJsonObject { put("type", "prompt_delete"); put("scope", m.scope); put("name", m.name) }) }))
    }
    if (model.open) {
        val sheet = com.jotapeveloper.piremote.ui.common.rememberPiSheetState()
        ModalBottomSheet({ model.open = false }, sheetState = sheet, containerColor = c.surface, scrimColor = androidx.compose.ui.graphics.Color.Transparent, properties = SheetProps,
            dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(c.rule)) }) {
            SlowClose(sheet)
            Column(Modifier.fillMaxWidth().sheetVeil(sheet).pillOnly().navigationBarsPadding().padding(bottom = 12.dp)) {
                Text(stringResource(R.string.pm_macros), Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = c.ink)
                // creating is the action, not a paragraph on where the file goes
                NewMacroRow(cwd.isNotEmpty()) { scope -> model.draft = MacroDraft(scope, null) }
                val list = model.list
                when {
                    list == null -> Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(22.dp), color = c.amber, strokeWidth = 2.dp)
                    }
                    list.isEmpty() -> Unit
                    else -> {
                        val ls = rememberLazyListState()
                        LazyColumn(Modifier.weight(1f, fill = false).keepFling().edgeFade(ls), ls) {
                        items(list, key = { (if (it.project) "p:" else "g:") + it.name }) { m ->
                            MacroRow(m, { edit(m) }, { delete(m) }) {
                                if (!m.needsArgs) { model.open = false; send(macroRun(m, null, "")) }
                                else asking = m
                            }
                        }
                    }
                    }
                }
            }
        }
    }
    model.draft?.let { d -> MacroEdit(d, confirm, strings, onDismiss = { model.draft = null }) { done ->
        model.draft = null
        send(buildJsonObject {
            put("type", "prompt_save"); put("scope", done.scope); put("name", done.name.trim()); put("description", done.description)
            put("hint", done.hint); put("body", done.body); done.oldName?.let { put("oldName", it) }
        })
    } }
    asking?.let { m ->
        MacroArgs(m, onDismiss = { asking = null }) { argv, args ->
            asking = null
            model.open = false
            send(macroRun(m, argv, args))
        }
    }
}

@Composable
private fun MacroRow(m: Macro, onEdit: () -> Unit, onDelete: () -> Unit, onClick: () -> Unit) {
    val c = Pi.colors
    val proj = stringResource(R.string.prov_project)
    Row(
        Modifier.fillMaxWidth().pressable("/${m.name}", onClick).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(painterResource(R.drawable.ic_terminal), null, Modifier.size(20.dp), tint = c.dim)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("/${m.name}", style = MonoData.copy(fontSize = 14.sp, lineHeight = 18.sp), fontWeight = FontWeight.SemiBold, color = c.ink)
            val hint = listOfNotNull(m.description.ifEmpty { null }, if (m.project) proj else null).joinToString("  ·  ")
            if (hint.isNotEmpty()) Text(hint, style = MaterialTheme.typography.bodySmall, color = c.faint, maxLines = 2,
                overflow = TextOverflow.Ellipsis)
        }
        var menu by remember { mutableStateOf(false) }
        Box {
            Box(Modifier.clip(CircleShape).pressable(stringResource(R.string.rs_edit_macro)) { menu = true }.padding(6.dp)) {
                Icon(painterResource(R.drawable.ic_more_vert), null, Modifier.size(20.dp), tint = c.dim)
            }
            DropdownMenu(menu, { menu = false }, containerColor = c.surface) {
                DropdownMenuItem({ Text(stringResource(R.string.rs_edit_macro), color = c.ink) }, { menu = false; onEdit() },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_pen), null, tint = c.dim) })
                DropdownMenuItem({ Text(stringResource(R.string.ag_delete_lbl), color = c.coral) }, { menu = false; onDelete() },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_remove), null, tint = c.coral) })
            }
        }
    }
}

/** With a project open, where it lives is chosen: it changes who sees it (web: newMacro). */
@Composable
private fun NewMacroRow(project: Boolean, onPick: (String) -> Unit) {
    val c = Pi.colors
    var menu by remember { mutableStateOf(false) }
    val label = stringResource(R.string.rs_new_macro)
    Box {
        Row(Modifier.fillMaxWidth().pressable(label) { if (project) menu = true else onPick("global") }.padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(painterResource(R.drawable.ic_add), null, Modifier.size(20.dp), tint = c.dim)
            Text(label, style = MaterialTheme.typography.bodyMedium, color = c.ink)
        }
        DropdownMenu(menu, { menu = false }, containerColor = c.surface) {
            DropdownMenuItem({ Text(stringResource(R.string.prov_global), color = c.ink) }, { menu = false; onPick("global") },
                leadingIcon = { Icon(painterResource(R.drawable.ic_public), null, tint = c.dim) })
            DropdownMenuItem({ Text(stringResource(R.string.prov_project), color = c.ink) }, { menu = false; onPick("project") },
                leadingIcon = { Icon(painterResource(R.drawable.ic_folder), null, tint = c.dim) })
        }
    }
}

/** Name, description, argument hint and body; the check saves (web: macroedit). */
@Composable
private fun MacroEdit(start: MacroDraft, confirm: (Confirm) -> Unit, strings: (Int) -> String, onDismiss: () -> Unit, onSave: (MacroDraft) -> Unit) {
    val c = Pi.colors
    var d by remember(start) { mutableStateOf(start) }
    val valid = d.name.isNotBlank() && d.body.isNotBlank()
    val back = {
        if (d != start) confirm(Confirm(strings(R.string.ag_discard_q), ok = strings(R.string.ag_yes), onOk = onDismiss)) else onDismiss()
    }
    FullSheet(back) {
        val close = LocalSheetClose.current
        val leave = { if (d != start) confirm(Confirm(strings(R.string.ag_discard_q), ok = strings(R.string.ag_yes), onOk = close)) else close() }
        BackHandler { leave() }
        BackBar(leave) {
            Text(stringResource(if (start.oldName == null) R.string.rs_new_macro else R.string.rs_edit_macro), Modifier.weight(1f),
                fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.ink, maxLines = 1)
            if (valid) Box(Modifier.clip(CircleShape).background(c.amber).pressable(stringResource(R.string.set_confirm)) { onSave(d) }.padding(7.dp)) {
                Icon(painterResource(R.drawable.ic_check), null, Modifier.size(20.dp), tint = c.onAmber)
            }
        }
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll).padding(start = 16.dp, end = 16.dp, bottom = 22.dp)) {
            Head(stringResource(if (d.scope == "project") R.string.prov_project else R.string.prov_global))
            Field(stringResource(R.string.rs_macro_name), d.name) { d = d.copy(name = it) }
            Field(stringResource(R.string.rs_skill_desc), d.description) { d = d.copy(description = it) }
            Field(stringResource(R.string.rs_macro_hint), d.hint) { d = d.copy(hint = it) }
            Field(stringResource(R.string.rs_skill_body), d.body, lines = 10) { d = d.copy(body = it) }
        }
    }
}

/** One box, or one per slot with its name (web: runMacro). */
@Composable
private fun MacroArgs(m: Macro, onDismiss: () -> Unit, onOk: (List<String>?, String) -> Unit) {
    val c = Pi.colors
    val names = if (m.oneBox) listOf(m.hint) else m.slotNames()
    val values = remember(m) { mutableStateListOf(*Array(names.size) { "" }) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Dialog(onDismiss) {
        val shape = RoundedCornerShape(18.dp)
        Column(
            Modifier.fillMaxWidth().clip(shape).background(c.surface).border(1.dp, c.rule, shape).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("/${m.name}", style = MonoData.copy(fontSize = 15.sp), fontWeight = FontWeight.SemiBold, color = c.ink)
            names.forEachIndexed { i, label ->
                if (!m.oneBox) Text(label, style = MaterialTheme.typography.labelMedium, color = c.dim)
                val fs = RoundedCornerShape(10.dp)
                BasicTextField(
                    values[i], { values[i] = it },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = c.ink), cursorBrush = SolidColor(c.amber),
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().then(if (i == 0) Modifier.focusRequester(focus) else Modifier)
                        .clip(fs).background(c.raise).border(1.dp, c.rule, fs).padding(horizontal = 12.dp, vertical = 10.dp),
                    decorationBox = { inner ->
                        Box {
                            if (values[i].isEmpty() && m.oneBox && label.isNotEmpty()) Text(label, style = MaterialTheme.typography.bodyMedium, color = c.faint)
                            inner()
                        }
                    },
                )
            }
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(stringResource(R.string.ask_cancel), false, Modifier.weight(1f), onDismiss)
                Pill(stringResource(R.string.quiz_send), true, Modifier.weight(1f)) {
                    if (m.oneBox) onOk(null, values[0]) else onOk(values.toList(), "")
                }
            }
        }
    }
}

@Composable
private fun Pill(text: String, primary: Boolean, modifier: Modifier, onClick: () -> Unit) {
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
