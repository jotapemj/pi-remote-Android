package com.jotapeveloper.piremote.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.logic.CompDraft
import com.jotapeveloper.piremote.logic.Compaction
import com.jotapeveloper.piremote.logic.Paths
import com.jotapeveloper.piremote.logic.kilo
import com.jotapeveloper.piremote.protocol.arr
import com.jotapeveloper.piremote.protocol.bool
import com.jotapeveloper.piremote.protocol.long
import com.jotapeveloper.piremote.protocol.obj
import com.jotapeveloper.piremote.protocol.str
import com.jotapeveloper.piremote.ui.chat.pressable
import com.jotapeveloper.piremote.ui.composer.Confirm
import com.jotapeveloper.piremote.ui.theme.MonoData
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/** The agent's pages; the ones with data carry it. */
sealed interface AgentPage {
    data object Home : AgentPage
    data object Global : AgentPage
    data object ModelList : AgentPage
    data object DefThink : AgentPage
    data object Compaction : AgentPage
    data object Prefs : AgentPage
    data class Pref1(val key: String, val list: String) : AgentPage
    data class Instr(val scope: String) : AgentPage
    data class InstrEdit(val scope: String, val file: JsonObject) : AgentPage
    data object ProjSet : AgentPage
    data object ProjModel : AgentPage
    data object ProjThink : AgentPage
    data object Providers : AgentPage
    data class ProvEdit(val id: String?) : AgentPage
    data object ProvApi : AgentPage
    data object Models : AgentPage
    data class ModelEdit(val m: JsonObject) : AgentPage
    data object ModelThink : AgentPage
    data class ThinkMap(val m: JsonObject) : AgentPage
    data object ModelAdd : AgentPage
    data object ProvPick : AgentPage
    data class Res(val scope: String) : AgentPage
    data class SkillEdit(val scope: String, val skill: JsonObject?) : AgentPage
    data object Store : AgentPage
    data class Readme(val pkg: JsonObject) : AgentPage
}

/** A page's save action: the check in the title bar, and "discard?" on back. */
class OkSlot {
    var action by mutableStateOf<(() -> Unit)?>(null)
    /** Whose check it is: pages cross during the turn, the leaving one clears only its own. */
    var owner: Any? = null
}

val LocalOk = staticCompositionLocalOf { OkSlot() }

/** Shows the check while [action] is set; gone when the page leaves. */
@Composable
internal fun Ok(action: (() -> Unit)?) {
    val slot = LocalOk.current
    val me = remember { Any() }
    SideEffect { slot.owner = me; slot.action = action }
    DisposableEffect(Unit) { onDispose { if (slot.owner === me) { slot.owner = null; slot.action = null } } }
}

/** Lists the pages share, asked once per sheet (web: models, thinkLevels, provList). */
class AgentCache {
    var models by mutableStateOf<List<JsonObject>?>(null)
    var levels by mutableStateOf<List<String>?>(null)
    var providers by mutableStateOf<List<JsonObject>?>(null)
    var defThink by mutableStateOf<String?>(null)
    val store = StoreModel()
}

/** Forms that span pages: model edit with its reasoning, model add with its provider, project settings, provider with its API. */
class AgentForms {
    var thinkStaged by mutableStateOf<String?>(null)        // "" = use global
    var modelThinking by mutableStateOf<String?>(null)      // what is saved; null = not asked yet
    var addProvider by mutableStateOf("")
    var proj by mutableStateOf<ProjDraft?>(null)
    var projRef: ProjDraft? = null
    var projKey: String? = null
    var provApi by mutableStateOf("openai-completions")
}

data class ProjDraft(val provider: String?, val model: String?, val thinking: String?)

private val PI_APIS = listOf(
    "openai-completions", "openai-responses", "openai-codex-responses", "azure-openai-responses", "anthropic-messages",
    "google-generative-ai", "google-vertex", "mistral-conversations", "bedrock-converse-stream", "pi-messages",
)

internal fun JsonObject.strList(k: String) = arr(k).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
internal fun JsonObject.objs(k: String) = arr(k).orEmpty().mapNotNull { it as? JsonObject }

@Composable
fun agentTitle(p: AgentPage): String = stringResource(when (p) {
    AgentPage.Home -> R.string.set_pi_agent_settings
    AgentPage.Global -> R.string.ag_global_settings
    AgentPage.ModelList, AgentPage.ProjModel -> R.string.ag_model
    AgentPage.DefThink -> R.string.ag_default_reasoning
    AgentPage.Compaction -> R.string.ag_context_comp
    AgentPage.Prefs -> R.string.ag_agent_behaviour
    is AgentPage.Pref1 -> when (p.key) { "steeringMode" -> R.string.ag_steering_mode; "followUpMode" -> R.string.ag_follow_up_mode; else -> R.string.ag_transport }
    is AgentPage.Instr, is AgentPage.InstrEdit -> R.string.ag_instructions
    AgentPage.ProjSet -> R.string.ag_project_settings
    AgentPage.ProjThink -> R.string.ag_reasoning
    AgentPage.Providers -> R.string.ag_providers
    is AgentPage.ProvEdit -> if (p.id == null) R.string.ag_add_provider else R.string.ag_provider_edit
    AgentPage.ProvApi -> R.string.ag_api_type
    AgentPage.Models -> R.string.ag_models
    is AgentPage.ModelEdit -> R.string.ag_edit_model
    AgentPage.ModelThink -> R.string.ag_model_reasoning
    is AgentPage.ThinkMap -> R.string.ag_thinking_map
    AgentPage.ModelAdd -> R.string.ag_add_model
    AgentPage.ProvPick -> R.string.ag_provider
    is AgentPage.Res -> R.string.rs_resources
    is AgentPage.SkillEdit -> if (p.skill == null) R.string.rs_add_skill else R.string.rs_edit_skill
    AgentPage.Store -> R.string.rs_store_packages
    is AgentPage.Readme -> R.string.rs_readme
}).replaceFirstChar { it.titlecase() }

