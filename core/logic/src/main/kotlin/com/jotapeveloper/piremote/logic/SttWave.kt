package com.jotapeveloper.piremote.logic

import kotlin.math.log10
import kotlin.math.sqrt

/**
 * The recording bar's wave (web: sttFeed, sttWave): one column of RMS level
 * per 60 ms of 16 kHz audio, the newest last.
 */
class SttWave(val keep: Int = 400) {
    private val cols = ArrayDeque<Float>()
    private var acc = 0.0
    private var n = 0
    /** Columns made so far: the bar slides one step for each. */
    var count = 0L
        private set

    /** Nothing but exact zeros yet: a Bluetooth mic still opening its link. */
    var silentStart = true
        private set

    @Synchronized
    fun feed(s: ShortArray, len: Int = s.size) {
        for (i in 0 until len) {
            val v = s[i] / 32768.0
            if (silentStart && s[i].toInt() != 0) silentStart = false
            acc += v * v
            if (++n == COL) {
                cols.addLast(sqrt(acc / COL).toFloat())
                if (cols.size > keep) cols.removeFirst()
                acc = 0.0; n = 0; count++
            }
        }
    }

    /** The newest [max] columns, oldest first. */
    @Synchronized
    fun last(max: Int): List<Float> = cols.toList().takeLast(max)

    /**
     * The newest columns into [out], oldest first, without allocating (drawn
     * every frame: a list per frame fed the GC, a hitch every ~500 ms).
     * Returns [count] at that moment; the columns filled are min(out.size, count, keep).
     */
    @Synchronized
    fun copyLast(out: FloatArray): Long {
        val k = minOf(out.size, cols.size)
        val off = cols.size - k
        for (i in 0 until k) out[i] = cols[off + i]
        return count
    }

    companion object {
        /** Samples per column: 60 ms at 16 kHz. */
        const val COL = 960

        /** Column height 0..1: -52 dB is the floor, 38 dB of range; under 0.08 draws a dot. */
        fun height(rms: Float): Float {
            val db = 20 * log10(rms + 1e-6f)
            return ((db + 52) / 38).coerceIn(0f, 1f)
        }
    }
}
