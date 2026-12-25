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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.logic.Paths
import com.jotapeveloper.piremote.logic.Schedule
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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The pages of a scheduled task, in the menu's sheet (web: schedTask, schedRunView, schedEdit...). */
sealed interface SchedPage {
    data class Task(val id: String) : SchedPage
    data class Run(val id: String, val at: Double) : SchedPage
    /** The editor; [home] opened from the rail (saving closes), else from the task (saving goes back). */
    data class Edit(val home: Boolean) : SchedPage
    data object Freq : SchedPage
    data object Place : SchedPage
    data object Model : SchedPage
    data object Notify : SchedPage
    data object Allow : SchedPage
}

/** The task being edited (web: schedDraft), kept across the picker pages. */
class SchedDraft(t: JsonObject?) {
    val id: String? = t?.str("id")
    var name by mutableStateOf(t?.str("name").orEmpty())
    var prompt by mutableStateOf(t?.str("prompt").orEmpty())
    var schedule by mutableStateOf(t?.obj("schedule") ?: sched("daily", "09:00"))
    var place by mutableStateOf(t?.str("place") ?: "isolated")
    var notify by mutableStateOf(t?.str("notify") ?: "always")
    val enabled = t?.get("enabled")?.let { t.bool("enabled") } ?: true
    var model by mutableStateOf(t?.obj("model"))
    val allow = mutableStateListOf<JsonObject>().apply { t?.arr("allow")?.forEach { (it as? JsonObject)?.let(::add) } }

    val kind get() = schedule.str("kind") ?: "daily"
    val valid get() = name.isNotBlank() && prompt.isNotBlank() && (kind != "weekly" || days().isNotEmpty())

    fun days(): List<Int> = schedule.arr("days")?.mapNotNull { (it as? JsonPrimitive)?.intOrNull }.orEmpty()

    /** One field of the schedule changed: a new object, so the page recomposes. */
    fun set(key: String, v: Any?) {
        schedule = JsonObject(schedule + (key to com.jotapeveloper.piremote.protocol.toJson(v)))
    }

    /** Another kind: its own defaults, the time kept (web: paintSchedPick). */
    fun kind(k: String) {
        if (k == kind) return
        val at = schedule.str("at") ?: "09:00"
        schedule = when (k) {
            "once" -> JsonObject(sched(k, at) + ("date" to JsonPrimitive(tomorrow(at))))
            "hours" -> JsonObject(sched(k, at) + ("every" to JsonPrimitive(3)))
            "weekly" -> JsonObject(sched(k, at) + ("days" to JsonArray((0..4).map { JsonPrimitive(it) })))
            "monthly" -> JsonObject(sched(k, at) + ("day" to JsonPrimitive(1)))
            else -> sched(k, at)
        }
    }

    fun json() = buildJsonObject {
        id?.let { put("id", it) }
        put("name", name); put("prompt", prompt); put("schedule", schedule)
        put("place", place); put("notify", notify); put("enabled", enabled)
        put("model", model ?: JsonNull); put("allow", JsonArray(allow))
    }

    /** As it was opened: an unchanged task has nothing to save (and back doesn't ask). */
    private val orig = json()
    val dirty get() = id == null || json() != orig

    private companion object {
        fun sched(k: String, at: String) = JsonObject(mapOf("kind" to JsonPrimitive(k), "at" to JsonPrimitive(at)))
        fun tomorrow(at: String) = java.time.LocalDate.now().plusDays(1).toString() + "T" + at
    }
}

/** What the task pages share: the draft and each task's whole history. */
class SchedForms {
    var draft by mutableStateOf(SchedDraft(null))
    val runs = mutableStateMapOf<String, List<JsonObject>>()
}

@Composable
internal fun schedTitle(p: SchedPage, a: SettingsAccess, f: SchedForms): String = when (p) {
    is SchedPage.Task -> task(a, p.id)?.str("name").orEmpty()
    is SchedPage.Run -> task(a, p.id)?.str("name").orEmpty()
    is SchedPage.Edit -> stringResource(if (f.draft.id != null) R.string.sched_edit else R.string.sched_new)
    SchedPage.Freq -> stringResource(R.string.sched_freq)
    SchedPage.Place -> stringResource(R.string.sched_place)
    SchedPage.Model -> stringResource(R.string.sched_model)
    SchedPage.Notify -> stringResource(R.string.sched_notify)
    SchedPage.Allow -> stringResource(R.string.sched_allow)
}