/** Everything under "pi agent settings". */
@Composable
fun AgentPages(p: AgentPage, a: SettingsAccess, cache: AgentCache, forms: AgentForms, go: (AgentPage) -> Unit, back: () -> Unit) {
    val scope = rememberCoroutineScope()
    // the lists, asked when a page needs them
    suspend fun ask(type: String, fields: Map<String, Any?> = emptyMap()) = runCatching { a.request(type, fields) }.getOrNull()
    val needModels = p in listOf(AgentPage.ModelList, AgentPage.Models, AgentPage.ProjModel, AgentPage.ProjSet)
    LaunchedEffect(needModels) { if (needModels && cache.models == null) ask("get_available_models")?.let { cache.models = it.objs("models") } }
    val needLevels = p in listOf(AgentPage.DefThink, AgentPage.ModelThink, AgentPage.ProjThink)
    LaunchedEffect(needLevels) { if (needLevels && cache.levels == null) ask("get_available_thinking_levels")?.let { cache.levels = it.strList("levels") } }
    val needProv = p == AgentPage.Providers || p == AgentPage.ModelAdd || p == AgentPage.ProvPick || p is AgentPage.ProvEdit
    LaunchedEffect(p) { if (needProv) ask("providers_get")?.let { d -> cache.providers = d.objs("providers") } }
    LaunchedEffect(p == AgentPage.Global) { if (p == AgentPage.Global && cache.defThink == null) ask("thinking_default_get")?.let { cache.defThink = it.str("level").orEmpty() } }

    val s = a.state.raw
    when (p) {
        AgentPage.Home -> {
            PickRow(R.drawable.ic_public, stringResource(R.string.ag_global_settings), chevron = true) { go(AgentPage.Global) }
            if (!s.str("cwd").isNullOrEmpty()) PickRow(R.drawable.ic_folder, stringResource(R.string.ag_project_settings), chevron = true) { go(AgentPage.ProjSet) }
            PickRow(R.drawable.ic_package, stringResource(R.string.ag_providers), chevron = true) { go(AgentPage.Providers) }
            PickRow(R.drawable.ic_chip, stringResource(R.string.ag_models), chevron = true) { go(AgentPage.Models) }
            PickRow(R.drawable.ic_archive, stringResource(R.string.rs_store_packages), chevron = true) { go(AgentPage.Store) }
        }
        AgentPage.Global -> {
            PickRow(R.drawable.ic_chip, stringResource(R.string.ag_model), value = s.str("model"), chevron = true) { go(AgentPage.ModelList) }
            PickRow(R.drawable.ic_think_o, stringResource(R.string.ag_default_reasoning), value = cache.defThink?.ifEmpty { null }, chevron = true) { go(AgentPage.DefThink) }
            // context sits next to the model on purpose: the summary budget is capped by maxTokens
            PickRow(R.drawable.ic_stats, stringResource(R.string.ag_context_comp), chevron = true) { go(AgentPage.Compaction) }
            PickRow(R.drawable.ic_settings, stringResource(R.string.ag_agent_behaviour), chevron = true) { go(AgentPage.Prefs) }
            PickRow(R.drawable.ic_package, stringResource(R.string.rs_resources), chevron = true) { go(AgentPage.Res("global")) }
            PickRow(R.drawable.ic_read, stringResource(R.string.ag_instructions), chevron = true) { go(AgentPage.Instr("global")) }
        }
        AgentPage.ModelList -> ModelChoice(a, cache.models, selected = { it.str("provider") == s.str("modelProvider") && it.str("id") == s.str("modelId") }) { m ->
            a.send(msg("set_model", "provider" to m.str("provider"), "modelId" to m.str("id")))
        }
        AgentPage.DefThink -> LevelChoice(cache.levels, s.str("thinking"), cache.defThink.orEmpty(), help = true) { l ->
            cache.defThink = l
            // "use pi's": the key goes and pi falls back to its own default
            a.send(buildJsonObject { put("type", "thinking_default_save"); if (l.isEmpty()) put("level", JsonNull) else put("level", l) })
            back()
        }
        AgentPage.Compaction -> CompactionPage(a, back)
        AgentPage.Prefs -> PrefsPage(a, go)
        is AgentPage.Pref1 -> Pref1Page(a, p, back)
        is AgentPage.Instr -> InstrPage(a, p.scope, go)
        is AgentPage.InstrEdit -> InstrEditPage(a, p, back)
        AgentPage.ProjSet -> ProjSetPage(a, cache, forms, go)
        AgentPage.ProjModel -> {
            val d = forms.proj ?: return
            GlobalRow(d.model == null) { forms.proj = d.copy(provider = null, model = null); back() }
            ModelChoice(a, cache.models, selected = { it.str("provider") == d.provider && it.str("id") == d.model }) { m ->
                forms.proj = d.copy(provider = m.str("provider"), model = m.str("id")); back()
            }
        }
        AgentPage.ProjThink -> {
            val d = forms.proj ?: return
            LevelChoice(cache.levels, s.str("thinking"), d.thinking.orEmpty(), help = false) { l -> forms.proj = d.copy(thinking = l.ifEmpty { null }); back() }
        }
        AgentPage.Providers -> {
            PickRow(R.drawable.ic_add, stringResource(R.string.ag_add_provider)) { forms.provApi = "openai-completions"; go(AgentPage.ProvEdit(null)) }
            cache.providers?.forEach { pv ->
                val base = pv.str("baseUrl").orEmpty()
                val ms = pv.strList("models")
                PickRow(null, pv.str("id").orEmpty(), hint = base + if (ms.isNotEmpty()) "  ·  " + ms.joinToString(", ") else "", chevron = true,
                    tint = if (base.isEmpty()) Pi.colors.faint else null, down = a.state.providerDown(pv.str("id"))) {
                    forms.provApi = pv.str("api") ?: "openai-completions"; go(AgentPage.ProvEdit(pv.str("id")))
                }
            } ?: Loading()
        }
        is AgentPage.ProvEdit -> ProvEditPage(a, cache, forms, p.id, go)
        AgentPage.ProvApi -> {
            val list = if (forms.provApi in PI_APIS) PI_APIS else listOf(forms.provApi) + PI_APIS
            list.forEach { api -> ChoiceRow(api, api == forms.provApi) { forms.provApi = api; back() } }
        }
        AgentPage.Models -> ModelsPage(a, cache, forms, go)
        is AgentPage.ModelEdit -> ModelEditPage(a, forms, p.m, go, back)
        AgentPage.ModelThink -> LevelChoice(cache.levels, s.str("thinking"), forms.thinkStaged.orEmpty(), help = true) { l -> forms.thinkStaged = l; back() }
        is AgentPage.ThinkMap -> ThinkMapPage(a, p.m, back)
        AgentPage.ModelAdd -> ModelAddPage(a, cache, forms, go, back)
        is AgentPage.Res -> ResPage(a, p.scope, go)
        is AgentPage.SkillEdit -> SkillEditPage(a, p, back)
        AgentPage.Store -> StorePage(a, cache.store, go)
        is AgentPage.Readme -> ReadmePage(a, p.pkg)
        AgentPage.ProvPick -> cache.providers?.forEach { pv ->
            val id = pv.str("id").orEmpty()
            ChoiceRow(id, id == forms.addProvider, down = a.state.providerDown(id)) { forms.addProvider = id; back() }
        } ?: Loading()
    }
}

