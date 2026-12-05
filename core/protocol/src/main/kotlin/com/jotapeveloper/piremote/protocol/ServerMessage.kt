package com.jotapeveloper.piremote.protocol

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** Everything the bridge sends over `/ws`. */
sealed interface ServerMessage {
    /** Whole conversation: sent on connect and after a session switch. */
    data class Snapshot(val cwd: String, val items: List<Item>, val state: BridgeState) : ServerMessage
    data class ItemAdded(val item: Item) : ServerMessage
    data class Patch(val id: Long, val fields: JsonObject) : ServerMessage
    /** Streamed text appended to an assistant or thinking item. */
    data class Delta(val id: Long, val delta: String) : ServerMessage
    data class StateChanged(val state: BridgeState) : ServerMessage
    /** New session: transcript emptied. */
    data object Cleared : ServerMessage
    data object SuggestClear : ServerMessage
    /** A send was undone; [restore] puts [text] back in the composer. */
    data class Drop(val id: Long, val restore: Boolean, val text: String) : ServerMessage
    /** Reply to a command; matched by [command] name only (no request id). */
    data class Rpc(val command: String, val data: JsonObject) : ServerMessage
    data object Pong : ServerMessage
    data class PairAsk(val raw: JsonObject) : ServerMessage
    data class PairDone(val raw: JsonObject) : ServerMessage
    data class Unknown(val type: String, val raw: JsonObject) : ServerMessage

    companion object {
        private val EMPTY = JsonObject(emptyMap())

        /** Never throws on a well-formed object; malformed JSON returns null. */
        fun parse(text: String): ServerMessage? {
            val obj = try {
                PiJson.parseToJsonElement(text).jsonObject
            } catch (_: Exception) {
                return null
            }
            return parse(obj)
        }

        fun parse(m: JsonObject): ServerMessage = when (val type = m.str("type") ?: "") {
            "snapshot" -> Snapshot(
                cwd = m.str("cwd") ?: "",
                items = m.arr("items").orEmpty().mapNotNull { (it as? JsonObject)?.let(Item::from) },
                state = BridgeState(m.obj("state") ?: EMPTY),
            )
            "item" -> m.obj("item")?.let(Item::from)?.let(::ItemAdded) ?: Unknown(type, m)
            "patch" -> m.long("id")?.let { Patch(it, m.obj("fields") ?: EMPTY) } ?: Unknown(type, m)
            "delta" -> m.long("id")?.let { Delta(it, m.str("delta") ?: "") } ?: Unknown(type, m)
            "state" -> StateChanged(BridgeState(m.obj("state") ?: EMPTY))
            "cleared" -> Cleared
            "suggest_clear" -> SuggestClear
            "drop" -> m.long("id")?.let { Drop(it, m.bool("restore"), m.str("text") ?: "") } ?: Unknown(type, m)
            "rpc" -> Rpc(m.str("command") ?: "", m.obj("data") ?: EMPTY)
            "pong" -> Pong
            "pair_ask" -> PairAsk(m)
            "pair_done" -> PairDone(m)
            else -> Unknown(type, m)
        }
    }
}
