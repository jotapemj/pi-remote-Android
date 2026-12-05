package com.jotapeveloper.piremote.logic

import com.jotapeveloper.piremote.protocol.Item
import com.jotapeveloper.piremote.protocol.Kind
import kotlin.math.max
import kotlin.math.roundToInt

/** One clause of a run's label; the app words it in the user's language. */
sealed interface LabelPart {
    /** "Thought for N s|min" (short units: the label packs many things). */
    data class Thought(val n: Int, val minutes: Boolean) : LabelPart
    data class Ran(val count: Int) : LabelPart
    /** [one]: the only file, shown in mono; otherwise [count] files. */
    data class Read(val one: String?, val count: Int) : LabelPart
    data class Edited(val one: String?, val count: Int) : LabelPart
    data class Sent(val one: String?, val count: Int) : LabelPart
    /** Loose reasoning without seconds (old history). */
    data object Reasoning : LabelPart
}

/** Web: groupLabel. [added]/[removed] only shown when [edits] > 0. */
data class RunLabel(val parts: List<LabelPart>, val added: Long, val removed: Long, val edits: Int) {
    val isEmpty get() = parts.isEmpty()
}

fun runLabel(steps: List<Item>, showThinking: Boolean = true): RunLabel {
    var secs = 0.0
    var cmds = 0
    var thinks = 0
    var add = 0L
    var rem = 0L
    val reads = LinkedHashSet<String>()
    val edits = LinkedHashSet<String>()
    val sent = LinkedHashSet<String>()
    for (it in steps) {
        if (it.kind == Kind.THINKING) {
            secs += it.thinkSecs ?: 0.0
            if (!it.streaming) thinks++
            continue
        }
        val tool = Tool(it)
        if (tool.name == "send_file") { sent += tool.sentNames; continue }
        val path = tool.path
        when {
            tool.kind == ToolKind.READ && path != null -> reads += baseName(path)
            tool.kind == ToolKind.EDIT && path != null -> {
                edits += baseName(path)
                add += tool.added ?: 0
                rem += tool.removed ?: 0
            }
            else -> cmds++
        }
    }
    val parts = mutableListOf<LabelPart>()
    val think = thinks > 0 && showThinking
    if (think && secs > 0) {
        val s = max(1, secs.roundToInt())
        parts += if (s < 60) LabelPart.Thought(s, false) else LabelPart.Thought((s / 60.0).roundToInt(), true)
    }
    if (cmds > 0) parts += LabelPart.Ran(cmds)
    if (reads.isNotEmpty()) parts += LabelPart.Read(reads.singleOrNull(), reads.size)
    if (edits.isNotEmpty()) parts += LabelPart.Edited(edits.singleOrNull(), edits.size)
    if (sent.isNotEmpty()) parts += LabelPart.Sent(sent.singleOrNull(), sent.size)
    if (think && parts.isEmpty()) parts += LabelPart.Reasoning
    return RunLabel(parts, add, rem, edits.size)
}

/** Web: thoughtLabel. Thinking row: seconds under a minute, then minutes. */
data class Duration(val n: Int, val minutes: Boolean)

fun thoughtDuration(secs: Double): Duration =
    if (secs < 60) Duration(max(1, secs.roundToInt()), false)
    else Duration((secs / 60).roundToInt(), true)

/** Web: tokLine. 1234 -> "1.2k", 12345 -> "12k". */
fun kTokens(v: Long): String =
    if (v < 1000) v.toString()
    else {
        val k = v / 1000.0
        val s = if (v < 10_000) String.format(java.util.Locale.ROOT, "%.1f", k) else k.roundToInt().toString()
        s.removeSuffix(".0") + "k"
    }
