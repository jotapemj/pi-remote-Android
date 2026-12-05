package com.jotapeveloper.piremote.protocol

/**
 * What the screen shows: the open project's transcript and the bridge state.
 * [ready] is false until the first snapshot arrives.
 */
data class Conversation(
    val cwd: String = "",
    val items: List<Item> = emptyList(),
    val state: BridgeState = BridgeState(),
    val ready: Boolean = false,
) {
    /** The open conversation: a snapshot of another one can't be merged. */
    val key: String get() = state.sessionFile.ifEmpty { cwd }
}

/**
 * Pure reducer: bridge message -> next conversation.
 * Returns the SAME instance when nothing changed, so observers see no update.
 */
object Reducer {

    fun reduce(c: Conversation, m: ServerMessage): Conversation = when (m) {
        is ServerMessage.Snapshot -> merge(c, m) ?: replace(m)
        is ServerMessage.ItemAdded -> add(c, m.item)
        is ServerMessage.Patch -> update(c, m.id) { it.patched(m.fields) }
        is ServerMessage.Delta -> update(c, m.id) { it.withDelta(m.delta) }
        is ServerMessage.StateChanged ->
            if (m.state == c.state) c else c.copy(state = m.state)
        ServerMessage.Cleared ->
            c.copy(items = emptyList(), state = c.state.withoutSessionName())
        ServerMessage.SuggestClear -> remove(c) { it.kind == Kind.SUGGEST }
        is ServerMessage.Drop -> remove(c) { it.id == m.id }
        // not transcript changes: the client layer handles them
        is ServerMessage.Rpc, ServerMessage.Pong, is ServerMessage.PairAsk,
        is ServerMessage.PairDone, is ServerMessage.Unknown -> c
    }

    private fun replace(s: ServerMessage.Snapshot) =
        Conversation(cwd = s.cwd, items = s.items, state = s.state, ready = true)

    /**
     * Reconnect to the same conversation without redrawing (web: mergeSnapshot).
     * Items already shown keep their instance when unchanged; a turn that ran
     * on while the link was down only gets what it lacks.
     * Null = doesn't fit (other session, restarted bridge): replace instead.
     */
    fun merge(c: Conversation, s: ServerMessage.Snapshot): Conversation? {
        if (!c.ready) return null
        if (s.cwd != c.cwd || s.state.sessionFile != c.state.sessionFile) return null

        val shown = c.items.filter { it.kind != Kind.SUGGEST }.associateBy { it.id }
        val incoming = s.items.associateBy { it.id }
        var maxMatched = Long.MIN_VALUE
        for ((id, item) in shown) {
            val other = incoming[id] ?: continue          // gone: dropped below
            if (other.kind != item.kind) return null      // ids from another bridge run
            if (id > maxMatched) maxMatched = id
        }
        // a new item in the middle of what's shown: history was rewritten
        if (s.items.any { it.id !in shown && it.id < maxMatched }) return null

        val items = s.items.map { inc -> shown[inc.id]?.takeIf { it == inc } ?: inc }
        // suggestions aren't in snapshots: keep them unless newer items followed
        val snapMax = s.items.maxOfOrNull { it.id } ?: Long.MIN_VALUE
        val kept = c.items.filter { it.kind == Kind.SUGGEST && it.id > snapMax }
        val all = items + kept

        val sameItems = all.size == c.items.size && all.indices.all { all[it] === c.items[it] }
        if (sameItems && s.state == c.state) return c
        return c.copy(items = if (sameItems) c.items else all, state = s.state)
    }

    private fun add(c: Conversation, item: Item): Conversation {
        val i = c.items.indexOfLast { it.id == item.id }
        if (i >= 0) {                                     // re-sent: replace in place
            if (c.items[i] == item) return c
            return c.copy(items = c.items.toMutableList().also { it[i] = item })
        }
        return c.copy(items = c.items + item)
    }

    private inline fun update(c: Conversation, id: Long, f: (Item) -> Item): Conversation {
        val i = c.items.indexOfLast { it.id == id }      // streaming hits the tail
        if (i < 0) return c                               // unknown id: ignore, like the web
        val next = f(c.items[i])
        if (next == c.items[i]) return c
        return c.copy(items = c.items.toMutableList().also { it[i] = next })
    }

    private inline fun remove(c: Conversation, pred: (Item) -> Boolean): Conversation {
        val kept = c.items.filterNot(pred)
        return if (kept.size == c.items.size) c else c.copy(items = kept)
    }
}
