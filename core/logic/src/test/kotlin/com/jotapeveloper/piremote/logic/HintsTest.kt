package com.jotapeveloper.piremote.logic

import kotlin.test.Test
import kotlin.test.assertEquals

class HintsTest {
    @Test
    fun hintsAtTheEndBecomeRows() {
        val s = splitHints("Done.\n\n<hint: run tests>\n- <hint>open PR</hint>\n\n", streaming = false)
        assertEquals(SplitHints("Done.", listOf("run tests", "open PR")), s)
    }

    @Test
    fun halfTypedMarkerIsHiddenWhileStreaming() {
        assertEquals("Done.", visibleText("Done.\n<hi", streaming = true))
        assertEquals("Done.", visibleText("Done.\n<hint: run te", streaming = true))
    }

    @Test
    fun hintInsideProseStays() {
        val t = "Use <hint: x> like this.\nMore text"
        assertEquals(SplitHints(t, emptyList()), splitHints(t, false))
    }

    @Test
    fun junkCloserIsTrimmed() {
        assertEquals(listOf("go"), splitHints("a\n<hint: go</hint>", false).hints)
    }
}