private fun task(a: SettingsAccess, id: String) = a.state.schedules.firstOrNull { it.str("id") == id }

@Composable
internal fun SchedPages(p: SchedPage, a: SettingsAccess, f: SchedForms, cache: AgentCache, go: (SchedPage) -> Unit, back: () -> Unit, close: () -> Unit) {
    when (p) {
        is SchedPage.Task -> TaskPage(a, f, p.id, go, close)
        is SchedPage.Run -> RunPage(a, f, p, back, close)
        is SchedPage.Edit -> EditPage(a, f, p.home, go, back, close)
        SchedPage.Freq -> Schedule.KINDS.forEach { k ->
            ChoiceRow(stringResource(kindLabel(k)), f.draft.kind == k) { f.draft.kind(k); back() }
        }
        SchedPage.Notify -> listOf("always" to R.string.notify_always, "fail" to R.string.notify_fail).forEach { (v, l) ->
            ChoiceRow(stringResource(l), (f.draft.notify == "fail") == (v == "fail")) { f.draft.notify = v; back() }
        }
        SchedPage.Place -> {
            ChoiceRow(stringResource(R.string.place_iso), f.draft.place == "isolated") { f.draft.place = "isolated"; back() }
            a.state.recent.forEach { r ->
                ChoiceRow(r.name, samePath(r.path, f.draft.place)) { f.draft.place = r.path; back() }
            }
        }
        SchedPage.Model -> ModelPage(a, f, cache, back)
        SchedPage.Allow -> AllowPage(a, f)
    }
}

// --- task: next run, actions, history (web: paintSchedTask)

@Composable
private fun TaskPage(a: SettingsAccess, f: SchedForms, id: String, go: (SchedPage) -> Unit, close: () -> Unit) {
    val c = Pi.colors
    val t = task(a, id)
    if (t == null) { LaunchedEffect(Unit) { close() }; return }
    // the whole history (the state carries the last five); again when the row changes
    LaunchedEffect(id, t) {
        runCatching { a.request("sched_runs", mapOf("id" to id)) }.getOrNull()
            ?.takeIf { it.str("id") == id }?.let { d -> f.runs[id] = d.arr("runs")?.mapNotNull { it as? JsonObject }.orEmpty() }
    }
    val running = a.state.schedRun == id
    val enabled = t.bool("enabled")
    val name = t.str("name").orEmpty()
    when {
        running -> NextLine(stringResource(R.string.sched_running), null)
        !enabled -> NextLine(stringResource(R.string.sched_paused), null)
        else -> NextLine(nextLabel(), t.long("next")?.let { schedFmt(it) } ?: stringResource(R.string.sched_none), none = t.long("next") == null)
    }
    PickRow(R.drawable.ic_play_o, stringResource(R.string.sched_run_now), tint = if (running) c.faint else null) {
        if (!running) a.send(msg("sched_run", "id" to id))
    }
    PickRow(R.drawable.ic_pen, stringResource(R.string.sched_edit_lbl)) { f.draft = SchedDraft(t); go(SchedPage.Edit(home = false)) }
    PickRow(if (enabled) R.drawable.ic_pause else R.drawable.ic_play, stringResource(if (enabled) R.string.sched_pause else R.string.sched_resume)) {
        a.send(msg("sched_enable", "id" to id, "on" to !enabled))
    }
    PickRow(R.drawable.ic_remove, stringResource(R.string.ag_delete_lbl)) { a.deleteTask(id, name, close) }
    SHead(stringResource(R.string.sched_history))
    val runs = f.runs[id] ?: t.arr("runs")?.mapNotNull { it as? JsonObject }.orEmpty()
    if (runs.isEmpty()) Help(stringResource(R.string.sched_no_runs))
    runs.forEach { r ->
        val st = r.str("status").orEmpty()
        // skipped (PC off, another running) is not a failure
        val skip = st == "missed" || st == "busy"
        PickRow(
            if (st == "ok") R.drawable.ic_check else if (skip) R.drawable.ic_sched else R.drawable.ic_warn,
            schedWhen(r.long("at") ?: 0), hint = runHint(r), chevron = true,
            iconTint = if (st == "ok") c.mint else if (skip) c.faint else c.coral,
        ) { go(SchedPage.Run(id, (r["at"] as? JsonPrimitive)?.content?.toDoubleOrNull() ?: 0.0)) }
    }
}