@Composable
internal fun Loading() = Text(stringResource(R.string.ag_loading_models), Modifier.padding(6.dp), fontSize = 13.sp, color = Pi.colors.dim)

@Composable
internal fun Help(t: String) = Text(t, Modifier.padding(horizontal = 6.dp, vertical = 8.dp), fontSize = 12.sp, lineHeight = 17.sp, color = Pi.colors.faint)

@Composable
internal fun Warn(t: String) = Text(t, Modifier.padding(6.dp), fontSize = 13.sp, color = Pi.colors.coral)

@Composable
internal fun Head(t: String, modifier: Modifier = Modifier) = Text(t, modifier.padding(start = 6.dp, top = 4.dp, bottom = 8.dp), fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Pi.colors.dim)

@Composable
private fun GlobalRow(on: Boolean, pick: () -> Unit) = ChoiceRow(stringResource(R.string.ag_use_global), on) { if (!on) pick() }

@Composable
private fun ModelChoice(a: SettingsAccess, models: List<JsonObject>?, selected: (JsonObject) -> Boolean, pick: (JsonObject) -> Unit) {
    val c = Pi.colors
    models ?: return Loading()
    models.forEach { m ->
        val on = selected(m)
        val name = m.str("name") ?: m.str("id").orEmpty()
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(10.dp)).pressable { if (!on) a.modelGuard(m.str("provider"), name) { pick(m) } }.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(22.dp)) { if (on) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(22.dp), tint = c.amber) }
            Column(Modifier.weight(1f)) {
                Text(name, fontSize = 14.sp, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                m.long("contextWindow")?.let { Text(kilo(it.toInt()) + " ctx", style = MonoData.copy(fontSize = 13.sp), color = c.faint) }
            }
            if (a.state.providerDown(m.str("provider"))) DownDot()
        }
    }
}

/** "Use global" (empty) plus pi's levels; the session's one while they load. */
@Composable
private fun LevelChoice(levels: List<String>?, session: String?, current: String, help: Boolean, pick: (String) -> Unit) {
    val list = levels ?: listOfNotNull(session)
    if (list.isEmpty()) return Loading()
    GlobalRow(current.isEmpty()) { pick("") }
    list.forEach { l -> ChoiceRow(l, l == current) { if (l != current) pick(l) } }
    if (help) Help(stringResource(R.string.set_apply_restart))
}

// --- fields (web: .mfield)

@Composable
internal fun Field(label: String, value: String, number: Boolean = false, readOnly: Boolean = false, lines: Int = 1, prose: Boolean = false,
                   mono: Boolean = false, onChange: (String) -> Unit = {}) {
    val c = Pi.colors
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth().padding(vertical = 5.dp), readOnly = readOnly, label = { Text(label) },
        singleLine = lines == 1, minLines = lines,
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        textStyle = if ((lines > 1 && !prose) || mono) MonoData.copy(fontSize = 13.sp, lineHeight = 19.sp, color = c.ink) else androidx.compose.material3.LocalTextStyle.current.copy(fontSize = 14.sp, color = if (readOnly) c.dim else c.ink),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.amber, unfocusedBorderColor = c.rule, focusedLabelColor = c.amber,
            unfocusedLabelColor = c.dim, cursorColor = c.amber, focusedContainerColor = c.panel, unfocusedContainerColor = c.panel))
}

/** A menu row with field chrome, among the fields (web: .mfield.sel). */
@Composable
internal fun FieldPick(label: String, value: String?, mono: Boolean = false, onClick: () -> Unit) {
    val c = Pi.colors
    val shape = RoundedCornerShape(4.dp)
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).heightIn(min = 56.dp).tapCard(shape, c.panel, label, onClick = onClick)
        .padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 14.sp, color = c.ink)
        value?.let { Text("  $it", Modifier.weight(1f), style = if (mono) MonoData.copy(fontSize = 14.sp) else androidx.compose.material3.LocalTextStyle.current.copy(fontSize = 14.sp),
            color = if (mono) c.ink else c.faint, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            ?: Box(Modifier.weight(1f))
        Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(18.dp), tint = c.faint)
    }
}

