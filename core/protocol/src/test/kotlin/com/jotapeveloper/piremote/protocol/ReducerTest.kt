package com.jotapeveloper.piremote.protocol

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ReducerTest {

    // --- helpers: messages written as the bridge sends them

    private fun msg(json: String) = ServerMessage.parse(json)!!

    private fun run(vararg lines: String, from: Conversation = Conversation()) =
        lines.fold(from) { c, l -> Reducer.reduce(c, msg(l)) }

    private val state = """{"running":false,"cwd":"C:/p","sessionFile":"C:/s/a.jsonl","sessionName":"demo"}"""

    private fun snapshot(items: String, st: String = state, cwd: String = "C:/p") =
        """{"type":"snapshot","cwd":"$cwd","state":$st,"items":[$items]}"""

    private val user1 = """{"id":1,"kind":"user","text":"hi","t":1}"""
    private val asst2 = """{"id":2,"kind":"assistant","text":"Hel","streaming":true,"t":2}"""

    // --- streaming

    @Test
    fun deltasAppendOnceWithoutDuplication() {
        val c = run(
            snapshot(user1),
            """{"type":"item","item":$asst2}""",
            """{"type":"delta","id":2,"delta":"lo "}""",
            """{"type":"delta","id":2,"delta":"there"}""",
            """{"type":"patch","id":2,"fields":{"streaming":false,"stats":{"turn":{"input":5}}}}""",
        )
        val a = c.items.last()
        assertEquals("Hello there", a.text)
        assertEquals(false, a.streaming)
        assertTrue(a.data.containsKey("stats"))
    }

    @Test
    fun deltaOnUnknownIdIsIgnored() {
        val c0 = run(snapshot(user1))
        assertSame(c0, Reducer.reduce(c0, msg("""{"type":"delta","id":99,"delta":"x"}""")))
    }

    @Test
    fun firstSnapshotMakesItReady() {
        val c = run(snapshot(user1))
        assertTrue(c.ready)
        assertEquals("demo", c.state.sessionName)
        assertEquals(listOf(1L), c.items.map { it.id })
    }

    // --- reconnect without flicker

    @Test
    fun identicalSnapshotChangesNothing() {
        val c0 = run(snapshot("$user1,$asst2"))
        val c1 = Reducer.reduce(c0, msg(snapshot("$user1,$asst2")))
        assertSame(c0, c1, "same content must not emit a new conversation")
    }

    @Test
    fun turnThatRanOnWhileOfflineOnlyGetsWhatItLacks() {
        val c0 = run(snapshot("$user1,$asst2"))
        val later = snapshot(
            "$user1," +
                """{"id":2,"kind":"assistant","text":"Hello there","streaming":false,"t":2},""" +
                """{"id":3,"kind":"tool","name":"bash","status":"done","t":3}""",
            st = state.replace("\"running\":false", "\"running\":true"),
        )
        val c1 = Reducer.reduce(c0, msg(later))
        assertSame(c0.items[0], c1.items[0], "unchanged item keeps its instance")
        assertNotSame(c0.items[1], c1.items[1])
        assertEquals("Hello there", c1.items[1].text)
        assertEquals(listOf(1L, 2L, 3L), c1.items.map { it.id })
        assertTrue(c1.state.running)
    }

    @Test
    fun otherSessionReplacesEverything() {
        val c0 = run(snapshot("$user1,$asst2"))
        val other = state.replace("a.jsonl", "b.jsonl")
        val c1 = Reducer.reduce(c0, msg(snapshot("""{"id":7,"kind":"user","text":"x"}""", st = other)))
        assertEquals(listOf(7L), c1.items.map { it.id })
    }

    @Test
    fun restartedBridgeWithClashingIdsReplaces() {
        val c0 = run(snapshot("$user1,$asst2"))
        // id 2 is now a tool: ids come from a new bridge run
        val c1 = Reducer.reduce(c0, msg(snapshot("""$user1,{"id":2,"kind":"tool","name":"read"}""")))
        assertEquals("tool", c1.items[1].kind)
    }

    @Test
    fun itemsGoneFromSnapshotAreDropped() {
        val c0 = run(snapshot("$user1,$asst2"))
        val c1 = Reducer.reduce(c0, msg(snapshot(user1)))
        assertEquals(listOf(1L), c1.items.map { it.id })
        assertSame(c0.items[0], c1.items[0])
    }

    // --- ephemeral suggestions

    private val sugg3 = """{"type":"item","item":{"id":3,"kind":"suggest","items":["a","b","c"]}}"""

    @Test
    fun suggestionsSurviveAReconnectWithNothingNew() {
        val c0 = run(snapshot("$user1,$asst2"), sugg3)
        val c1 = Reducer.reduce(c0, msg(snapshot("$user1,$asst2")))
        assertSame(c0, c1)
        assertEquals("suggest", c1.items.last().kind)
    }

    @Test
    fun suggestionsGoWhenNewerItemsArrivedOffline() {
        val c0 = run(snapshot("$user1,$asst2"), sugg3)
        val c1 = Reducer.reduce(c0, msg(snapshot("""$user1,$asst2,{"id":4,"kind":"user","text":"next"}""")))
        assertTrue(c1.items.none { it.kind == "suggest" })
    }

    @Test
    fun suggestClearRemovesThem() {
        val c = run(snapshot("$user1,$asst2"), sugg3, """{"type":"suggest_clear"}""")
        assertEquals(listOf(1L, 2L), c.items.map { it.id })
    }

    // --- other messages

    @Test
    fun dropRemovesTheUndoneSend() {
        val c = run(snapshot("$user1,$asst2"), """{"type":"drop","id":1,"restore":true,"text":"hi"}""")
        assertEquals(listOf(2L), c.items.map { it.id })
    }

    @Test
    fun clearedEmptiesAndForgetsTheName() {
        val c = run(snapshot("$user1,$asst2"), """{"type":"cleared"}""")
        assertTrue(c.items.isEmpty())
        assertEquals(null, c.state.sessionName)
    }

    @Test
    fun equalStateIsNoChange() {
        val c0 = run(snapshot(user1))
        assertSame(c0, Reducer.reduce(c0, msg("""{"type":"state","state":$state}""")))
    }

    @Test
    fun unknownAndMalformedNeverCrash() {
        assertTrue(ServerMessage.parse("""{"type":"from_the_future","x":1}""") is ServerMessage.Unknown)
        assertEquals(null, ServerMessage.parse("not json"))
        assertTrue(ServerMessage.parse("""{"type":"patch"}""") is ServerMessage.Unknown)
    }

    @Test
    fun rpcCarriesCommandAndData() {
        val m = msg("""{"type":"rpc","command":"git_status","data":{"error":"not a repo"}}""")
        m as ServerMessage.Rpc
        assertEquals("git_status", m.command)
        assertEquals("not a repo", m.data.str("error"))
    }
}
