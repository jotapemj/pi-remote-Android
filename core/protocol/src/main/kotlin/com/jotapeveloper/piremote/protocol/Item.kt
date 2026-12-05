package com.jotapeveloper.piremote.protocol

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Transcript item kinds the bridge emits (`item.kind`). */
object Kind {
    const val USER = "user"
    const val ASSISTANT = "assistant"
    const val THINKING = "thinking"
    const val TOOL = "tool"
    const val ASK = "ask"
    const val NOTE = "note"
    /** Ephemeral: never in the bridge log, so never in a snapshot. */
    const val SUGGEST = "suggest"
}

/**
 * One transcript item. The raw object is kept whole: the bridge patches
 * arbitrary fields, and typed views are read on demand.
 * Immutable: every change returns a new instance, unchanged ones keep
 * their identity (Compose skips them).
 */
data class Item(val id: Long, val data: JsonObject) {
    val kind: String get() = data.str("kind") ?: ""
    val text: String get() = data.str("text") ?: ""
    val streaming: Boolean get() = data.bool("streaming")
    val t: Long? get() = data.long("t")

    fun patched(fields: JsonObject): Item = copy(data = data.merged(fields))

    fun withDelta(delta: String): Item =
        if (delta.isEmpty()) this else copy(data = data.with("text", JsonPrimitive(text + delta)))

    companion object {
        /** Null when the object has no numeric id: such an item can't be patched. */
        fun from(obj: JsonObject): Item? = obj.long("id")?.let { Item(it, obj) }
    }
}