@Composable
internal fun SwitchRow(label: String, on: Boolean, enabled: Boolean = true, onToggle: (Boolean) -> Unit) {
    val c = Pi.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 14.sp, color = c.ink)
        Switch(on, onToggle, enabled = enabled, colors = SwitchDefaults.colors(checkedThumbColor = c.onAmber, checkedTrackColor = c.amber,
            uncheckedThumbColor = c.dim, uncheckedTrackColor = c.panel, uncheckedBorderColor = c.rule))
    }
}

private fun SettingsAccess.saveConfirm(title: Int, body: Int, run: () -> Unit) =
    confirmRestart(strings(title), strings(body), strings(R.string.set_confirm), run)

// --- context / compaction

@Composable
private fun CompactionPage(a: SettingsAccess, back: () -> Unit) {
    val c = Pi.colors
    var got by remember { mutableStateOf<Result<JsonObject>?>(null) }
    LaunchedEffect(Unit) { got = runCatching { a.request("compaction_get", emptyMap()) } }
    val d = got?.getOrNull()
    val err = got?.exceptionOrNull()?.message ?: d?.str("error")
    if (err != null) return Warn(err)
    if (d == null) return Loading()
    // the effective one: the (trusted) project over global over defaults
    val df = d.obj("defaults"); val g = d.obj("global"); val pj = d.obj("project")
    fun pick(k: String): JsonElement? = pj?.get(k) ?: g?.get(k) ?: df?.get(k)
    val orig = remember(d) {
        CompDraft((pick("enabled") as? JsonPrimitive)?.contentOrNull == "true",
            (pick("reserveTokens") as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 16384,
            (pick("keepRecentTokens") as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 20000)
    }
    var draft by remember(d) { mutableStateOf(orig) }
    val window = d.long("window")?.toInt() ?: 0
    val maxTok = d.long("maxTokens")?.toInt() ?: 0
    val comp = remember(d) { Compaction(window, maxTok, orig) }
    Ok(if (draft != orig) ({
        a.confirmRestart(a.strings(R.string.ag_confirm_changes), a.strings(R.string.ag_compaction_b), a.strings(R.string.set_confirm)) {
            a.send(buildJsonObject {
                put("type", "compaction_save")
                put("compaction", buildJsonObject { put("enabled", draft.enabled); put("reserveTokens", draft.reserve); put("keepRecentTokens", draft.keepRecent) })
            })
            back()
        }
    }) else null)
    SwitchCard(stringResource(R.string.ag_auto_compact), draft.enabled) { draft = draft.copy(enabled = it) }
    val foot = @Composable { Help(stringResource(R.string.ag_model_reasoning).replaceFirstChar { it.titlecase() } + ": " + (a.state.raw.str("thinking") ?: "-")) }
    // no model known: no limits to work out; say so instead of hiding the sliders
    if (window <= 0 || maxTok <= 0) { Warn(stringResource(R.string.ag_loading_models)); foot(); return }
    val dim = if (draft.enabled) 1f else 0.4f
    Column(Modifier.fillMaxWidth().then(Modifier.padding(top = 6.dp)).let { if (draft.enabled) it else it }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // presets move only the recent context; the reserve goes to the knee
        val which = comp.which(draft)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Compaction.Preset.AGGRESSIVE to R.string.ag_preset_aggr, Compaction.Preset.BALANCED to R.string.ag_preset_bal,
                Compaction.Preset.CONSERVATIVE to R.string.ag_preset_cons).forEach { (pr, label) ->
                val on = pr == which
                val shape = RoundedCornerShape(999.dp)
                val bg by androidx.compose.animation.animateColorAsState(if (on) c.amber else c.raise, androidx.compose.animation.core.tween(220), label = "bg")
                val ink by androidx.compose.animation.animateColorAsState(if (on) c.onAmber else c.ink, androidx.compose.animation.core.tween(220), label = "ink")
                Box(Modifier.weight(1f).tapCard(shape, bg, stringResource(label)) {
                    if (draft.enabled) draft = comp.clamp(draft.copy(reserve = comp.knee, keepRecent = comp.presetKeep(pr)))
                }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(label), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = ink.copy(alpha = dim))
                }
            }
        }
        TokenSlider(stringResource(R.string.ag_reserve_label), draft.reserve, Compaction.MIN_RESERVE, comp.maxReserve, draft.enabled) {
            draft = comp.clamp(draft.copy(reserve = it))
        }
        Help(stringResource(R.string.ag_reserve_help))
        Text(stringResource(R.string.ag_summary_budget) + ": " + kilo(comp.summary(draft.reserve)), Modifier.padding(horizontal = 6.dp),
            style = MonoData.copy(fontSize = 12.sp), color = c.dim)
        TokenSlider(stringResource(R.string.ag_keep_recent_label), draft.keepRecent, Compaction.MIN_KEEP, comp.maxKeep(draft.reserve), draft.enabled) {
            draft = comp.clamp(draft.copy(keepRecent = it))
        }
        Help(stringResource(R.string.ag_keep_recent_help))
        // how the window is shared: work | recent | summary | reserve
        val seg = listOf(
            Triple(R.string.ag_cycle_work, comp.cycle(draft.reserve, draft.keepRecent), c.mint),
            Triple(R.string.ag_keep_recent_label, draft.keepRecent, c.amber),
            Triple(R.string.ag_summary_budget, comp.summary(draft.reserve), c.dim),
            Triple(R.string.ag_reserve_label, draft.reserve, c.coral),
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(c.panel)) {
            seg.forEach { (_, v, col) -> if (v > 0) Box(Modifier.weight(v.toFloat()).height(10.dp).background(col.copy(alpha = dim))) }
            val rest = window - seg.sumOf { it.second }
            if (rest > 0) Box(Modifier.weight(rest.toFloat()).height(10.dp))
        }
        seg.forEach { (label, v, col) ->
            Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(col))
                Text(stringResource(label), fontSize = 12.sp, color = c.dim)
                Text(kilo(v), style = MonoData.copy(fontSize = 12.sp), fontWeight = FontWeight.SemiBold, color = c.ink)
            }
        }
    }
    foot()
}

