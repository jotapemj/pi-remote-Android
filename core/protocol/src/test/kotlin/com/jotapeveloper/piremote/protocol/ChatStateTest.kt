package com.jotapeveloper.piremote.protocol

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ChatStateTest {
    private fun st(json: String) = BridgeState(Json.parseToJsonElement(json) as JsonObject)

    @Test fun chatFields() {
        val s = st("""{"chatDir":"C:/x/chats","chat":true,"incognito":true}""")
        assertEquals("C:/x/chats", s.chatDir)
        assertTrue(s.chat)
        assertTrue(s.incognito)
    }

    @Test fun oldBridgeHasNoChats() {
        val s = st("""{"cwd":"C:/p"}""")
        assertEquals("", s.chatDir)
        assertFalse(s.chat)
        assertFalse(s.incognito)
        assertFalse(s.isChat("C:/p"))
    }

    @Test fun chatPathIgnoresCase() {
        val s = st("""{"chatDir":"C:/x/Chats"}""")
        assertTrue(s.isChat("c:/X/chats"))
        assertFalse(s.isChat("C:/x/proj"))
        assertFalse(s.isChat(""))
        assertFalse(s.isChat(null))
    }
}