internal fun SettingsAccess.deleteTask(id: String, name: String, after: () -> Unit) =
    confirm(Confirm(strings(R.string.sched_del_q), name, strings(R.string.ag_delete_lbl), bad = true, onOk = {
        send(msg("sched_delete", "id" to id)); after()
    }))

/** Clock, label on the left, the time in mono on the right (web: .snext). */
@Composable
private fun NextLine(label: String, time: String?, none: Boolean = false) {
    val c = Pi.colors
    Row(Modifier.fillMaxWidth().padding(start = 15.dp, end = 15.dp, top = 6.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(painterResource(R.drawable.ic_sched), null, Modifier.size(18.dp), tint = c.dim)
        Text(label, Modifier.weight(1f), fontSize = 14.sp, color = c.dim)
        time?.let { Text(it, style = MonoData.copy(fontSize = 14.sp), fontWeight = FontWeight.Medium, color = if (none) c.dim else c.ink) }
    }
}

@Composable
private fun nextLabel() = stringResource(R.string.sched_next, "").trimEnd(' ', ':', '：')

// --- one run: result, denied and allowed, its session (web: paintSchedRun)

@Composable
private fun RunPage(a: SettingsAccess, f: SchedForms, p: SchedPage.Run, back: () -> Unit, close: () -> Unit) {
    val c = Pi.colors
    val t = task(a, p.id)
    val r = t?.let { f.runs[p.id] ?: it.arr("runs")?.mapNotNull { x -> x as? JsonObject } }
        ?.firstOrNull { (it["at"] as? JsonPrimitive)?.content?.toDoubleOrNull() == p.at }
    if (t == null || r == null) { LaunchedEffect(Unit) { back() }; return }
    val st = r.str("status").orEmpty()
    Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(schedWhen(r.long("at") ?: 0), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = c.ink, textAlign = TextAlign.Center)
        Text(stringResource(statusLabel(st)) + (r.long("took")?.let { "  ·  $it s" } ?: ""), fontSize = 13.sp,
            color = if (st == "ok") c.dim else c.coral)
    }
    val summary = r.str("summary").orEmpty().trim()
    if (summary.isNotEmpty()) {
        SHead(stringResource(R.string.sched_result))
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.panel).border(1.dp, c.rule, RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)) {
            val md = remember(summary) { com.jotapeveloper.piremote.markdown.Markdown.parse(summary) }
            com.jotapeveloper.piremote.ui.chat.MarkdownBlocks(md)
        }
    }
    val allow = t.arr("allow")?.mapNotNull { it as? JsonObject }.orEmpty()
    r.arr("denied")?.takeIf { it.isNotEmpty() }?.let { list ->
        SHead(stringResource(R.string.sched_denied), Modifier.padding(top = 12.dp))
        list.forEach { e -> AskBox(e, allow) { rule -> a.send(msg("sched_allow", "id" to p.id, "rule" to rule)) } }
    }
    r.arr("allowed")?.takeIf { it.isNotEmpty() }?.let { list ->
        SHead(stringResource(R.string.sched_allow), Modifier.padding(top = 12.dp))
        list.forEach { e -> AskBox(e, allow, null) }
    }
    if (r.bool("sessionOk")) {
        val iso = t.str("place") == "isolated"
        Box(Modifier.padding(top = 12.dp)) {
            PickRow(if (iso) R.drawable.ic_kind_chat else R.drawable.ic_kind_code, stringResource(R.string.sched_open)) {
                val open = { a.send(msg("open_project", "path" to (if (iso) a.state.taskDir else t.str("place")), "session" to r.str("session"))); close() }
                // another session relaunches pi: a running turn is cut, so it asks first
                if (a.state.running) a.confirm(Confirm(a.strings(R.string.cut_q), a.strings(R.string.cut_b), onOk = open)) else open()
            }
        }
    }
}