@Composable
private fun TokenSlider(label: String, value: Int, lo: Int, hi: Int, enabled: Boolean, onChange: (Int) -> Unit) {
    val c = Pi.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), fontSize = 14.sp, color = c.ink)
            Text(value.toString(), style = MonoData.copy(fontSize = 13.sp), color = c.ink)
        }
        Slider(value.toFloat(), { onChange(Math.round(it)) }, enabled = enabled, valueRange = lo.toFloat()..maxOf(lo + 1, hi).toFloat(),
            colors = SliderDefaults.colors(thumbColor = c.amber, activeTrackColor = c.amber, inactiveTrackColor = c.rule))
    }
}

// --- agent behaviour

@Composable
private fun prefLabel(v: String?) = when (v) {
    "one-at-a-time" -> stringResource(R.string.ag_mode_one); "all" -> stringResource(R.string.ag_mode_all); else -> v.orEmpty()
}

@Composable
private fun PrefsPage(a: SettingsAccess, go: (AgentPage) -> Unit) {
    var d by remember { mutableStateOf<JsonObject?>(null) }
    LaunchedEffect(Unit) { d = runCatching { a.request("agent_prefs_get", emptyMap()) }.getOrNull() }
    val p = d ?: return Loading()
    p.str("error")?.let { return Warn(it) }
    // queue modes apply live; the transport when pi starts
    listOf(Triple("steeringMode", "queueModes", R.string.ag_steering_mode), Triple("followUpMode", "queueModes", R.string.ag_follow_up_mode),
        Triple("transport", "transports", R.string.ag_transport)).forEach { (key, list, label) ->
        PickRow(null, stringResource(label), value = prefLabel(p.str(key)), chevron = true) { go(AgentPage.Pref1(key, list)) }
    }
    Help(stringResource(R.string.set_apply_restart))
}

@Composable
private fun Pref1Page(a: SettingsAccess, p: AgentPage.Pref1, back: () -> Unit) {
    var d by remember { mutableStateOf<JsonObject?>(null) }
    LaunchedEffect(Unit) { d = runCatching { a.request("agent_prefs_get", emptyMap()) }.getOrNull() }
    val prefs = d ?: return Loading()
    val cur = prefs.str(p.key)
    prefs.strList(p.list).forEach { v ->
        ChoiceRow(prefLabel(v), v == cur) { if (v != cur) { a.send(msg("agent_prefs_save", p.key to v)); back() } }
    }
}

// --- instructions

