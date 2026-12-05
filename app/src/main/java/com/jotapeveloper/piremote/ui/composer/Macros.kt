package com.jotapeveloper.piremote.ui.composer

import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material3.rememberModalBottomSheetState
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

@Stable
class MacroModel {
    /** Null until the bridge answers. */
    var list by mutableStateOf<List<Macro>?>(null)
    var open by mutableStateOf(false)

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
fun MacroSheet(model: MacroModel, send: (JsonObject) -> Boolean) {
    val c = Pi.colors
    var asking by remember { mutableStateOf<Macro?>(null) }
    if (model.open) {
        val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet({ model.open = false }, sheetState = sheet, containerColor = c.surface,
            dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(c.rule)) }) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
                Text(stringResource(R.string.pm_macros), Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = c.ink)
                val list = model.list
                when {
                    list == null -> Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(22.dp), color = c.amber, strokeWidth = 2.dp)
                    }
                    list.isEmpty() -> Text("—", Modifier.padding(horizontal = 20.dp, vertical = 16.dp), color = c.faint)
                    else -> {
                        val ls = rememberLazyListState()
                        LazyColumn(Modifier.weight(1f, fill = false).keepFling().edgeFade(ls), ls) {
                        items(list, key = { (if (it.project) "p:" else "g:") + it.name }) { m ->
                            MacroRow(m) {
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
    asking?.let { m ->
        MacroArgs(m, onDismiss = { asking = null }) { argv, args ->
            asking = null
            model.open = false
            send(macroRun(m, argv, args))
        }
    }
}

@Composable
private fun MacroRow(m: Macro, onClick: () -> Unit) {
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
