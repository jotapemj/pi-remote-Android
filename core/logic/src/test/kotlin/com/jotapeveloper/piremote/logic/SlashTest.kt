package com.jotapeveloper.piremote.logic

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SlashTest {
    @Test
    fun query() {
        assertEquals("", Slash.query("/", 1))
        assertEquals("na", Slash.query("/na", 3))
        assertNull(Slash.query("/name x", 7))          // writing the argument
        assertNull(Slash.query("hello", 5))
        assertEquals("", Slash.query("/my draft", 1))   // "/" put in front of a draft
    }

    @Test
    fun after() {
        assertEquals("my draft", Slash.after("/my draft", 1))
        assertEquals("", Slash.after("/new", 4))
        assertEquals("", Slash.after("", 0))
    }

    @Test
    fun parse() {
        assertEquals("name" to "Fix the bug", Slash.parse("/Name   Fix the bug "))
        assertEquals("abort" to "", Slash.parse("/abort"))
        assertNull(Slash.parse("plain"))
        assertNull(Slash.parse("/"))
    }
}
