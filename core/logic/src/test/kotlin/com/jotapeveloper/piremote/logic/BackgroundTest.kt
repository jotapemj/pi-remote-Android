package com.jotapeveloper.piremote.logic

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Test
import kotlin.test.assertEquals

class BackgroundTest {
    private fun task(json: String) = BgTask(Json.parseToJsonElement(json) as JsonObject)

    @Test
    fun ago() {
        assertEquals("42s", bgAgo(42_000))
        assertEquals("3m 5s", bgAgo(185_000))
        assertEquals("1h 2m", bgAgo(3_720_000))
        assertEquals("0s", bgAgo(-5))
    }

    @Test
    fun states() {
        assertEquals(BgState.Running("10s"), task("""{"id":1,"status":"running","started":0}""").state(10_000))
        assertEquals(BgState.Watching("10s", 3), task("""{"id":1,"status":"running","started":0,"watch":true,"events":3}""").state(10_000))
        assertEquals(BgState.Expired, task("""{"id":1,"status":"done","watch":true,"reason":"timeout"}""").state(0))
        assertEquals(BgState.Failed(2), task("""{"id":1,"status":"failed","code":2}""").state(0))
        assertEquals(BgState.Killed, task("""{"id":1,"status":"killed"}""").state(0))
    }

    @Test
    fun finishedOrder() {
        val l = listOf(
            task("""{"id":1,"status":"done","started":1,"ended":5}"""),
            task("""{"id":2,"status":"running","started":2}"""),
            task("""{"id":3,"status":"failed","started":3,"ended":9}"""),
        )
        assertEquals(listOf(3L, 1L), l.finishedNewestFirst().map { it.id })
    }

    @Test
    fun shell() {
        val t = Shell.tokens("""npm run build --prod && echo "ok ${'$'}HOME" 2>&1 | tee 'log' # done""")
        val of = { k: Sh -> t.filter { it.first == k }.map { it.second } }
        assertEquals(listOf("npm", "echo", "tee"), of(Sh.CMD))
        assertEquals(listOf("\"ok \$HOME\"", "'log'"), of(Sh.STR))
        assertEquals(listOf("--prod", "&&", "2>&1", "|"), of(Sh.OP))
        assertEquals(listOf("# done"), of(Sh.COMMENT))
        // nothing lost
        assertEquals("""npm run build --prod && echo "ok ${'$'}HOME" 2>&1 | tee 'log' # done""", t.joinToString("") { it.second })
    }

    @Test
    fun shellLines() {
        val t = Shell.tokens("cd /x\nFOO=1 make \$TARGET")
        assertEquals(listOf("cd", "make"), t.filter { it.first == Sh.CMD }.map { it.second })   // FOO=1 is not the command
        assertEquals(listOf("\$TARGET"), t.filter { it.first == Sh.VAR }.map { it.second })
    }
}