@Composable
private fun InstrPage(a: SettingsAccess, scope: String, go: (AgentPage) -> Unit) {
    val c = Pi.colors
    var d by remember { mutableStateOf<JsonObject?>(null) }
    var gen by remember { mutableStateOf(0) }
    LaunchedEffect(gen) { d = runCatching { a.request("instructions_get", mapOf("scope" to scope)) }.getOrElse { buildJsonObject { put("error", it.message ?: "?") } } }
    val data = d ?: return Loading()
    data.str("error")?.let { return Warn(it) }
    val home = a.state.home
    data.objs("files").forEach { f ->
        val exists = f.bool("exists")
        Box {
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(10.dp)).pressable { go(AgentPage.InstrEdit(scope, f)) }
                .padding(start = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Icon(painterResource(R.drawable.ic_read), null, Modifier.size(22.dp), tint = if (exists) c.dim else c.faint)
                Column(Modifier.weight(1f)) {
                    Text(f.str("name").orEmpty(), fontSize = 14.sp, color = if (exists) c.ink else c.dim)
                    Text(if (exists) Paths.tilde(f.str("path").orEmpty(), home) else stringResource(R.string.ag_not_created),
                        style = MonoData.copy(fontSize = 13.sp), color = c.faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (exists) Box(Modifier.clip(CircleShape).pressable(stringResource(R.string.ag_delete_lbl)) {
                    val name = f.str("name").orEmpty()
                    a.confirmRestart(a.strings(R.string.ag_delete_instr_q).format(name), a.strings(R.string.ag_delete_instr_b), a.strings(R.string.ag_delete_lbl)) {
                        a.send(msg("instructions_delete", "scope" to scope, "kind" to f.str("kind"))); gen++
                    }
                }.padding(10.dp)) {
                    Icon(painterResource(R.drawable.ic_remove), null, Modifier.size(20.dp), tint = c.dim)
                }
            }
        }
    }
    val also = data.objs("also")
    if (also.isNotEmpty()) {
        Head(stringResource(R.string.ag_also_loaded))
        also.forEach { x ->
            Column(Modifier.padding(horizontal = 6.dp, vertical = 6.dp)) {
                Text(x.str("name").orEmpty(), fontSize = 14.sp, color = c.ink)
                Text(Paths.tilde(x.str("path").orEmpty(), home), style = MonoData.copy(fontSize = 13.sp), color = c.faint)
            }
        }
    }
}

@Composable
private fun InstrEditPage(a: SettingsAccess, p: AgentPage.InstrEdit, back: () -> Unit) {
    val orig = p.file.str("body").orEmpty()
    var body by remember(p) { mutableStateOf(orig) }
    Ok(if (body != orig) ({
        a.saveConfirm(R.string.ag_confirm_changes, R.string.set_apply_restart) {
            a.send(msg("instructions_save", "scope" to p.scope, "kind" to p.file.str("kind"), "body" to body)); back()
        }
    }) else null)
    Head(stringResource(if (p.scope == "project") R.string.ag_prov_project else R.string.ag_prov_global))
    Field(p.file.str("name").orEmpty(), body, lines = 14) { body = it }
}

// --- project settings

@Composable
private fun ProjSetPage(a: SettingsAccess, cache: AgentCache, forms: AgentForms, go: (AgentPage) -> Unit) {
    val s = a.state.raw
    val saved = s.obj("projSettings")
    val key = saved.toString()
    // the staged values start from what is saved, once per saved state
    if (forms.projKey != key || forms.proj == null) {
        forms.projKey = key
        val d = ProjDraft(saved?.str("defaultProvider"), saved?.str("defaultModel"), saved?.str("defaultThinkingLevel"))
        forms.proj = if (d.model != null && d.provider != null) d else d.copy(provider = null, model = null)
        forms.projRef = forms.proj
    }
    val d = forms.proj!!
    val on = d.model != null || d.thinking != null
    val scope = rememberCoroutineScope()
    val cwd = s.str("cwd").orEmpty()
    Ok(if (d != forms.projRef) ({
        a.confirm(Confirm(a.strings(R.string.ag_save_proj_q), a.strings(R.string.ag_save_proj_b), onOk = { saveProj(a, d, cwd); forms.projRef = d }))
    }) else null)
    SwitchCard(stringResource(R.string.ag_enable_project_settings), on) { turnOn ->
        if (!turnOn) { forms.proj = ProjDraft(null, null, null); return@SwitchCard }
        val start = { forms.proj = ProjDraft(s.str("modelProvider"), s.str("modelId"), s.str("thinking")) }
        if (s.bool("projTrusted")) start()
        else scope.launch {
            // untrusted, pi ignores the file: ask like pi does
            val t = runCatching { a.request("trust_status", mapOf("path" to cwd)) }.getOrNull()
            val decided = (t?.get("decision") as? JsonPrimitive)?.contentOrNull
            when {
                decided == "true" || t == null || (decided == null && !t.bool("needsTrust")) -> start()
                decided == "false" -> Unit
                else -> a.confirm(Confirm(a.strings(R.string.trust_title), Paths.tilde(cwd, a.state.home) + "\n\n" + a.strings(R.string.trust_body),
                    a.strings(R.string.trust_yes), onOk = { a.send(msg("trust_set", "path" to cwd, "decision" to true)); start() }))
            }
        }
    }
    val mname = d.model?.let { id -> cache.models?.firstOrNull { it.str("provider") == d.provider && it.str("id") == id }?.str("name") ?: id }
        ?: stringResource(R.string.ag_use_global)
    Box(Modifier.then(if (on) Modifier else Modifier)) {
        Column {
            PickRow(R.drawable.ic_chip, stringResource(R.string.ag_model), value = mname, chevron = true, tint = if (on) null else Pi.colors.faint) { if (on) go(AgentPage.ProjModel) }
            PickRow(R.drawable.ic_think_o, stringResource(R.string.ag_reasoning), value = d.thinking ?: stringResource(R.string.ag_use_global), chevron = true,
                tint = if (on) null else Pi.colors.faint) { if (on) go(AgentPage.ProjThink) }
        }
    }
    PickRow(R.drawable.ic_package, stringResource(R.string.rs_resources), chevron = true) { go(AgentPage.Res("project")) }
    PickRow(R.drawable.ic_read, stringResource(R.string.ag_instructions), chevron = true) { go(AgentPage.Instr("project")) }
}

private fun saveProj(a: SettingsAccess, d: ProjDraft, cwd: String) {
    val del = d.model == null && d.thinking == null
    // .pi/settings.json sits behind trust: trust the folder so it sticks
    if (!del) a.send(msg("trust_set", "path" to cwd, "decision" to true))
    a.send(buildJsonObject {
        put("type", "project_settings_save"); put("cwd", cwd); put("delete", del)
        put("settings", buildJsonObject {
            put("defaultProvider", d.provider?.let(::JsonPrimitive) ?: JsonNull)
            put("defaultModel", d.model?.let(::JsonPrimitive) ?: JsonNull)
            put("defaultThinkingLevel", d.thinking?.let(::JsonPrimitive) ?: JsonNull)
        })
    })
    if (del) return
    // the session follows when the effective values change
    val s = a.state.raw
    if (d.model != null && (d.provider != s.str("modelProvider") || d.model != s.str("modelId")))
        a.send(msg("set_model", "provider" to d.provider, "modelId" to d.model))
    if (d.thinking != null && d.thinking != s.str("thinking")) a.send(msg("set_thinking_level", "level" to d.thinking))
}

// --- providers

@Composable
private fun ProvEditPage(a: SettingsAccess, cache: AgentCache, forms: AgentForms, id: String?, go: (AgentPage) -> Unit) {
    val cur = id?.let { i -> cache.providers?.firstOrNull { it.str("id") == i } }
    if (id != null && cur == null) return Loading()
    var pid by remember { mutableStateOf(id.orEmpty()) }
    var base by remember(cur) { mutableStateOf(cur?.str("baseUrl").orEmpty()) }
    var key by remember { mutableStateOf("") }
    val valid = base.isNotBlank() && (id != null || pid.isNotBlank())
    Ok(if (valid) ({
        a.confirmRestart(a.strings(if (id == null) R.string.ag_add_provider else R.string.ag_provider_edit), a.strings(R.string.set_apply_restart),
            a.strings(R.string.set_confirm)) {
            if (id == null) a.send(msg("provider_add", "id" to pid.trim(), "baseUrl" to base.trim(), "api" to forms.provApi, "apiKey" to key.trim()))
            else a.send(msg("provider_save", "id" to id, "baseUrl" to base.trim(), "api" to forms.provApi))
        }
    }) else null)
    if (id == null) Field(stringResource(R.string.ag_id), pid) { pid = it }
    Field(stringResource(R.string.ag_base_url), base) { base = it }
    // picked from pi's list, not typed: a typo made a provider pi can't use
    FieldPick(stringResource(R.string.ag_api_type), forms.provApi) { go(AgentPage.ProvApi) }
    if (id == null) Field(stringResource(R.string.ag_api_key), key) { key = it }
    else Field(stringResource(R.string.ag_api_key), if (cur!!.bool("hasKey")) stringResource(R.string.ag_key_set) else "-", readOnly = true)
}

// --- models

@Composable
private fun ModelsPage(a: SettingsAccess, cache: AgentCache, forms: AgentForms, go: (AgentPage) -> Unit) {
    val c = Pi.colors
    PickRow(R.drawable.ic_add, stringResource(R.string.ag_add_model)) { forms.addProvider = ""; go(AgentPage.ModelAdd) }
    val models = cache.models ?: return Loading()
    models.forEach { m ->
        val name = m.str("name") ?: m.str("id").orEmpty()
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 42.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(name, fontSize = 14.sp, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                m.long("contextWindow")?.let { Text(kilo(it.toInt()) + " ctx", style = MonoData.copy(fontSize = 13.sp), color = c.faint) }
            }
            if (a.state.providerDown(m.str("provider"))) DownDot()
            Box(Modifier.clip(CircleShape).pressable(stringResource(R.string.ag_edit_model)) {
                forms.modelThinking = null; forms.thinkStaged = null; go(AgentPage.ModelEdit(m))
            }.padding(10.dp)) { Icon(painterResource(R.drawable.ic_pen), null, Modifier.size(20.dp), tint = c.dim) }
            Box(Modifier.clip(CircleShape).pressable(stringResource(R.string.ag_delete_lbl)) {
                a.confirmRestart(a.strings(R.string.ag_delete_model_q).format(name), a.strings(R.string.ag_confirm_body), a.strings(R.string.set_confirm)) {
                    a.send(msg("model_delete", "provider" to m.str("provider"), "modelId" to m.str("id"))); cache.models = null
                }
            }.padding(10.dp)) { Icon(painterResource(R.drawable.ic_remove), null, Modifier.size(20.dp), tint = c.dim) }
        }
    }
}