/** What a denied or allowed dialog asked for; a denied one can be allowed in this task (web: .sask). */
@Composable
private fun AskBox(e: kotlinx.serialization.json.JsonElement, allow: List<JsonObject>, onAllow: ((JsonObject) -> Unit)?) {
    val c = Pi.colors
    val x = e as? JsonObject
    val tool = x?.str("tool")
    val subject = x?.str("subject") ?: x?.str("title") ?: (e as? JsonPrimitive)?.content.orEmpty()
    val shape = RoundedCornerShape(10.dp)
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(shape).background(c.panel).border(1.dp, c.rule, shape)
        .padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        tool?.let { Text(it, style = MonoData.copy(fontSize = 11.sp), fontWeight = FontWeight.Medium, color = c.dim) }
        Text(subject, style = MonoData.copy(fontSize = 13.sp, lineHeight = 19.sp), color = c.ink)
        if (onAllow != null && tool != null && x.str("subject") != null) {
            var has by remember(allow) { mutableStateOf(allow.any { it.str("tool") == tool && it.str("pattern") == subject }) }
            val pill = RoundedCornerShape(8.dp)
            Text(stringResource(if (has) R.string.sched_allowed else R.string.sched_allow_this),
                Modifier.padding(top = 2.dp).clip(pill).border(1.dp, if (has) c.rule else c.amber, pill)
                    .then(if (has) Modifier else Modifier.pressable(null) {
                        has = true
                        onAllow(buildJsonObject { put("tool", tool); put("pattern", subject) })
                    }).padding(horizontal = 12.dp, vertical = 6.dp),
                fontSize = 13.sp, color = if (has) c.faint else c.amber)
        }
    }
}

// --- editor (web: paintSchedEdit)

@Composable
private fun EditPage(a: SettingsAccess, f: SchedForms, home: Boolean, go: (SchedPage) -> Unit, back: () -> Unit, close: () -> Unit) {
    val d = f.draft
    val ctx = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    Ok(if (d.valid && d.dirty) ({
        scope.launch {
            val r = runCatching { a.request("sched_save", mapOf("task" to d.json())) }.getOrNull()
            r?.str("error")?.let { android.widget.Toast.makeText(ctx, it, android.widget.Toast.LENGTH_SHORT).show(); return@launch }
            // from the task, saving goes back to it; from the rail, it closes
            if (home) close() else back()
        }
        Unit
    }) else null)
    Field(stringResource(R.string.sched_name), d.name) { d.name = it }
    Field(stringResource(R.string.sched_prompt), d.prompt, lines = 4, prose = true) { d.prompt = it }
    FieldPick(stringResource(R.string.sched_freq), stringResource(kindLabel(d.kind))) { go(SchedPage.Freq) }
    val s = d.schedule
    val at = s.str("at") ?: "09:00"
    when (d.kind) {
        "once" -> {
            val date = (s.str("date") ?: "").take(10)
            FieldPick(stringResource(R.string.sched_date), date, mono = true) {
                val ld = runCatching { java.time.LocalDate.parse(date) }.getOrElse { java.time.LocalDate.now().plusDays(1) }
                android.app.DatePickerDialog(ctx, { _, y, m, dd ->
                    d.set("date", java.time.LocalDate.of(y, m + 1, dd).toString() + "T" + at)
                }, ld.year, ld.monthValue - 1, ld.dayOfMonth).show()
            }
        }
        "hours" -> Field(stringResource(R.string.sched_every), (s.long("every") ?: 3).toString(), number = true) {
            d.set("every", it.toIntOrNull()?.coerceIn(1, 168) ?: 1)
        }
        "weekly" -> DaysRow(d)
        "monthly" -> Field(stringResource(R.string.sched_day), (s.long("day") ?: 1).toString(), number = true) {
            d.set("day", it.toIntOrNull()?.coerceIn(1, 31) ?: 1)
        }
    }
    FieldPick(stringResource(if (d.kind == "hours") R.string.sched_from else R.string.sched_at), at, mono = true) {
        val (h, m) = at.split(":").let { (it.getOrNull(0)?.toIntOrNull() ?: 9) to (it.getOrNull(1)?.toIntOrNull() ?: 0) }
        android.app.TimePickerDialog(ctx, { _, hh, mm ->
            val v = "%02d:%02d".format(hh, mm)
            d.set("at", v)
            if (d.kind == "once") d.schedule.str("date")?.let { d.set("date", it.take(10) + "T" + v) }
        }, h, m, android.text.format.DateFormat.is24HourFormat(ctx)).show()
    }
    FieldPick(stringResource(R.string.sched_place), if (d.place == "isolated") stringResource(R.string.place_iso) else Paths.name(d.place)) { go(SchedPage.Place) }
    FieldPick(stringResource(R.string.sched_model), d.model?.let { modelName(it, null) } ?: stringResource(R.string.model_in_use)) { go(SchedPage.Model) }
    FieldPick(stringResource(R.string.sched_notify), stringResource(if (d.notify == "fail") R.string.notify_fail else R.string.notify_always)) { go(SchedPage.Notify) }
    FieldPick(stringResource(R.string.sched_allow), if (d.allow.isEmpty()) stringResource(R.string.sched_allow_none) else d.allow.size.toString()) { go(SchedPage.Allow) }
    val next = Schedule.nextRun(d.schedule, System.currentTimeMillis() / 1000)
    Box(Modifier.padding(top = 10.dp)) { NextLine(nextLabel(), next?.let { schedFmt(it) } ?: stringResource(R.string.sched_none), none = next == null) }
}

