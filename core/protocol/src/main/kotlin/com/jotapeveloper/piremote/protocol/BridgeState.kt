package com.jotapeveloper.piremote.protocol

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/**
 * The bridge `state` object. Raw JSON kept whole (it grows every release);
 * the fields the app reads have typed accessors.
 */
data class BridgeState(val raw: JsonObject = JsonObject(emptyMap())) {
    val running: Boolean get() = raw.bool("running")
    val waiting: Boolean get() = raw.bool("waiting")
    val loading: Boolean get() = raw.bool("loading")
    val alive: Boolean get() = raw["alive"]?.let { raw.bool("alive") } ?: true
    val readOnly: Boolean get() = raw.bool("readOnly")
    val cwd: String get() = raw.str("cwd") ?: ""
    val sessionFile: String get() = raw.str("sessionFile") ?: ""
    val sessionName: String? get() = raw.str("sessionName")
    val model: String? get() = raw.str("model")
    val thinking: String? get() = raw.str("thinking")
    val tool: String? get() = raw.str("tool")
    val version: String? get() = raw.str("version")
    val startedAt: Long? get() = raw.long("startedAt")
    val context: ContextUsage? get() = raw.obj("context")?.let(::ContextUsage)
    /** Tokens where pi will compact (window minus reserve), if known. */
    val compactAt: Long? get() = raw.long("compactAt")
    /** Asking the model for follow-up suggestions after the turn. */
    val suggesting: Boolean get() = raw.bool("suggesting")
    /** A running `subagent` tool, for the second readout line. */
    val sub: Subagent? get() = raw.obj("sub")?.let(::Subagent)

    /** Provider of the model in use. */
    val modelProvider: String? get() = raw.str("modelProvider")

    /** A provider the bridge's probe found down (`state.health[id] == false`); unknown counts as up. */
    fun providerDown(id: String?): Boolean = id != null && (raw.obj("health")?.get(id) as? JsonPrimitive)?.booleanOrNull == false

    /** The model in use does not answer: sending waits (a /command still goes). */
    val modelDown: Boolean get() = providerDown(modelProvider)

    /** Scheduled tasks switched on in Functions (bridge 0.145). */
    val schedOn: Boolean get() = raw.bool("schedOn")
    /** The task rows, soonest first, each with its last few runs. */
    val schedules: List<JsonObject> get() = raw.arr("schedules")?.mapNotNull { it as? JsonObject }.orEmpty()
    /** Id of the task running now, or null. */
    val schedRun: String? get() = raw.str("schedRun")
    /** Folder of the isolated tasks' sessions. */
    val taskDir: String get() = raw.str("taskDir") ?: ""
    /** The open session is a task's (opened from its run). */
    val task: Boolean get() = raw.bool("task")
    /** The editor's read only preset: allow rules ({tool, pattern, ro}). */
    val schedReadOnly: List<JsonObject> get() = raw.arr("schedReadOnly")?.mapNotNull { it as? JsonObject }.orEmpty()

    /** Dictation on the PC (bridge 0.147): engine, model, install progress; the key never comes. */
    val stt: JsonObject? get() = raw.obj("stt")
    /** The dictation install is running. */
    val sttBusy: Boolean get() = stt?.str("phase").let { it != null && it != "done" && it != "error" }
    /** Something can transcribe: the local model is on disk, or a server is set (web: sttUsable). */
    val sttUsable: Boolean get() = stt?.let { if (it.str("engine") == "remote") !it.str("url").isNullOrEmpty() else it.bool("ready") } ?: false

    /** Waiting for the stop summary: the send button shows a ring. */
    val summarizing: Boolean get() = raw.bool("summarizing")

    /** Messages pi holds for after the turn. */
    val followUps: Int get() = raw.obj("queue")?.arr("followUp")?.size ?: 0

    /** A trusted project with its own model or thinking: they are the project's. */
    val projectProvenance: Boolean get() {
        if (!raw.bool("projTrusted")) return false
        val ps = raw.obj("projSettings") ?: return false
        return !ps.str("defaultModel").isNullOrEmpty() || !ps.str("defaultThinkingLevel").isNullOrEmpty()
    }

    /** Known project folders, newest first. */
    val recent: List<Project> get() = raw.arr("recent")?.mapNotNull { (it as? JsonObject)?.let(::Project) }.orEmpty()

    /** The PC user's home, to show paths as ~ (never sent back). */
    val home: String? get() = raw.str("home")

    /** Folder of the plain chats (no project) on the PC. */
    val chatDir: String get() = raw.str("chatDir") ?: ""
    /** What's open is a chat, not a project. */
    val chat: Boolean get() = raw.bool("chat")
    /** A chat that isn't saved (pi with --no-session). */
    val incognito: Boolean get() = raw.bool("incognito")

    /** A conversation's cwd is the chats folder (Windows paths: no case). */
    fun isChat(cwd: String?): Boolean = !cwd.isNullOrEmpty() && chatDir.isNotEmpty() && cwd.equals(chatDir, ignoreCase = true)

    fun withoutSessionName(): BridgeState = copy(raw = raw.with("sessionName", JsonNull))
}

/** `state.context`. `percent` is null right after a compaction. */
data class ContextUsage(val raw: JsonObject) {
    val tokens: Long? get() = raw.long("tokens")
    val window: Long? get() = raw.long("window")
    val percent: Double? get() = raw.double("percent")
}

/** `state.sub`: who, how many, where it is, since when (seconds) and its context. */
data class Subagent(val raw: JsonObject) {
    val name: String get() = raw.str("name") ?: ""
    /** single | parallel | chain */
    val mode: String get() = raw.str("mode") ?: ""
    val total: Long get() = raw.long("total") ?: 0
    val done: Long get() = raw.long("done") ?: 0
    val t0: Long? get() = raw.long("t0")
    val ctx: Long? get() = raw.long("ctx")
}

/** `state.recent[]`: a project folder. */
data class Project(val raw: JsonObject) {
    val path: String get() = raw.str("path") ?: ""
    val name: String get() = raw.str("name") ?: path
}
