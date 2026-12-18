package com.jotapeveloper.piremote.logic

import com.jotapeveloper.piremote.protocol.ContextUsage
import com.jotapeveloper.piremote.protocol.PiJson
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Live tok/s (web: noteRate/liveRate). pi only counts tokens at message end,
 * so it is estimated: ~4 chars per token over the deltas of the last 3 s.
 */
class RateMeter(private val windowMs: Long = 3_000, private val quietMs: Long = 1_500) {
    private val win = ArrayDeque<Pair<Long, Int>>()

    fun note(now: Long, chars: Int) {
        if (chars > 0) win.addLast(now to chars)
    }

    fun clear() = win.clear()

    /** Tokens per second, or null when quiet (a tool, a pause) or too little data. */
    fun rate(now: Long): Double? {
        while (win.isNotEmpty() && now - win.first().first > windowMs) win.removeFirst()
        if (win.size < 2 || now - win.last().first > quietMs) return null
        val span = (win.last().first - win.first().first) / 1000.0
        if (span < 0.5) return null
        // the first delta only opens the window: it doesn't count
        val chars = win.drop(1).sumOf { it.second }
        return chars / 4.0 / span
    }
}

/** Web: kilo. Rounded thousands, as the context meter shows them. */
/** 950 → "950", 17_400 → "17k", 1_048_576 → "1M" (a 2^20 window is not "1049k"), 1_500_000 → "1.5M". */
fun kilo(v: Long): String = when {
    v >= 1_000_000 -> ((v / 100_000) / 10.0).toString().removeSuffix(".0") + "M"   // floored to 0.1M
    v >= 1000 -> "${(v / 1000.0).roundToInt()}k"
    else -> v.toString()
}

/** Context meter: fill 0..100 or null, its tone and label (web: paintCtx). */
data class CtxMeter(val percent: Double?, val label: String) {
    enum class Tone { OK, HOT, MAX }

    val tone: Tone
        get() = when {
            percent == null || percent <= 60 -> Tone.OK
            percent <= 85 -> Tone.HOT
            else -> Tone.MAX
        }
}

private const val SEP = "  |  "

fun ctxMeter(c: ContextUsage?): CtxMeter {
    if (c?.percent == null) {
        // no percent (just compacted): dashes; the window is still known
        return CtxMeter(null, if (c?.window != null) "- %$SEP-/${kilo(c.window!!)}" else "")
    }
    val p = c.percent!!.coerceIn(0.0, 100.0)
    val tokens = c.tokens
    val window = c.window
    return CtxMeter(p, "${p.roundToInt()}%" + if (tokens != null && window != null) "$SEP${kilo(tokens)}/${kilo(window)}" else "")
}

/** Rotating status word while the agent thinks (web: WORDS, pickWord). */
object StatusWords {
    const val ROTATE_MS = 8_000L

    private val table: Map<String, List<String>> by lazy {
        val raw = StatusWords::class.java.getResourceAsStream("words.json")!!.bufferedReader(Charsets.UTF_8).use { it.readText() }
        PiJson.parseToJsonElement(raw).jsonObject.mapValues { (_, v) ->
            v.jsonArray.map { (it as JsonPrimitive).content }
        }
    }

    /** A word other than [current]. */
    fun pick(lang: String, current: String?, random: Random = Random.Default): String {
        val list = table[lang] ?: table.getValue("en")
        var w = current
        while ((w == current || w == null) && list.size > 1) w = list[random.nextInt(list.size)]
        return w ?: list.first()
    }
}

/** Web: PREFILL_MS. Past this with nothing produced, the model is re-reading context. */
const val PREFILL_MS = 1_500L
/** Web: thinking() = working but no text in the last 700 ms. */
const val TYPING_QUIET_MS = 700L
