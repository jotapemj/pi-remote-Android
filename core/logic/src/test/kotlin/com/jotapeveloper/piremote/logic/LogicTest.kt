package com.jotapeveloper.piremote.logic

import com.jotapeveloper.piremote.protocol.ContextUsage
import com.jotapeveloper.piremote.protocol.Item
import com.jotapeveloper.piremote.protocol.PiJson
import kotlinx.serialization.json.jsonObject
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LogicTest {

    private fun item(json: String): Item = Item.from(PiJson.parseToJsonElement(json).jsonObject)!!
    private val utc: ZoneId = ZoneOffset.UTC
    private fun at(h: Int, m: Int = 0, day: Int = 1) =
        LocalDateTime.of(2026, 1, day, h, m).toInstant(ZoneOffset.UTC).toEpochMilli()

    // --- rows

    @Test
    fun stepsFoldIntoRunsAndTextClosesThem() {
        val items = listOf(
            item("""{"id":1,"kind":"user","text":"go"}"""),
            item("""{"id":2,"kind":"thinking","text":"hm"}"""),
            item("""{"id":3,"kind":"tool","name":"bash","status":"done"}"""),
            item("""{"id":4,"kind":"assistant","text":"ok"}"""),
            item("""{"id":5,"kind":"tool","name":"read","status":"running"}"""),
        )
        val rows = buildRows(items, running = true, zone = utc)
        assertEquals(listOf("i1", "g2", "i4", "g5"), rows.map { it.key })
        assertFalse((rows[1] as Row.Run).live)
        assertTrue((rows[3] as Row.Run).live)
        assertFalse((buildRows(items, running = false, zone = utc)[3] as Row.Run).live)
    }

    @Test
    fun userBashAndBackgroundRowsAreNotSteps() {
        val items = listOf(
            item("""{"id":1,"kind":"tool","name":"bash"}"""),
            item("""{"id":2,"kind":"tool","name":"bash (direct)"}"""),
            item("""{"id":3,"kind":"tool","name":"bg_run","bgTask":1}"""),
            item("""{"id":4,"kind":"tool","name":"bash"}"""),
        )
        assertEquals(listOf("g1", "i2", "i3", "g4"), buildRows(items, false, utc).map { it.key })
    }

    @Test
    fun runKeyStaysWhileItGrows() {
        val a = listOf(item("""{"id":7,"kind":"tool","name":"bash"}"""))
        val b = a + item("""{"id":8,"kind":"tool","name":"read"}""")
        assertEquals(buildRows(a, true, utc).single().key, buildRows(b, true, utc).single().key)
    }

    @Test
    fun timeSeparatorAfterAPauseOnlyBeforeTheUser() {
        val items = listOf(
            item("""{"id":1,"kind":"user","t":${at(9)}}"""),
            item("""{"id":2,"kind":"assistant","t":${at(9, 1)}}"""),
            item("""{"id":3,"kind":"note","t":${at(13)}}"""),
            item("""{"id":4,"kind":"user","t":${at(12, 30)}}"""),
            item("""{"id":5,"kind":"user","t":${at(13)}}"""),
        )
        val rows = buildRows(items, false, utc)
        assertEquals(listOf("i1", "i2", "i3", "t4", "i4", "i5"), rows.map { it.key })
    }

    @Test
    fun separatorRules() {
        assertFalse(sepNeeded(0, at(9), utc))                       // nothing before
        assertFalse(sepNeeded(at(9), at(11, 59), utc))              // under 3 h, same day
        assertTrue(sepNeeded(at(9), at(12), utc))                   // 3 h
        assertFalse(sepNeeded(at(23, 50), at(0, 10, day = 2), utc)) // midnight, 20 min
        assertTrue(sepNeeded(at(23, 20), at(0, 0, day = 2), utc))   // new day, 40 min
        assertFalse(sepNeeded(at(10), at(9), utc))                  // clock going back
    }

    // --- run label

    @Test
    fun labelCountsLikeTheWeb() {
        val steps = listOf(
            item("""{"id":1,"kind":"thinking","secs":4.4}"""),
            item("""{"id":2,"kind":"tool","name":"bash","args":{"command":"ls"}}"""),
            item("""{"id":3,"kind":"tool","name":"bash","args":{"command":"pwd"}}"""),
            item("""{"id":4,"kind":"tool","name":"read","args":{"path":"src/a.py"}}"""),
            item("""{"id":5,"kind":"tool","name":"read","args":{"path":"C:\\x\\a.py"}}"""),
            item("""{"id":6,"kind":"tool","name":"edit","args":{"path":"b.kt"},"added":4,"removed":1}"""),
            item("""{"id":7,"kind":"tool","name":"edit","args":{"path":"b.kt"},"added":2,"removed":0}"""),
            item("""{"id":8,"kind":"tool","name":"send_file","files":[{"name":"r.pdf"},{"name":"s.mp3"}]}"""),
        )
        val l = runLabel(steps)
        assertEquals(
            listOf(
                LabelPart.Thought(4, false), LabelPart.Ran(2), LabelPart.Read("a.py", 1),
                LabelPart.Edited("b.kt", 1), LabelPart.Sent(null, 2),
            ),
            l.parts,
        )
        assertEquals(6, l.added); assertEquals(1, l.removed); assertEquals(1, l.edits)
    }

    @Test
    fun thinkingLabelEdges() {
        val long = listOf(item("""{"id":1,"kind":"thinking","secs":95}"""))
        assertEquals(listOf(LabelPart.Thought(2, true)), runLabel(long).parts)
        val old = listOf(item("""{"id":1,"kind":"thinking"}"""))
        assertEquals(listOf(LabelPart.Reasoning), runLabel(old).parts)
        assertTrue(runLabel(old, showThinking = false).isEmpty)
        // still thinking: no clause yet
        assertTrue(runLabel(listOf(item("""{"id":1,"kind":"thinking","streaming":true}"""))).isEmpty)
        assertEquals(Duration(1, false), thoughtDuration(0.2))
        assertEquals(Duration(3, true), thoughtDuration(170.0))
    }

    @Test
    fun toolKindsAndGist() {
        assertEquals(ToolKind.TERMINAL, toolKind("bash"))
        assertEquals(ToolKind.READ, toolKind("read"))
        assertEquals(ToolKind.EDIT, toolKind("write"))
        assertEquals(ToolKind.SEARCH, toolKind("grep"))
        assertEquals(ToolKind.SEND_FILE, toolKind("send_file"))
        assertEquals(ToolKind.OTHER, toolKind("subagent"))
        assertEquals("ls -la", gist(PiJson.parseToJsonElement("""{"command":"  ls -la "}""").jsonObject))
        assertEquals("""{"x":1}""", gist(PiJson.parseToJsonElement("""{"x":1}""").jsonObject))
    }

    // --- notes, tokens, readout

    @Test
    fun notesAreWordedByKeyWithFallbacks() {
        val n = item("""{"id":1,"kind":"note","key":"retrying","args":{"n":2,"max":3},"text":"raw"}""")
        assertEquals("retrying 2/3", Notes.text(n, "en"))
        assertEquals("retrying 2/3", Notes.text(n, "xx"))
        assertNotEquals(Notes.text(n, "en"), Notes.text(n, "es"))
        assertEquals("raw", Notes.text(item("""{"id":2,"kind":"note","key":"nope","text":"raw"}"""), "en"))
        val missing = item("""{"id":3,"kind":"note","key":"extension","args":{"err":null}}""")
        assertEquals("extension: ", Notes.text(missing, "en"))
    }

    @Test
    fun tokenCounts() {
        assertEquals("950", kTokens(950))
        assertEquals("1.2k", kTokens(1234))
        assertEquals("2k", kTokens(2000))
        assertEquals("12k", kTokens(12345))
        assertEquals("128k", kilo(128_000))
        // a 2^20 window read "1049k": millions go to M, floored to 0.1
        assertEquals("1M", kilo(1_048_576L))
        assertEquals("1.5M", kilo(1_500_000L))
        assertEquals("999k", kilo(999_000L))
    }

    @Test
    fun rateNeedsSteadyText() {
        val r = RateMeter()
        r.note(0, 40)
        assertNull(r.rate(0))
        r.note(500, 40); r.note(1000, 40)
        assertEquals(20.0, r.rate(1000)!!, 0.01)     // 80 chars / 4 / 1 s
        assertNull(r.rate(2600))                     // quiet for 1.6 s
    }

    @Test
    fun contextMeter() {
        fun ctx(j: String) = ctxMeter(ContextUsage(PiJson.parseToJsonElement(j).jsonObject))
        assertEquals(CtxMeter(42.0, "42%  |  54k/128k"), ctx("""{"percent":42,"tokens":54000,"window":128000}"""))
        assertEquals(CtxMeter.Tone.HOT, ctx("""{"percent":70}""").tone)
        assertEquals(CtxMeter.Tone.MAX, ctx("""{"percent":90}""").tone)
        assertEquals(CtxMeter(null, "- %  |  -/128k"), ctx("""{"percent":null,"window":128000}"""))
        assertEquals(CtxMeter(null, ""), ctxMeter(null))
    }

    @Test
    fun statusWordChanges() {
        val a = StatusWords.pick("es", null, Random(1))
        val b = StatusWords.pick("es", a, Random(1))
        assertNotEquals(a, b)
        assertTrue(StatusWords.pick("xx", null).isNotEmpty())
    }
}
