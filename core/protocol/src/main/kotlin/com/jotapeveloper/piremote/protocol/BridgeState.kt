package com.jotapeveloper.piremote.protocol

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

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

    fun withoutSessionName(): BridgeState = copy(raw = raw.with("sessionName", JsonNull))
}

/** `state.context`. `percent` is null right after a compaction. */
data class ContextUsage(val raw: JsonObject) {
    val tokens: Long? get() = raw.long("tokens")
    val window: Long? get() = raw.long("window")
    val percent: Double? get() = raw.double("percent")
}
