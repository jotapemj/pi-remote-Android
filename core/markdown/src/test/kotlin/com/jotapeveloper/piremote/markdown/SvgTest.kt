package com.jotapeveloper.piremote.markdown

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Visuals (web v0.143, tests/visuals_probe.py): svg fences drawn, behind an allow list. */
class SvgTest {

    private val box = """<svg viewBox="0 0 200 100"><rect width="10" height="10" fill="currentColor"/></svg>"""
    private fun fence(lang: String, body: String) = "Look:\n\n```$lang\n$body\n```\n\nDone."
    private fun drawn(s: String) = Markdown.parse(s, visuals = true).filterIsInstance<Block.Svg>()

    @Test
    fun offStaysCode() {
        val b = Markdown.parse(fence("svg", box))
        assertTrue(b.any { it is Block.Code && it.lang == "svg" })
        assertTrue(b.none { it is Block.Svg })
    }

    @Test
    fun onDrawsSvgFence() {
        val d = drawn(fence("svg", box)).single()
        assertEquals(box, d.source)
        assertEquals(200f, d.drawing.width)
        assertEquals(100f, d.drawing.height)
    }

    @Test
    fun xmlHtmlOrBareFenceDrawsOnlyWhenBodyIsSvg() {
        for (l in listOf("xml", "html", "")) assertEquals(1, drawn(fence(l, box)).size, "lang '$l'")
        assertTrue(drawn(fence("xml", "<note>hi</note>")).isEmpty())
        assertTrue(drawn(fence("kotlin", box)).isEmpty())
    }

    @Test
    fun sizeFromWidthHeightWhenNoViewBox() {
        val d = Svg.clean("""<svg width="120px" height="60" style="width:9px; max-height:3px"><g/></svg>""", "v1-")!!
        assertEquals(120f, d.width); assertEquals(60f, d.height)
        assertTrue("viewBox=\"0 0 120 60\"" in d.svg)
        assertFalse("width=" in d.svg || "height=" in d.svg || "style=" in d.svg)
    }

    @Test
    fun styleRulesGoInlineThenThroughTheFilter() {
        val src = """<svg viewBox="0 0 10 10"><style>
            /* buttons */ .btn { fill:#2e2e2e; stroke:#4a4a4a } g > rect.teal, #t { fill:#0f9b8e }
            @media (x) { rect { fill:red } } .bad { fill:url(http://e/p) } text[x] { fill:blue }
            </style><rect class="btn"/><g><rect class="teal" style="opacity:.5"/></g><rect class="teal"/>
            <text id="t" class="bad">a</text></svg>"""
        val s = Svg.clean(src, "v1-")!!.svg
        assertTrue("<rect class=\"btn\" style=\"fill:#2e2e2e; stroke:#4a4a4a;\"" in s, s)
        assertTrue("<rect class=\"teal\" style=\"fill:#0f9b8e; opacity:.5\"" in s, s)
        assertTrue("<rect class=\"teal\"></rect>" in s, s)
        // url() outside the drawing drops the whole style, as any attribute
        assertTrue("id=\"v1-t\">a</text>" in s && "style" !in s.substringAfter("<text").substringBefore(">"), s)
        assertFalse("red" in s || "blue" in s || "<style" in s, s)
    }

    @Test
    fun currentColorKept() {
        assertTrue("fill=\"currentColor\"" in Svg.clean(box, "v1-")!!.svg)
    }

    @Test
    fun idsPrefixedPerDrawingWithTheirUrls() {
        val src = """<svg viewBox="0 0 10 10"><defs><marker id="a"/></defs><line marker-end="url(#a)" style="fill:url('#a')"/></svg>"""
        val d = drawn("```svg\n$src\n```\n\n```svg\n$src\n```")
        assertEquals(2, d.size)
        assertTrue("id=\"v1-a\"" in d[0].drawing.svg && "url(#v1-a)" in d[0].drawing.svg)
        assertTrue("id=\"v2-a\"" in d[1].drawing.svg && "fill:url(#v2-a)" in d[1].drawing.svg)
    }

    @Test
    fun maliciousPartsHaveNoEffect() {
        val src = """<svg viewBox="0 0 10 10" onload="x()">
            <script>alert(1)</script><style>@import url(http://e/x.css)</style>
            <foreignObject><div>hi</div></foreignObject><a href="http://e"><rect/></a>
            <image href="http://e/i.png"/><use xlink:href="#r"/>
            <rect id="r" onclick="x()" fill="url(http://e/p)" stroke="javascript:x" style="behavior:expression(x)"/>
            <circle href="#r" r="2"/></svg>"""
        val s = Svg.clean(src, "v1-")!!.svg
        for (bad in listOf("script", "style", "foreignObject", "<a", "image", "use", "onload", "onclick", "http://e", "javascript", "expression", "href"))
            assertFalse(bad in s, "$bad in $s")
        assertTrue("<rect id=\"v1-r\"" in s && "<circle r=\"2\"" in s)
    }

    @Test
    fun brokenOrNotSvgStaysCode() {
        assertNull(Svg.clean("<svg><rect></svg>", "v1-"))
        assertNull(Svg.clean("<g/>", "v1-"))
        assertNull(Svg.clean("""<!DOCTYPE svg [<!ENTITY x "y">]><svg>&x;</svg>""", "v1-"))
        val b = Markdown.parse(fence("svg", "<svg><rect></svg>"), visuals = true)
        assertTrue(b.any { it is Block.Code && it.lang == "svg" })
    }

    @Test
    fun openSvgFenceIsSkeletonNeverRaw() {
        for (part in listOf("```", "```s", "```sv", "```svg", "```svg\n","```svg\n<svg viewBox", "```\n<sv", "```html\n<svg><rect")) {
            val b = Markdown.parse("Here:\n\n$part", streaming = true, visuals = true)
            assertIs<Block.Paragraph>(b.first(), part)
            assertEquals(Block.TableSkeleton, b.last(), part)
        }
        // an open fence that isn't svg is still code
        assertIs<Block.Code>(Markdown.parse("```py\nx = 1", streaming = true, visuals = true).last())
    }

    @Test
    fun copySourceIsTheOriginal() {
        val src = """<svg viewBox="0 0 10 10" onload="x()"><script>y</script></svg>"""
        val d = drawn(fence("svg", src)).single()
        assertEquals(src, d.source)
        assertFalse("script" in d.drawing.svg)
    }
}