private fun JsonObject.vision() = strList("input").contains("image")

@Composable
private fun ModelEditPage(a: SettingsAccess, forms: AgentForms, m: JsonObject, go: (AgentPage) -> Unit, back: () -> Unit) {
    // what is saved for this model's reasoning ("" = use global)
    LaunchedEffect(m) {
        if (forms.modelThinking == null) runCatching {
            a.request("model_thinking_get", mapOf("provider" to m.str("provider"), "modelId" to m.str("id")))
        }.getOrNull()?.let { forms.modelThinking = it.str("level").orEmpty(); if (forms.thinkStaged == null) forms.thinkStaged = forms.modelThinking }
    }
    // the form survives the trip to the reasoning page
    val ctx0 = m.long("contextWindow")?.toString().orEmpty()
    val max0 = m.long("maxTokens")?.toString().orEmpty()
    var ctxw by rememberSaveableText(m, "ctx", ctx0)
    var maxt by rememberSaveableText(m, "max", max0)
    var vision by remember(m) { mutableStateOf(m.vision()) }
    val cw = ctxw.toIntOrNull()?.takeIf { it > 0 }
    val mt = maxt.toIntOrNull()?.takeIf { it > 0 }
    val thinking = forms.thinkStaged
    val dirty = cw != null && mt != null && (ctxw != ctx0 || maxt != max0 || vision != m.vision() ||
        (forms.modelThinking != null && thinking != null && thinking != forms.modelThinking))
    Ok(if (dirty) ({
        a.saveConfirm(R.string.ag_confirm_changes, R.string.ag_confirm_body) {
            a.send(buildJsonObject {
                put("type", "save_model_params"); put("provider", m.str("provider")); put("modelId", m.str("id"))
                put("contextWindow", cw!!); put("maxTokens", mt!!)
                put("input", buildJsonArray { add(JsonPrimitive("text")); if (vision) add(JsonPrimitive("image")) })
            })
            // the reasoning override goes apart: it lives in settings.json, not models.json
            if (thinking != null && thinking != forms.modelThinking) a.send(buildJsonObject {
                put("type", "model_thinking_save"); put("provider", m.str("provider")); put("modelId", m.str("id"))
                if (thinking.isEmpty()) put("level", JsonNull) else put("level", thinking)
            })
            back()
        }
    }) else null)
    Head(m.str("name") ?: m.str("id").orEmpty())
    Field(stringResource(R.string.ag_context_window), ctxw, number = true) { ctxw = it.filter(Char::isDigit) }
    Field(stringResource(R.string.ag_max_tokens), maxt, number = true) { maxt = it.filter(Char::isDigit) }
    Field(stringResource(R.string.ag_model_id), m.str("id").orEmpty(), readOnly = true)
    SwitchRow(stringResource(R.string.ag_vision_lbl), vision) { vision = it }
    FieldPick(stringResource(R.string.ag_model_reasoning).replaceFirstChar { it.titlecase() },
        thinking?.ifEmpty { null } ?: stringResource(R.string.ag_use_global)) { go(AgentPage.ModelThink) }
    FieldPick(stringResource(R.string.ag_thinking_map), null) { go(AgentPage.ThinkMap(m)) }
}

/** Form text that outlives a visit to a sub page (the composable leaves and comes back). */
private val formMemory = mutableMapOf<String, String>()

