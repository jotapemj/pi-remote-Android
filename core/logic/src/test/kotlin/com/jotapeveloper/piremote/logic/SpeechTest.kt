package com.jotapeveloper.piremote.logic

import com.jotapeveloper.piremote.protocol.Item
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals

class SpeechTest {
    private fun item(id: Long, kind: String, text: String = "", streaming: Boolean = false) =
        Item(id, buildJsonObject { put("id", id); put("kind", kind); put("text", text); put("streaming", JsonPrimitive(streaming)) })

    @Test
    fun takesTheWholeTurnSinceTheUser() {
        val items = listOf(item(1, "user", "q1"), item(2, "assistant", "old"), item(3, "user", "q2"),
            item(4, "assistant", "first"), item(5, "tool"), item(6, "thinking", "hmm"), item(7, "assistant", "second"))
        assertEquals("first\n\nsecond", turnSaid(items, 7))
    }

    @Test
    fun skipsStreamingAndEmpty() {
        val items = listOf(item(1, "user"), item(2, "assistant", "  "), item(3, "assistant", "done"), item(4, "assistant", "half", true))
        assertEquals("done", turnSaid(items, 3))
    }

    @Test
    fun unknownIdSaysNothing() = assertEquals("", turnSaid(listOf(item(1, "assistant", "x")), 9))
}