/** Monday to Sunday, one toggle each (web: .sdays). */
@Composable
private fun DaysRow(d: SchedDraft) {
    val c = Pi.colors
    val loc = locale()
    val on = d.days()
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (i in 0..6) {
            val day = java.time.DayOfWeek.of(i + 1)
            val sel = i in on
            val shape = RoundedCornerShape(8.dp)
            Box(Modifier.weight(1f).height(38.dp).clip(shape).border(1.dp, if (sel) c.amber else c.rule, shape)
                .pressable(day.getDisplayName(java.time.format.TextStyle.FULL, loc)) {
                    d.set("days", (if (sel) on - i else on + i).distinct().sorted())
                }, contentAlignment = Alignment.Center) {
                Text(day.getDisplayName(java.time.format.TextStyle.NARROW, loc), fontSize = 14.sp, color = if (sel) c.amber else c.dim)
            }
        }
    }
}

/** The one in use when it runs, or a fixed one (web: paintSchedModel). */
@Composable
private fun ModelPage(a: SettingsAccess, f: SchedForms, cache: AgentCache, back: () -> Unit) {
    val d = f.draft
    LaunchedEffect(Unit) {
        if (cache.models == null) runCatching { a.request("get_available_models", emptyMap()) }.getOrNull()?.let { r ->
            cache.models = r.arr("models")?.mapNotNull { it as? JsonObject }
        }
    }
    ChoiceRow(stringResource(R.string.model_in_use), d.model == null) { d.model = null; back() }
    val models = cache.models ?: return Loading()
    models.forEach { m ->
        val sel = d.model?.str("provider") == m.str("provider") && d.model?.str("id") == m.str("id")
        val name = m.str("name") ?: m.str("id").orEmpty()
        ChoiceRow(name + (m.long("contextWindow")?.let { "  ·  " + kilo(it.toInt()) + " ctx" } ?: ""), sel,
            down = a.state.providerDown(m.str("provider"))) {
            if (sel) back()
            else a.modelGuard(m.str("provider"), name) {
                d.model = buildJsonObject { put("provider", m.str("provider").orEmpty()); put("id", m.str("id").orEmpty()) }
                back()
            }
        }
    }
}

/** Exact commands, or a prefix ending in *; the read only preset goes in and out whole (web: paintSchedAllow). */
@Composable
private fun AllowPage(a: SettingsAccess, f: SchedForms) {
    val c = Pi.colors
    val d = f.draft
    var cmd by remember { mutableStateOf("") }
    Field(stringResource(R.string.sched_allow_field), cmd, mono = true) { cmd = it }
    Row(Modifier.padding(start = 30.dp, top = 4.dp, bottom = 8.dp).clip(RoundedCornerShape(10.dp)).pressable(stringResource(R.string.sched_allow_add)) {
        val v = cmd.trim()
        if (v.isNotEmpty() && v != "*") {
            if (d.allow.none { it.str("tool") == "bash" && it.str("pattern") == v })
                d.allow.add(buildJsonObject { put("tool", "bash"); put("pattern", v) })
            cmd = ""
        }
    }.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Icon(painterResource(R.drawable.ic_add), null, Modifier.size(16.dp), tint = c.amber)
        Text(stringResource(R.string.sched_allow_add), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.amber)
    }
    Text(stringResource(R.string.sched_allow_hint), Modifier.padding(horizontal = 4.dp), fontSize = 13.sp, color = c.dim)
    Row(Modifier.padding(start = 4.dp, end = 4.dp, bottom = 14.dp)) {
        Text(stringResource(R.string.sched_allow_ex) + " ", fontSize = 13.sp, color = c.dim)
        Text("npm test *", style = MonoData.copy(fontSize = 13.sp), color = c.ink)
    }
    val ro = d.allow.filter { it.bool("ro") }
    val preset = a.state.schedReadOnly
    fun short(l: List<JsonObject>) = l.joinToString("  ·  ") { it.str("pattern").orEmpty().removeSuffix(" *") }
    if (ro.isEmpty() && preset.isNotEmpty())
        PickRow(R.drawable.ic_read, stringResource(R.string.sched_ro_add), hint = short(preset)) { d.allow.addAll(preset) }
    if (ro.isNotEmpty())
        PickRow(R.drawable.ic_remove, stringResource(R.string.sched_ro), hint = short(ro)) {
            a.confirm(Confirm(a.strings(R.string.sched_ro_del_q), onOk = { d.allow.removeAll { it.bool("ro") } }))
        }
    d.allow.filter { !it.bool("ro") }.forEach { rule ->
        PickRow(R.drawable.ic_remove, rule.str("pattern").orEmpty(), hint = rule.str("tool"), mono = true) {
            a.confirm(Confirm(a.strings(R.string.sched_allow_del_q), rule.str("pattern").orEmpty(), onOk = { d.allow.remove(rule) }))
        }
    }
}