@Composable
private fun rememberSaveableText(m: JsonObject, field: String, initial: String): MutableState<String> {
    val k = "${m.str("provider")}/${m.str("id")}/$field"
    val st = remember(k) { mutableStateOf(formMemory[k] ?: initial) }
    DisposableEffect(k) { onDispose { formMemory[k] = st.value } }
    return st
}

/**
 * Three states per level, as pi uses them: off (null, the model doesn't
 * offer it), empty (out of the map, the level goes as is), or a value sent
 * instead (web: thinkmap).
 */
@Composable
private fun ThinkMapPage(a: SettingsAccess, m: JsonObject, back: () -> Unit) {
    val c = Pi.colors
    var d by remember { mutableStateOf<JsonObject?>(null) }
    LaunchedEffect(m) { d = runCatching { a.request("thinking_map_get", mapOf("provider" to m.str("provider"), "modelId" to m.str("id"))) }.getOrNull() }
    val data = d ?: return Loading()
    data.str("error")?.let { return Warn(it) }
    Head(m.str("name") ?: m.str("id").orEmpty())
    Help(stringResource(R.string.ag_thinking_map_help))
    val orig: Map<String, String?> = remember(data) {
        data.obj("map").orEmpty().mapValues { (_, v) -> if (v is JsonNull) null else (v as? JsonPrimitive)?.contentOrNull }
    }
    var draft by remember(data) { mutableStateOf(orig) }
    Ok(if (draft != orig) ({
        a.saveConfirm(R.string.ag_confirm_changes, R.string.ag_confirm_body) {
            a.send(buildJsonObject {
                put("type", "thinking_map_save"); put("provider", m.str("provider")); put("modelId", m.str("id"))
                put("thinkingLevelMap", buildJsonObject { draft.forEach { (k, v) -> put(k, v?.let(::JsonPrimitive) ?: JsonNull) } })
            })
            back()
        }
    }) else null)
    data.strList("levels").forEach { lv ->
        val on = !(draft.containsKey(lv) && draft[lv] == null)
        var text by remember(data, lv) { mutableStateOf(orig[lv].orEmpty()) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) {
                OutlinedTextField(text, { v ->
                    text = v
                    draft = draft.toMutableMap().apply { if (v.isBlank()) remove(lv) else put(lv, v.trim()) }
                }, Modifier.fillMaxWidth().padding(vertical = 4.dp), enabled = on, singleLine = true, label = { Text(lv) },
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.amber, unfocusedBorderColor = c.rule, focusedLabelColor = c.amber,
                        unfocusedLabelColor = c.dim, cursorColor = c.amber, focusedTextColor = c.ink, unfocusedTextColor = c.ink))
            }
            Switch(on, { nowOn ->
                draft = draft.toMutableMap().apply { if (nowOn) { if (text.isBlank()) remove(lv) else put(lv, text.trim()) } else put(lv, null) }
            }, colors = SwitchDefaults.colors(checkedThumbColor = c.onAmber, checkedTrackColor = c.amber, uncheckedThumbColor = c.dim,
                uncheckedTrackColor = c.panel, uncheckedBorderColor = c.rule))
        }
    }
}

@Composable
private fun ModelAddPage(a: SettingsAccess, cache: AgentCache, forms: AgentForms, go: (AgentPage) -> Unit, back: () -> Unit) {
    val provs = cache.providers ?: return Loading()
    // preselected: the current model's provider, or the first
    if (forms.addProvider.isEmpty()) forms.addProvider =
        (provs.firstOrNull { it.str("id") == a.state.raw.str("modelProvider") } ?: provs.firstOrNull())?.str("id").orEmpty()
    val k = AgentPage.ModelAdd.hashCode().toString()
    val anchor = remember { buildJsonObject { put("provider", "+add"); put("id", k) } }
    var id by rememberSaveableText(anchor, "id", "")
    var name by rememberSaveableText(anchor, "name", "")
    var ctxw by rememberSaveableText(anchor, "ctx", "")
    var maxt by rememberSaveableText(anchor, "max", "")
    var reasoning by remember { mutableStateOf(false) }
    var vision by remember { mutableStateOf(false) }
    val cw = ctxw.toIntOrNull()?.takeIf { it > 0 }
    val mt = maxt.toIntOrNull()?.takeIf { it > 0 }
    Ok(if (forms.addProvider.isNotEmpty() && id.isNotBlank() && cw != null && mt != null) ({
        a.confirmRestart(a.strings(R.string.ag_add_model), a.strings(R.string.set_apply_restart), a.strings(R.string.set_confirm)) {
            a.send(buildJsonObject {
                put("type", "model_add"); put("provider", forms.addProvider); put("id", id.trim()); put("name", name.trim())
                put("contextWindow", cw!!); put("maxTokens", mt!!); put("reasoning", reasoning)
                put("input", buildJsonArray { add(JsonPrimitive("text")); if (vision) add(JsonPrimitive("image")) })
            })
            cache.models = null
            listOf("id", "name", "ctx", "max").forEach { formMemory.remove("+add/$k/$it") }
            back()
        }
    }) else null)
    FieldPick(stringResource(R.string.ag_provider), forms.addProvider) { go(AgentPage.ProvPick) }
    Field(stringResource(R.string.ag_model_id), id) { id = it }
    Field(stringResource(R.string.ag_model_name), name) { name = it }
    Field(stringResource(R.string.ag_context_window), ctxw, number = true) { ctxw = it.filter(Char::isDigit) }
    Field(stringResource(R.string.ag_max_tokens), maxt, number = true) { maxt = it.filter(Char::isDigit) }
    SwitchRow(stringResource(R.string.ag_reasoning), reasoning) { reasoning = it }
    SwitchRow(stringResource(R.string.ag_vision_lbl), vision) { vision = it }
}
