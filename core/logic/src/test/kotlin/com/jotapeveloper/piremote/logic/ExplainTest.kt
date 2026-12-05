package com.jotapeveloper.piremote.logic

import com.jotapeveloper.piremote.protocol.PiJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Test
import kotlin.test.assertEquals

/** explain_cases.json comes from running the web's own explain() on these commands. */
class ExplainTest {
    @Test
    fun matchesTheWebClient() {
        val raw = javaClass.getResourceAsStream("/explain_cases.json")!!.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val all = PiJson.parseToJsonElement(raw).jsonObject
        var n = 0
        for ((lang, cases) in all) for (c in cases as JsonArray) {
            val (tool, detail, want) = c as JsonArray
            val expected = (want as JsonArray).map { (it as JsonPrimitive).content }
            val got = Explain.explain((tool as JsonPrimitive).content, (detail as JsonPrimitive).content, lang)
            assertEquals(expected, got, "$lang: ${detail.content}")
            n++
        }
        assertEquals(42, n)
    }

    @Test
    fun piecesKeepQuotes() {
        assertEquals(listOf("echo \"a; b\"", "ls"), Explain.pieces("echo \"a; b\" && ls"))
        assertEquals(listOf("a", "b", "c"), Explain.pieces("a | b || c"))
    }

    @Test
    fun nothingToSay() {
        assertEquals(emptyList(), Explain.explain("bash", "", "en"))
        assertEquals(emptyList(), Explain.explain("bash", "> out.txt", "en"))
    }
}
