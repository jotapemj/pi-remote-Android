package com.jotapeveloper.piremote.logic

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** What compaction is set to (pi's settings.json "compaction"). */
data class CompDraft(val enabled: Boolean, val reserve: Int, val keepRecent: Int)

/**
 * pi's compaction rules (core/compaction), from the web: it cuts at window
 * - reserve, and the summary gets min(0.8 * reserve, the model's maxTokens).
 * Past the KNEE (maxTokens * 1.25) more reserve buys no more summary, it
 * only cuts earlier. Presets move only the recent context; the reserve goes
 * to the knee.
 */
class Compaction(val window: Int, val maxTokens: Int, private val saved: CompDraft) {
    enum class Preset(val share: Double) { AGGRESSIVE(1.0 / 15), BALANCED(2.0 / 15), CONSERVATIVE(4.0 / 15) }

    val knee: Int get() = ((if (maxTokens > 0) maxTokens else 16384) * 1.25).roundToInt()

    fun summary(r: Int): Int = min(floor(0.8 * r).toInt(), if (maxTokens > 0) maxTokens else Int.MAX_VALUE)

    /** The reserve slider stops at the knee, unless the file already holds more. */
    val maxReserve: Int get() = maxOf(MIN_RESERVE + 1, knee, saved.reserve)

    /** Hard limit S + K < window - reserve; a third of the window keeps it precise. */
    fun maxKeep(r: Int): Int {
        val hard = window - r - summary(r) - MIN_RESERVE
        return max(MIN_KEEP + 1, min((window / 3.0).roundToInt(), hard))
    }

    /** Work tokens between two compactions. */
    fun cycle(r: Int, k: Int): Int = max(0, (window - r) - (summary(r) + k))

    fun presetKeep(p: Preset): Int = (window * p.share).roundToInt()

    /** The preset that matches the draft, if any. */
    fun which(d: CompDraft): Preset? =
        if (d.reserve != knee) null else Preset.entries.firstOrNull { d.keepRecent == presetKeep(it) }

    /** Keep within the reserve's limit. */
    fun clamp(d: CompDraft): CompDraft {
        val r = d.reserve.coerceIn(MIN_RESERVE, maxReserve)
        return d.copy(reserve = r, keepRecent = d.keepRecent.coerceIn(MIN_KEEP, maxKeep(r)))
    }

    companion object {
        const val MIN_RESERVE = 4096
        const val MIN_KEEP = 2000
    }
}

/** 12k, 900 (web: kilo). */
fun kilo(v: Int): String = if (v >= 1000) "${(v / 1000.0).roundToInt()}k" else "$v"
