package com.jotapeveloper.piremote.markdown

import org.w3c.dom.Element
import org.w3c.dom.Node
import javax.xml.parsers.DocumentBuilderFactory

/** A drawing ready to paint: [svg] already cleaned; [width] x [height] is its viewBox size. */
data class SvgDrawing(val svg: String, val width: Float, val height: Float)

/**
 * Allow list for SVG the agent draws (web v0.143: visuals). Anything not on
 * the list goes, with its content. Same rules as the web, even if the engine
 * runs no scripts.
 */
object Svg {

    private val TAGS = setOf(
        "svg", "g", "defs", "title", "desc", "rect", "circle", "ellipse", "line", "polyline", "polygon", "path",
        "text", "tspan", "marker", "linearGradient", "radialGradient", "stop", "clipPath", "mask", "pattern",
    )
    private val BAD_VALUE = Regex("javascript:|@import|expression\\(", RegexOption.IGNORE_CASE)
    private val URL = Regex("url\\(\\s*(['\"]?)(.*?)\\1\\s*\\)", RegexOption.IGNORE_CASE)
    private val LOCAL = Regex("^#[\\w.:-]+$")
    private val ROOT_SIZE = Regex("^\\s*(max-)?(width|height)\\s*:.*$", RegexOption.IGNORE_CASE)
    private val COMPOUND = Regex("^([a-zA-Z*][\\w-]*)?((?:[.#][\\w-]+)*)$")
    private val NUM = Regex("^\\s*([0-9]*\\.?[0-9]+)\\s*(px)?\\s*$")

    /** Should this fence be drawn: `svg`, or `xml`/`html`/none with a body that starts with `<svg`. */
    fun isSvgFence(lang: String, body: String): Boolean {
        val l = lang.lowercase()
        return l == "svg" || (l in setOf("xml", "html", "") && body.trimStart().startsWith("<svg"))
    }

    /** Same, for a fence still arriving: a body that may yet become `<svg` counts too. */
    fun mayBeSvgFence(lang: String, body: String): Boolean {
        val l = lang.lowercase()
        if (l == "svg") return true
        val b = body.trimStart()
        // "```sv": the language is still being typed
        if (b.isEmpty() && listOf("svg", "xml", "html").any { it.startsWith(l) && it != l }) return true
        if (l !in setOf("xml", "html", "")) return false
        return b.isNotEmpty() && (b.startsWith("<svg") || "<svg".startsWith(b))
    }

    /** Cleaned drawing, or null if it doesn't parse or its root isn't svg (then it stays code). */
    fun clean(src: String, prefix: String): SvgDrawing? {
        // no DTDs: no entities to expand, no external files
        if (src.contains("<!DOCTYPE", true) || src.contains("<!ENTITY", true)) return null
        val root = try {
            val f = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
                isExpandEntityReferences = false
                isValidating = false
            }
            f.newDocumentBuilder().apply { setErrorHandler(object : org.xml.sax.helpers.DefaultHandler() {
                override fun fatalError(e: org.xml.sax.SAXParseException) = throw e
            }) }
                .parse(src.trim().byteInputStream(Charsets.UTF_8)).documentElement
        } catch (_: Exception) { return null }
        if (root == null || root.tagName != "svg") return null
        // the drawing's <style> doesn't survive: its rules go inline first (web: svgInline)
        val styles = root.getElementsByTagName("style")
        val css = (0 until styles.length).joinToString("\n") { styles.item(it).textContent.orEmpty() }
        if (css.isNotBlank()) inline(root, css)

