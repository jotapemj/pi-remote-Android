package com.jotapeveloper.piremote.logic

import com.jotapeveloper.piremote.protocol.Item
import com.jotapeveloper.piremote.protocol.Kind
import com.jotapeveloper.piremote.protocol.double
import java.time.Instant
import java.time.ZoneId

/** One row of the chat list. [key] is stable across deltas and snapshot merges. */
sealed interface Row {
    val key: String

    data class Single(val item: Item) : Row {
        override val key get() = "i${item.id}"
    }

    /** Consecutive agent steps folded into one line (web: .toolgroup). */
    data class Run(val steps: List<Item>, val live: Boolean) : Row {
        // keyed by its first step: it keeps its place while it grows
        override val key get() = "g${steps.first().id}"
    }

    /** Date line before the user's message after a pause (web: timeSep). */
    data class TimeSep(val t: Long, val beforeId: Long) : Row {
        override val key get() = "t$beforeId"
    }
}

/** Web: SEP_GAP and SEP_DAY_GAP. */
const val SEP_GAP_MS = 3 * 3600_000L
const val SEP_DAY_GAP_MS = 30 * 60_000L

private val CONV_KINDS = setOf(Kind.USER, Kind.ASSISTANT, Kind.THINKING, Kind.TOOL)

/** A pause = 3 h, or a new day with at least 30 min (a chat across midnight is not cut). */
fun sepNeeded(prev: Long, t: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean {
    if (prev <= 0 || t <= 0 || t <= prev) return false
    val gap = t - prev
    val sameDay = Instant.ofEpochMilli(prev).atZone(zone).toLocalDate() ==
        Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
    return gap >= SEP_GAP_MS || (!sameDay && gap >= SEP_DAY_GAP_MS)
}

/**
 * Flat items to chat rows, as the web's render/groupToolRun leave the feed:
 * steps fold into runs (reasoning doesn't break a run), anything else closes
 * it, and the run at the very end is live while the turn runs.
 */
fun buildRows(items: List<Item>, running: Boolean, zone: ZoneId = ZoneId.systemDefault()): List<Row> {
    val rows = ArrayList<Row>(items.size)
    val run = ArrayList<Item>()
    var convT = 0L

    fun close(live: Boolean) {
        if (run.isEmpty()) return
        rows += Row.Run(run.toList(), live)
        run.clear()
    }

    for (it in items) {
        val t = it.t ?: 0L
        if (isStep(it)) {
            run += it
        } else {
            close(false)
            if (it.kind == Kind.USER && sepNeeded(convT, t, zone)) rows += Row.TimeSep(t, it.id)
            rows += Row.Single(it)
        }
        if (it.kind in CONV_KINDS && t > convT) convT = t
    }
    close(running)
    return rows
}

/** Seconds a thinking item took (bridge field `secs`), when known. */
val Item.thinkSecs: Double? get() = data.double("secs")
