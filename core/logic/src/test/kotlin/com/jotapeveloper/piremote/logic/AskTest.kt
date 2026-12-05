package com.jotapeveloper.piremote.logic

import com.jotapeveloper.piremote.protocol.Item
import com.jotapeveloper.piremote.protocol.PiJson
import kotlinx.serialization.json.jsonObject
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AskTest {
    private fun ask(json: String) = Ask(Item(1, PiJson.parseToJsonElement(json).jsonObject))

    @Test
    fun titleSplitsIntoHeadAndMeta() {
        val a = ask("""{"kind":"ask","method":"select","title":"Allow bash?\ntool: bash\ncommand: rm -rf x\n","detail":"rm -rf x"}""")
        assertEquals("Allow bash?", a.head)
        assertEquals("tool: bash", a.meta)   // the line repeating the command goes
    }

    @Test
    fun closedStates() {
        assertFalse(ask("""{"rid":"r1"}""").closed)
        assertTrue(ask("""{"answered":"yes"}""").closed)
        assertTrue(ask("""{"expired":true}""").closed)
    }

    @Test
    fun answerKeepsRidAsSent() {
        val m = answerMessage(PiJson.parseToJsonElement("7"), AskChoice.YES)
        assertEquals("""{"type":"answer","rid":7,"choice":"__yes__"}""", m.toString())
        val q = answerMessage(PiJson.parseToJsonElement("\"a\""), "{}", "x")
        assertEquals("""{"type":"answer","rid":"a","choice":"{}","label":"x"}""", q.toString())
    }

    private val quiz = ask(
        """{"quiz":[
          {"header":"Scope","question":"Which?","options":[{"label":"A"},{"label":"B","description":"b"}],"recommended":2},
          {"question":"Pick","options":[{"label":"X"},{"label":"Y"}],"multiSelect":true},
          {"question":"Skip me","options":[{"label":"Z"}]}
        ]}""",
    ).quiz!!

    @Test
    fun quizParses() {
        assertEquals(3, quiz.size)
        assertEquals(2, quiz[0].recommended)
        assertEquals("b", quiz[0].options[1].description)
        assertTrue(quiz[1].multiSelect)
    }

    @Test
    fun draftsBehaveLikeTheWeb() {
        var single = QuizDraft().pick(0, multi = false).pick(1, multi = false)
        assertEquals(listOf(1), single.sel)
        single = single.write("own", multi = false)
        assertEquals(emptyList(), single.sel)            // free text replaces the pick
        var multi = QuizDraft().pick(0, true).pick(1, true).pick(0, true)
        assertEquals(listOf(1), multi.sel)
        multi = multi.write("more", true)
        assertEquals(listOf(1), multi.sel)               // in a multi-select both stay
        assertFalse(QuizDraft().done)
        assertTrue(QuizDraft(skipped = true).done)
    }

    @Test
    fun quizJsonAndLabel() {
        val drafts = listOf(QuizDraft(sel = listOf(1)), QuizDraft(sel = listOf(0, 1), other = " more "), QuizDraft(skipped = true))
        val r = Quiz.results(quiz, drafts)
        assertEquals(
            """{"answers":[{"selected":["B"]},{"selected":["X","Y"],"other":"more"},{"skipped":true}]}""",
            Quiz.json(r),
        )
        assertEquals("B · X, Y, more · skipped", Quiz.label(r, "skipped"))
    }

    @Test
    fun answersFromTheBridgeReadBack() {
        val a = ask("""{"quizAnswers":[{"selected":["B"]},null,{"skipped":true}]}""")
        assertEquals("B ·  · omitida", Quiz.label(a.quizAnswers!!, "omitida"))
    }
}