        // size: the viewBox, or one made from width/height
        val vb = root.getAttribute("viewBox").split(Regex("[\\s,]+")).filter { it.isNotEmpty() }.mapNotNull { it.toFloatOrNull() }
        val (w, h) = when {
            vb.size == 4 && vb[2] > 0 && vb[3] > 0 -> vb[2] to vb[3]
            else -> {
                val ww = NUM.find(root.getAttribute("width"))?.groupValues?.get(1)?.toFloatOrNull()
                val hh = NUM.find(root.getAttribute("height"))?.groupValues?.get(1)?.toFloatOrNull()
                if (ww != null && hh != null && ww > 0 && hh > 0) ww to hh else 300f to 150f
            }
        }
        val out = StringBuilder()
        write(root, prefix, out, top = true, viewBox = if (vb.size == 4 && vb[2] > 0 && vb[3] > 0) null else "0 0 ${n(w)} ${n(h)}")
        return SvgDrawing(out.toString(), w, h)
    }

    /**
     * Each rule's declarations copied in front of the style of what it matches,
     * in file order, no specificity (as the web). Selectors: tag, .class, #id,
     * *, compounds of them, descendant and child; any other rule is skipped.
     */
    private fun inline(root: Element, css: String) {
        val add = LinkedHashMap<Element, StringBuilder>()
        val all = buildList { fun walk(e: Element) { add(e); for (k in 0 until e.childNodes.length) (e.childNodes.item(k) as? Element)?.let(::walk) }; walk(root) }
        // no comments, no at-rules (an @media block and its rules go whole)
        var text = Regex("/\\*[\\s\\S]*?\\*/").replace(css, "")
        val rules = mutableListOf<Pair<String, String>>()
        var i = 0
        while (i < text.length) {
            val open = text.indexOf('{', i).takeIf { it >= 0 } ?: break
            val head = text.substring(i, open).trim()
            // the block's end, nested braces counted
            var depth = 1; var j = open + 1
            while (j < text.length && depth > 0) { if (text[j] == '{') depth++ else if (text[j] == '}') depth--; j++ }
            if (!head.startsWith("@") && depth == 0) rules += head to text.substring(open + 1, j - 1).trim()
            i = j
        }
        for ((sel, body) in rules) {
            if (body.isEmpty() || '{' in body) continue
            val decl = if (body.endsWith(";")) body else "$body;"
            for (one in sel.split(',')) {
                val parts = parseSelector(one.trim()) ?: continue
                for (e in all) if (matches(e, parts, parts.lastIndex)) add.getOrPut(e) { StringBuilder() }.append(decl).append(' ')
            }
        }
        for ((e, d) in add) e.setAttribute("style", (d.toString() + e.getAttribute("style")).trim())
    }

    /** Compounds with the combinator before each (' ' or '>'); null if unsupported. */
    private fun parseSelector(s: String): List<Pair<Char, String>>? {
        if (s.isEmpty()) return null
        val out = mutableListOf<Pair<Char, String>>()
        var comb = ' '
        for (tok in s.replace(">", " > ").split(Regex("\\s+")).filter { it.isNotEmpty() }) {
            if (tok == ">") { if (out.isEmpty()) return null; comb = '>'; continue }
            if (!COMPOUND.matches(tok)) return null
            out += comb to tok; comb = ' '
        }
        return out.takeIf { it.isNotEmpty() && comb == ' ' }
    }

    private fun matchesOne(e: Element, c: String): Boolean {
        val m = COMPOUND.find(c) ?: return false
        val tag = m.groupValues[1]
        if (tag.isNotEmpty() && tag != "*" && !tag.equals(e.tagName, true)) return false
        val classes = e.getAttribute("class").split(Regex("\\s+")).toSet()
        return Regex("[.#][\\w-]+").findAll(m.groupValues[2]).all { p ->
            if (p.value[0] == '.') p.value.substring(1) in classes else e.getAttribute("id") == p.value.substring(1)
        }
    }

    private fun matches(e: Element, parts: List<Pair<Char, String>>, k: Int): Boolean {
        if (!matchesOne(e, parts[k].second)) return false
        if (k == 0) return true
        var p = e.parentNode as? Element
        if (parts[k].first == '>') return p != null && matches(p, parts, k - 1)
        while (p != null) { if (matches(p, parts, k - 1)) return true; p = p.parentNode as? Element }
        return false
    }

    private fun n(f: Float) = if (f == f.toLong().toFloat()) f.toLong().toString() else f.toString()

    private fun write(e: Element, prefix: String, out: StringBuilder, top: Boolean = false, viewBox: String? = null) {
        out.append('<').append(e.tagName)
        if (top) out.append(" xmlns=\"http://www.w3.org/2000/svg\"")
        if (viewBox != null) out.append(" viewBox=\"").append(viewBox).append('"')
        val attrs = e.attributes
        for (k in 0 until attrs.length) {
            val a = attrs.item(k)
            val name = a.nodeName
            val low = name.lowercase()
            var v = a.nodeValue
            if (low.startsWith("on") || low == "href" || low.endsWith(":href") || low == "xmlns" || low.startsWith("xmlns:")) continue
            if (top && low in setOf("width", "height")) continue
            // the root keeps its style, without a size: the viewBox sets that
            if (top && low == "style") v = v.split(';').filterNot { ROOT_SIZE.matches(it) }.joinToString(";").trim(';', ' ')
            if (v.isEmpty() && low == "style") continue
            if (viewBox != null && low == "viewbox") continue
            if (BAD_VALUE.containsMatchIn(v)) continue
            val urls = URL.findAll(v).toList()
            if (urls.any { !LOCAL.matches(it.groupValues[2].trim()) }) continue
            // ids per drawing, so two drawings never share one
            if (urls.isNotEmpty()) v = URL.replace(v) { m -> "url(#$prefix${m.groupValues[2].trim().substring(1)})" }
            if (low == "id") v = prefix + v
            out.append(' ').append(name).append("=\"").append(esc(v, attr = true)).append('"')
        }
        out.append('>')
        val kids = e.childNodes
        for (k in 0 until kids.length) {
            val c = kids.item(k)
            when (c.nodeType) {
                Node.ELEMENT_NODE -> if ((c as Element).tagName in TAGS) write(c, prefix, out)
                Node.TEXT_NODE, Node.CDATA_SECTION_NODE -> out.append(esc(c.nodeValue, attr = false))
            }
        }
        out.append("</").append(e.tagName).append('>')
    }

    private fun esc(s: String, attr: Boolean): String = buildString(s.length) {
        for (ch in s) when (ch) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> if (attr) append("&quot;") else append(ch)
            else -> append(ch)
        }
    }
}
