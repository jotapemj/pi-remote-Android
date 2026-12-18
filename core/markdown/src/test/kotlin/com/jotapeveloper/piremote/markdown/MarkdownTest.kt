package com.jotapeveloper.piremote.markdown

import com.jotapeveloper.piremote.markdown.Block.Code
import com.jotapeveloper.piremote.markdown.Block.Heading
import com.jotapeveloper.piremote.markdown.Block.ListBlock
import com.jotapeveloper.piremote.markdown.Block.Paragraph
import com.jotapeveloper.piremote.markdown.Block.Table
import com.jotapeveloper.piremote.markdown.Block.TableSkeleton
import com.jotapeveloper.piremote.markdown.Span.Bold
import com.jotapeveloper.piremote.markdown.Span.Break
import com.jotapeveloper.piremote.markdown.Span.Italic
import com.jotapeveloper.piremote.markdown.Span.Link
import com.jotapeveloper.piremote.markdown.Span.Strike
import com.jotapeveloper.piremote.markdown.Span.Text
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/** Same rules as the web's md(): cases taken from what models really write. */
class MarkdownTest {

    private fun p(s: String, streaming: Boolean = false) = Markdown.parse(s, streaming)
    private fun t(s: String) = Text(s)

    // --- blocks

    @Test
    fun paragraphsSplitOnBlankLinesAndKeepLineBreaks() {
        assertEquals(
            listOf(Paragraph(listOf(t("one"), Break, t("two"))), Paragraph(listOf(t("three")))),
            p("one\ntwo\n\n\nthree"),
        )
    }

    @Test
    fun everyHeadingLevelIsOneHeading() {
        assertEquals(listOf(Heading(listOf(t("Title")))), p("### Title"))
        assertEquals(listOf(Heading(listOf(t("x")))), p("#x"))
    }

    @Test
    fun listsOrderedAndNotAndTheirSwitch() {
        assertEquals(
            listOf(
                ListBlock(false, listOf(listOf(t("a")), listOf(t("b")))),
                ListBlock(true, listOf(listOf(t("one")))),
            ),
            p("- a\n* b\n1. one"),
        )
    }

    @Test
    fun `a loose ordered list keeps counting across blank lines`() {
        // each item is its own chunk: without the start number all of them read "1."
        assertEquals(
            listOf(
                ListBlock(true, listOf(listOf(t("a"))), 1),
                ListBlock(true, listOf(listOf(t("b"))), 2),
                ListBlock(true, listOf(listOf(t("c")), listOf(t("d"))), 7),
            ),
            p("1. a\n\n2. b\n\n7. c\n8. d"),
        )
    }

    @Test
    fun fencedCodeKeepsLanguageAndText() {
        assertEquals(listOf(Code("kotlin", "val x = 1\n  y")), p("```kotlin\nval x = 1\n  y\n```"))
    }

    @Test
    fun fenceInsideAParagraphBecomesItsOwnBlock() {
        assertEquals(
            listOf(Paragraph(listOf(t("Run:"))), Code("", "ls -la"), Paragraph(listOf(t("done")))),
            p("Run:\n```\nls -la\n```\ndone"),
        )
    }

    @Test
    fun markdownInsideCodeIsLeftAlone() {
        assertEquals(listOf(Code("", "**not bold** | a | b |")), p("```\n**not bold** | a | b |\n```"))
        assertEquals(listOf(Paragraph(listOf(t("use "), Span.Code("a*b*c"), t(" here")))), p("use `a*b*c` here"))
    }

    // --- tables

    @Test
    fun tableWithAlignmentAndEscapedPipe() {
        val b = p("| a | b | c |\n|:--|:-:|--:|\n| 1 | x\\|y | 3 |").single() as Table
        assertEquals(listOf(Align.LEFT, Align.CENTER, Align.RIGHT), b.align)
        assertEquals(listOf(listOf(t("a")), listOf(t("b")), listOf(t("c"))), b.head)
        assertEquals(listOf(t("x|y")), b.rows[0][1])
    }

    @Test
    fun shortRowsArePaddedToTheHeader() {
        val b = p("| a | b |\n|---|---|\n| 1 |").single() as Table
        assertEquals(listOf(listOf(t("1")), emptyList()), b.rows[0])
    }

    @Test
    fun tableStillArrivingIsASkeletonForEveryPrefix() {
        val full = "Results:\n\n| name | value |\n|---|---|\n| a | 1 |\n| b | 2 |"
        val tableAt = full.indexOf("| name")
        for (n in tableAt + 1..full.length) {
            val blocks = p(full.substring(0, n), streaming = true)
            assertEquals(TableSkeleton, blocks.last(), "prefix $n")
            assertTrue(blocks.none { it is Paragraph && it.text().contains('|') }, "raw pipes at prefix $n")
        }
        // finished: the real table
        assertTrue(p(full).last() is Table)
    }

    @Test
    fun blankLineClosesTheStreamingTable() {
        val b = p("| a |\n|---|\n| 1 |\n\nafter", streaming = true)
        assertTrue(b.first() is Table)
        assertEquals(Paragraph(listOf(t("after"))), b.last())
    }

    // --- streaming code

    @Test
    fun unclosedFenceWhileStreamingIsOpenCode() {
        assertEquals(
            listOf(Paragraph(listOf(t("Here:"))), Code("py", "print(`a`)\nx = 1", open = true)),
            p("Here:\n```py\nprint(`a`)\nx = 1", streaming = true),
        )
    }

    @Test
    fun pipesInsideAnOpenFenceAreNotATable() {
        val b = p("```\n| a | b |\n|---|", streaming = true)
        assertEquals(listOf(Code("", "| a | b |\n|---|", open = true)), b)
    }

    // --- inline

    @Test
    fun emphasisFlavours() {
        assertEquals(listOf(Paragraph(listOf(Bold(listOf(Italic(listOf(t("both")))))))), p("***both***"))
        assertEquals(listOf(Paragraph(listOf(t("a "), Bold(listOf(t("b"))), t(" c")))), p("a **b** c"))
        assertEquals(listOf(Paragraph(listOf(Italic(listOf(t("it")))))), p("*it*"))
        assertEquals(listOf(Paragraph(listOf(Strike(listOf(t("old")))))), p("~~old~~"))
    }

    @Test
    fun starsThatAreNotEmphasis() {
        // math and globs: a star glued to a word or followed by space is literal
        assertEquals(listOf(Paragraph(listOf(t("2 * 3 * 4")))), p("2 * 3 * 4"))
        assertEquals(listOf(Paragraph(listOf(t("file*.txt and a*b")))), p("file*.txt and a*b"))
    }

    @Test
    fun onlyHttpLinks() {
        assertEquals(
            listOf(Paragraph(listOf(t("see "), Link(listOf(t("docs")), "https://pi.dev/x")))),
            p("see [docs](https://pi.dev/x)"),
        )
        assertEquals(listOf(Paragraph(listOf(t("[x](javascript:alert(1))")))), p("[x](javascript:alert(1))"))
    }

    @Test
    fun anyPrefixParsesWithoutThrowing() {
        val s = "# T\n\n**b** `c` [l](https://a.b)\n\n- x\n1. y\n\n| a | b |\n|:-:|--|\n| 1 | 2 |\n\n```js\nf()\n```\n~~s~~ *i*"
        for (n in 0..s.length) {
            try {
                p(s.substring(0, n), streaming = true)
                p(s.substring(0, n), streaming = false)
            } catch (e: Exception) {
                fail("prefix $n threw $e")
            }
        }
    }

    private fun Paragraph.text(): String = spans.joinToString("") { (it as? Text)?.text ?: "" }
}
