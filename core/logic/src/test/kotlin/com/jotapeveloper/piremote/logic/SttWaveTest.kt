package com.jotapeveloper.piremote.logic

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SttWaveTest {
    @Test
    fun columnsEvery960Samples() {
        val w = SttWave(keep = 3)
        w.feed(ShortArray(959))
        assertEquals(0, w.count)
        w.feed(ShortArray(1) { 0 })
        assertEquals(1, w.count)
        // a full-scale square wave has RMS 1
        w.feed(ShortArray(960 * 4) { if (it % 2 == 0) 32767 else -32767 })
        assertEquals(5, w.count)
        assertEquals(3, w.last(10).size, "only the newest are kept")
        assertTrue(w.last(1)[0] > 0.99f)
    }

    @Test
    fun zerosMeanStillOpening() {
        val w = SttWave()
        w.feed(ShortArray(4000))
        assertTrue(w.silentStart)
        w.feed(shortArrayOf(0, 1))
        assertFalse(w.silentStart)
    }

    @Test
    fun heightScale() {
        assertEquals(0f, SttWave.height(0f))
        assertEquals(1f, SttWave.height(1f))
        // -33 dB sits half way
        assertEquals(0.5f, SttWave.height(0.0224f), 0.01f)
    }
}