// --- words and times

internal fun kindLabel(k: String) = when (k) {
    "once" -> R.string.f_once
    "hours" -> R.string.f_hours
    "weekly" -> R.string.f_weekly
    "monthly" -> R.string.f_monthly
    else -> R.string.f_daily
}

internal fun statusLabel(st: String) = when (st) {
    "ok" -> R.string.st_ok
    "timeout" -> R.string.st_timeout
    "model_down" -> R.string.st_model_down
    "missed" -> R.string.st_missed
    "busy" -> R.string.st_busy
    else -> R.string.st_error
}

@Composable
private fun runHint(r: JsonObject): String {
    val st = r.str("status").orEmpty()
    val out = mutableListOf(stringResource(statusLabel(st)))
    r.long("took")?.let { out += "$it s" }
    val line = r.str("summary").orEmpty().trim().lineSequence().firstOrNull().orEmpty()
    if (line.isNotEmpty() && st != "ok") out += line
    return out.joinToString("  ·  ")
}

/** The rail's line under a task: last run, then next or paused (web: schedHint). */
@Composable
fun schedHint(s: com.jotapeveloper.piremote.protocol.BridgeState, t: JsonObject): String {
    if (s.schedRun == t.str("id")) return stringResource(R.string.sched_running)
    val out = mutableListOf<String>()
    (t.arr("runs")?.firstOrNull() as? JsonObject)?.str("status")?.let { out += stringResource(statusLabel(it)) }
    out += when {
        !t.bool("enabled") -> stringResource(R.string.sched_paused)
        t.long("next") != null -> stringResource(R.string.sched_next, schedFmt(t.long("next")!!))
        else -> stringResource(R.string.sched_none)
    }
    return out.joinToString("  ·  ")
}

@Composable
private fun locale(): Locale = LocalConfiguration.current.locales[0]

/** Short, for the rail: this week "mié 03:00", further "23 dic 03:00" (web: schedFmt). */
@Composable
fun schedFmt(ts: Long): String {
    val loc = locale()
    val d = Instant.ofEpochSecond(ts).atZone(ZoneId.systemDefault())
    val near = ts * 1000 - System.currentTimeMillis() < 6 * 86_400_000L
    val day = d.format(DateTimeFormatter.ofPattern(if (near) "EEE" else "d MMM", loc)).removeSuffix(".")
    return day + " " + d.format(DateTimeFormatter.ofPattern("HH:mm", loc))
}

/** A run's date: "vie, 25 dic, 11:42" (web: schedWhen). */
@Composable
private fun schedWhen(ts: Long): String =
    Instant.ofEpochSecond(ts).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("EEE, d MMM, HH:mm", locale()))

@Composable
private fun modelName(m: JsonObject, models: List<JsonObject>?): String =
    models?.firstOrNull { it.str("provider") == m.str("provider") && it.str("id") == m.str("id") }?.str("name") ?: m.str("id").orEmpty()

private fun samePath(a: String?, b: String?) =
    a != null && b != null && a.replace(BACKSLASH, '/').trimEnd('/').equals(b.replace(BACKSLASH, '/').trimEnd('/'), ignoreCase = true)

private val BACKSLASH = 92.toChar()

/** A section title in small caps (web: .shead). */
@Composable
private fun SHead(t: String, modifier: Modifier = Modifier) =
    Text(t.uppercase(), modifier.padding(start = 2.dp, top = 8.dp, bottom = 8.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp, color = Pi.colors.faint)
