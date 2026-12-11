package com.jotapeveloper.piremote.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.jotapeveloper.piremote.protocol.bool
import com.jotapeveloper.piremote.protocol.long
import com.jotapeveloper.piremote.protocol.str
import com.jotapeveloper.piremote.ui.chat.pressable
import com.jotapeveloper.piremote.ui.composer.Confirm
import com.jotapeveloper.piremote.ui.theme.MonoData
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.serialization.json.JsonObject

/**
 * Skills (toggle, edit, delete) and extensions (read only) of one scope
 * (web: resglobal / resproj). Package skills are read only too.
 */
@Composable
internal fun ResPage(a: SettingsAccess, scope: String, go: (AgentPage) -> Unit) {
    val c = Pi.colors
    var skills by remember { mutableStateOf<List<JsonObject>?>(null) }
    var exts by remember { mutableStateOf<List<JsonObject>?>(null) }
    var gen by remember { mutableIntStateOf(0) }
    // the switch moves at once; the list that comes back confirms it
    val flipped = remember { mutableStateMapOf<String, Boolean>() }
    LaunchedEffect(gen) {
        runCatching { a.request("skills_list", mapOf("scope" to scope)) }.getOrNull()?.let { skills = it.objs("skills"); flipped.clear() }
    }
    LaunchedEffect(Unit) { runCatching { a.request("extensions_list", mapOf("scope" to scope)) }.getOrNull()?.let { exts = it.objs("extensions") } }

    Head(stringResource(R.string.rs_skills))
    PickRow(R.drawable.ic_add, stringResource(R.string.rs_add_skill)) { go(AgentPage.SkillEdit(scope, null)) }
    when {
        skills == null -> Loading()
        skills!!.isEmpty() -> Help(stringResource(R.string.rs_no_skills))
        else -> skills!!.forEach { s ->
            val dir = s.str("dir").orEmpty()
            val pkg = s.str("source") == "package"
            val extra = s.long("extra")?.takeIf { it > 0 && !pkg }
            val sub = listOfNotNull(s.str("description")?.ifEmpty { null },
                extra?.let { stringResource(R.string.rs_extra_files, it.toString()) }).joinToString("  ·  ")
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(10.dp))
                .then(if (pkg) Modifier else Modifier.pressable(s.str("name").orEmpty()) { go(AgentPage.SkillEdit(scope, s)) })
                .padding(start = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    NameBadge(s.str("name").orEmpty(), if (pkg) s.str("pkg") else null)
                    if (sub.isNotEmpty()) Text(sub, fontSize = 12.sp, color = c.dim, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                if (!pkg) {
                    val on = flipped[dir] ?: s.bool("enabled")
                    Switch(on, { v ->
                        flipped[dir] = v
                        a.send(msg("skill_toggle", "scope" to scope, "dir" to dir, "enabled" to v)); gen++
                    }, colors = SwitchDefaults.colors(checkedThumbColor = c.onAmber, checkedTrackColor = c.amber,
                        uncheckedThumbColor = c.dim, uncheckedTrackColor = c.panel, uncheckedBorderColor = c.rule))
                    Box(Modifier.clip(CircleShape).pressable(stringResource(R.string.ag_delete_lbl)) {
                        // the row says "delete"; that it takes the whole folder goes in the dialog
                        a.confirm(Confirm(a.strings(R.string.rs_delete_skill_q).format(s.str("name").orEmpty()), a.strings(R.string.rs_delete_skill_b),
                            a.strings(R.string.ag_delete_lbl), onOk = { a.send(msg("skill_delete", "scope" to scope, "dir" to dir)); gen++ }))
                    }.padding(10.dp)) { Icon(painterResource(R.drawable.ic_remove), null, Modifier.size(20.dp), tint = c.dim) }
                }
            }
        }
    }
    Divider()
    Head(stringResource(R.string.rs_extensions))
    when {
        exts == null -> Loading()
        exts!!.isEmpty() -> Help(stringResource(R.string.rs_no_extensions))
        else -> exts!!.forEach { x ->
            val pkg = x.str("source") == "package"
            val missing = x.bool("missing")
            val name = x.str("name").orEmpty()
            // the badge only when it says something: "@a/pi-x" next to "pi-x" repeats
            val badge = x.str("pkg")?.takeIf { pkg && it.substringAfterLast('/') != name }
            val sub = when {
                missing -> stringResource(R.string.rs_pkg_missing)
                pkg -> x.str("rel") ?: x.str("pkg").orEmpty()
                else -> Paths.tilde(x.str("path").orEmpty(), a.state.home)
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp)) {
                NameBadge(name, badge)
                Text(sub, style = MonoData.copy(fontSize = 13.sp), color = if (missing) c.coral else c.faint, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun NameBadge(name: String, badge: String?) {
    val c = Pi.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(name, Modifier.weight(1f, fill = false), fontSize = 14.sp, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        badge?.let {
            Text(it, Modifier.clip(RoundedCornerShape(6.dp)).background(c.raise).padding(horizontal = 6.dp, vertical = 1.dp),
                style = MonoData.copy(fontSize = 13.sp), fontWeight = FontWeight.Medium, color = c.dim, maxLines = 1)
        }
    }
}

/** pi's rules for a skill name: 1-64, no slashes, no leading dot. */
private fun skillValid(name: String, desc: String): Boolean {
    val n = name.trim()
    return n.isNotEmpty() && n.length <= 64 && '/' !in n && '\\' !in n && !n.startsWith(".") && desc.length <= 1024
}

@Composable
internal fun SkillEditPage(a: SettingsAccess, p: AgentPage.SkillEdit, back: () -> Unit) {
    val s = p.skill
    val name0 = s?.str("name").orEmpty()
    val desc0 = s?.str("description").orEmpty()
    val body0 = s?.str("body").orEmpty()
    var name by remember(p) { mutableStateOf(name0) }
    var desc by remember(p) { mutableStateOf(desc0) }
    var body by remember(p) { mutableStateOf(body0) }
    val dirty = name.trim() != name0 || desc.trim() != desc0 || body != body0
    Ok(if (skillValid(name, desc) && dirty) ({
        a.confirmRestart(a.strings(R.string.ag_confirm_changes), a.strings(R.string.rs_skill_apply_restart), a.strings(R.string.set_confirm)) {
            a.send(msg("skill_save", "scope" to p.scope, "name" to name.trim(), "description" to desc.trim(), "body" to body,
                "oldDir" to s?.str("dir")))
            back()
        }
    }) else null)
    Head(stringResource(if (p.scope == "project") R.string.ag_prov_project else R.string.ag_prov_global))
    Field(stringResource(R.string.rs_skill_name), name) { name = it }
    Field(stringResource(R.string.rs_skill_desc), desc) { desc = it }
    Field(stringResource(R.string.rs_skill_body), body, lines = 12) { body = it }
}
