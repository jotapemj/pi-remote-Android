package com.jotapeveloper.piremote.logic

import kotlinx.serialization.json.JsonArray
import com.jotapeveloper.piremote.protocol.bool
import com.jotapeveloper.piremote.protocol.long
import com.jotapeveloper.piremote.protocol.str
import kotlinx.serialization.json.JsonObject

/** A background task (bridge bg_view): bg_run, or bg_watch with events and a deadline. */
data class BgTask(val raw: JsonObject) {
    val id: Long get() = raw.long("id") ?: -1
    val label: String get() = raw.str("label") ?: raw.str("command").orEmpty()
    val command: String get() = raw.str("command").orEmpty()
    /** running | done | failed | killed */
    val status: String get() = raw.str("status") ?: "killed"
    val code: Long? get() = raw.long("code")
    val started: Long get() = raw.long("started") ?: 0
    val ended: Long? get() = raw.long("ended")
    val watch: Boolean get() = raw.bool("watch")
    val events: Long get() = raw.long("events") ?: 0
    /** timeout | noisy for a watch that ended on its own. */
    val reason: String? get() = raw.str("reason")
    val running: Boolean get() = status == "running"

    companion object {
        fun list(a: JsonArray?): List<BgTask> = a.orEmpty().mapNotNull { (it as? JsonObject)?.let(::BgTask) }
    }
}

/** 42s, 3m 5s, 1h 2m (web: bgAgo). */
fun bgAgo(ms: Long): String {
    val s = maxOf(0L, Math.round(ms / 1000.0))
    return when {
        s < 60 -> "${s}s"
        s < 3600 -> "${s / 60}m ${s % 60}s"
        else -> "${s / 3600}h ${s % 3600 / 60}m"
    }
}

/** What a task's state line says; the screen fills in the words. */
sealed interface BgState {
    data class Running(val ago: String) : BgState
    data class Watching(val ago: String, val events: Long) : BgState
    data object Expired : BgState
    data object Noisy : BgState
    data object Done : BgState
    data class Failed(val code: Long?) : BgState
    data object Killed : BgState
}

fun BgTask.state(now: Long): BgState = when {
    running && watch -> BgState.Watching(bgAgo(now - started), events)
    running -> BgState.Running(bgAgo(now - started))
    reason == "timeout" -> BgState.Expired
    reason == "noisy" -> BgState.Noisy
    status == "done" -> BgState.Done
    status == "failed" -> BgState.Failed(code)
    else -> BgState.Killed
}

/** Finished ones, the last to end first (web: the "done" section). */
fun List<BgTask>.finishedNewestFirst(): List<BgTask> = filter { !it.running }.sortedByDescending { it.ended ?: it.started }

/** Shell colouring classes (web: shHtml): command, string, variable, operator, comment, plain. */
enum class Sh { CMD, STR, VAR, OP, COMMENT, PLAIN }

/**
 * A shell command cut into coloured pieces. Short tokenizer, not a parser:
 * strings only within their line (a stray apostrophe in a heredoc doesn't
 * tint the rest); the command is the first word after a line start, |, ||,
 * &&, ; or (.
 */
object Shell {
    private val VAR = Regex("""^\$(\{[^}\n]*\}|\w+)""")
    private val REDIR = Regex("""^(\d*>>?(&\d+|&-)?|\d*<<?-?)""")
    private val OPER = Regex("""^(\|\||&&|;;|[|;&()])""")
    private val WORD = Regex("""^[^\s'"|;&()<>]+""")
    private val FLAG = Regex("""^--?[\w-]""")

    fun tokens(src: String): List<Pair<Sh, String>> {
        val out = mutableListOf<Pair<Sh, String>>()
        fun add(k: Sh, t: String) {
            // plain runs merge so the result stays short
            if (k == Sh.PLAIN && out.lastOrNull()?.first == Sh.PLAIN) out[out.lastIndex] = Sh.PLAIN to out.last().second + t
            else out += k to t
        }
        var i = 0
        var head = true
        val n = src.length
        while (i < n) {
            val ch = src[i]
            val rest = src.substring(i)
            if (ch == '\n') { add(Sh.PLAIN, "\n"); i++; head = true; continue }
            if (ch == ' ' || ch == '\t') { add(Sh.PLAIN, ch.toString()); i++; continue }
            if (ch == '#' && (i == 0 || src[i - 1].isWhitespace())) {
                val e = src.indexOf('\n', i).let { if (it < 0) n else it }
                add(Sh.COMMENT, src.substring(i, e)); i = e; continue
            }
            if (ch == '\'' || ch == '"') {
                var j = i + 1
                while (j < n && src[j] != ch && src[j] != '\n') {
                    if (ch == '"' && src[j] == '\\') j++
                    j++
                }
                if (j < n && src[j] == ch) { add(Sh.STR, src.substring(i, j + 1)); i = j + 1; head = false; continue }
            }
            if (ch == '$') VAR.find(rest)?.let { add(Sh.VAR, it.value); i += it.value.length; head = false; continue }
            REDIR.find(rest)?.value?.takeIf { it.isNotEmpty() && (it.contains('<') || it.contains('>')) }?.let {
                add(Sh.OP, it); i += it.length; continue
            }
            OPER.find(rest)?.value?.let { add(Sh.OP, it); i += it.length; if (it != ")") head = true; continue }
            val w = WORD.find(rest)?.value
            if (w == null) { add(Sh.PLAIN, ch.toString()); i++; continue }   // unclosed quote, \r
            when {
                head && '=' !in w -> { add(Sh.CMD, w); head = false }
                FLAG.containsMatchIn(w) -> add(Sh.OP, w)
                else -> add(Sh.PLAIN, w)
            }
            i += w.length
        }
        return out
    }
}
