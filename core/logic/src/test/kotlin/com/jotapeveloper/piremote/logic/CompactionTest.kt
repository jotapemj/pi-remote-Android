package com.jotapeveloper.piremote.logic

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CompactionTest {
    private val c = Compaction(window = 200_000, maxTokens = 32_000, saved = CompDraft(true, 16_384, 20_000))

    @Test
    fun knee() {
        assertEquals(40_000, c.knee)
        assertEquals(40_000, c.maxReserve)
        // the summary stops growing at maxTokens
        assertEquals(32_000, c.summary(50_000))
        assertEquals(13_107, c.summary(16_384))
    }

    @Test
    fun presets() {
        assertEquals(26_667, c.presetKeep(Compaction.Preset.BALANCED))
        assertEquals(Compaction.Preset.BALANCED, c.which(CompDraft(true, 40_000, 26_667)))
        assertNull(c.which(CompDraft(true, 30_000, 26_667)))
    }

    @Test
    fun limits() {
        // a third of the window caps the recent context
        assertEquals(66_667, c.maxKeep(16_384))
        val d = c.clamp(CompDraft(true, 100_000, 500_000))
        assertEquals(40_000, d.reserve)
        assertEquals(66_667, d.keepRecent)
        assertEquals(200_000 - 40_000 - 32_000 - 26_667, c.cycle(40_000, 26_667))
    }

    @Test
    fun savedReserveAboveKnee() {
        val big = Compaction(200_000, 32_000, CompDraft(true, 60_000, 20_000))
        assertEquals(60_000, big.maxReserve)
    }

    @Test
    fun kiloText() {
        assertEquals("27k", kilo(26_667))
        assertEquals("900", kilo(900))
    }
}
