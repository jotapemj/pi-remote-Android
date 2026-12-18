package com.jotapeveloper.piremote.markdown

/** Inline content of a paragraph, heading, list item or table cell. */
sealed interface Span {
    data class Text(val text: String) : Span
    data class Bold(val children: List<Span>) : Span
    data class Italic(val children: List<Span>) : Span
    data class Strike(val children: List<Span>) : Span
    data class Code(val text: String) : Span
    data class Link(val children: List<Span>, val url: String) : Span
    /** A `<br>`: lines of one paragraph keep their breaks. */
    data object Break : Span
}

enum class Align { NONE, LEFT, CENTER, RIGHT }

sealed interface Block {
    data class Paragraph(val spans: List<Span>) : Block
    /** Every `#` level renders the same (web: h4). */
    data class Heading(val spans: List<Span>) : Block
    /** [start]: the first item's number, so a loose list split by blank lines keeps counting. */
    data class ListBlock(val ordered: Boolean, val items: List<List<Span>>, val start: Int = 1) : Block
    /** [open]: still streaming, the closing fence hasn't arrived. */
    data class Code(val lang: String, val text: String, val open: Boolean = false) : Block
    data class Table(val head: List<List<Span>>, val align: List<Align>, val rows: List<List<List<Span>>>) : Block
    /** A table still arriving: drawn as skeleton bars, never raw pipes. */
    data object TableSkeleton : Block
    /** A drawn ```svg fence (visuals on): [source] as typed, for copy; [drawing] cleaned. */
    data class Svg(val source: String, val drawing: SvgDrawing) : Block
}

/**
 * Port of the web client's tiny markdown (static/index.html: md, block,
 * inline, openTable, mdLive). Same rules, so a reply reads the same on
 * both. Pure function of the text: cheap to re-run on every delta.
 */
object Markdown {

    private const val HOLD = '\u0000'
    private val FENCE = Regex("```[\\s\\S]*?```|`[^`\\n]+`")
    private val FENCE_HEAD = Regex("^```([\\w+-]*)\\n?")
    private val LIST = Regex("^\\s*([-*+]|\\d+[.)])\\s+")
    private val LEAD_NUM = Regex("^\\s*(\\d+)")
    private val HEADING = Regex("^#{1,6}\\s*(.+)$")
    /** GFM separator row: |---|:--:|--:| */
    private val TSEP = Regex("^\\s*\\|?\\s*:?-+:?\\s*(\\|\\s*:?-+:?\\s*)*\\|?\\s*$")
    private val HELD = Regex("$HOLD(\\d+)$HOLD")

    /**
     * [streaming]: the text is still arriving (open table -> skeleton, open fence -> code).
     * [visuals]: svg fences are drawings; one still open is a skeleton, never raw `<svg`.
     */
    fun parse(src: String, streaming: Boolean = false, visuals: Boolean = false): List<Block> {
        if (streaming) {
            val k = openTable(src)
            if (k >= 0) return draw(parseFull(src.substring(0, k), true), visuals) + Block.TableSkeleton
        }
        return draw(parseFull(src, streaming), visuals)
    }

    /** Svg fences to drawings; one that doesn't parse stays code. Ids get v1-, v2-... */
    private fun draw(blocks: List<Block>, visuals: Boolean): List<Block> {
        if (!visuals) return blocks
        var n = 0
        return blocks.map { b ->
            when {
                b !is Block.Code -> b
                b.open -> if (Svg.mayBeSvgFence(b.lang, b.text)) Block.TableSkeleton else b
                Svg.isSvgFence(b.lang, b.text) -> Svg.clean(b.text, "v${++n}-")?.let { Block.Svg(b.text, it) } ?: b
                else -> b
            }
        }
    }

    /**
     * Start of a table still open at the end of streamed text, or -1.
     * Open = the last block (after the last blank line) ends in `|` rows.
     * Inside an unclosed code fence there is no table.
     */
    fun openTable(t: String): Int {
        if (Regex("```").findAll(t).count() % 2 == 1) return -1
        val i = t.lastIndexOf("\n\n")
        val start = if (i < 0) 0 else i + 2
        val ls = t.substring(start).split("\n")
        val k = ls.indexOfFirst { it.trimStart().startsWith("|") }
        if (k < 0 || !ls.drop(k).all { it.trimStart().startsWith("|") || it.isBlank() }) return -1
        return start + ls.take(k).sumOf { it.length + 1 }
    }

    // --- blocks

    private sealed interface Held {
        data class Fence(val lang: String, val text: String, val open: Boolean) : Held
        data class Inline(val text: String) : Held
    }

    private fun parseFull(src: String, streaming: Boolean): List<Block> {
        val store = mutableListOf<Held>()
        var text = FENCE.replace(src) { m ->
            val v = m.value
            store += if (v.startsWith("```")) fence(v, open = false) else Held.Inline(v.substring(1, v.length - 1))
            "$HOLD${store.size - 1}$HOLD"
        }
        // streaming: an unclosed fence is code in progress, not raw backticks
        if (streaming) {
            val at = text.indexOf("```")
            if (at >= 0) {
                // inline code the first pass took from inside it goes back as typed
                val raw = HELD.replace(text.substring(at)) { m ->
                    when (val h = store[m.groupValues[1].toInt()]) {
                        is Held.Inline -> "`${h.text}`"
                        is Held.Fence -> h.text
                    }
                }
                store += fence(raw + "```", open = true)
                text = text.substring(0, at) + "$HOLD${store.size - 1}$HOLD"
            }
        }
        return text.split(Regex("\n{2,}")).flatMap { chunk -> chunkBlocks(chunk, store) }
    }

    private fun fence(v: String, open: Boolean): Held.Fence {
        val head = FENCE_HEAD.find(v)
        val lang = head?.groupValues?.get(1).orEmpty()
        var body = v.substring(head?.value?.length ?: 3)
        body = body.removeSuffix("```").removeSuffix("\n")
        return Held.Fence(lang, body, open)
    }

    private fun cells(l: String): List<String> =
        l.trim().removePrefix("|").removeSuffix("|")
            .split(Regex("(?<!\\\\)\\|"))
            .map { it.trim().replace("\\|", "|") }

    private fun align(c: String): Align = when {
        Regex("^:-+:$").matches(c) -> Align.CENTER
        Regex("-+:$").containsMatchIn(c) -> Align.RIGHT
        Regex("^:-+").containsMatchIn(c) -> Align.LEFT
        else -> Align.NONE
    }

    private fun chunkBlocks(chunk: String, store: List<Held>): List<Block> {
        val lines = chunk.split("\n").filter { it.isNotBlank() }
        val out = mutableListOf<Block>()
        val para = mutableListOf<String>()
        val list = mutableListOf<String>()
        var ordered = false
        var start = 1

        fun flushP() {
            if (para.isEmpty()) return
            // lines of a paragraph keep their breaks; a held fence splits it into its own block
            val spans = mutableListOf<Span>()
            var newLine = false
            fun addText(t: String) {
                if (t.isBlank()) return
                if (newLine && spans.isNotEmpty()) spans += Span.Break
                newLine = false
                spans += inline(t, store)
            }
            for (line in para) {
                newLine = true
                var rest = line
                while (true) {
                    val m = HELD.find(rest)
                    val h = m?.let { store[it.groupValues[1].toInt()] }
                    if (m == null || h !is Held.Fence) { addText(rest); break }
                    addText(rest.substring(0, m.range.first))
                    if (spans.isNotEmpty()) out += Block.Paragraph(spans.toList())
                    spans.clear()
                    out += Block.Code(h.lang, h.text, h.open)
                    rest = rest.substring(m.range.last + 1)
                }
            }
            if (spans.isNotEmpty()) out += Block.Paragraph(spans.toList())
            para.clear()
        }

        fun flushL() {
            if (list.isEmpty()) return
            out += Block.ListBlock(ordered, list.map { inline(it, store) }, start)
            list.clear()
        }

        var i = 0
        while (i < lines.size) {
            val l = lines[i]
            val nx = lines.getOrNull(i + 1)
            val h = HEADING.find(l)
            when {
                l.contains('|') && nx != null && TSEP.matches(nx) -> {
                    flushP(); flushL()
                    val head = cells(l)
                    val al = cells(nx).map(::align)
                    val rows = mutableListOf<List<List<Span>>>()
                    i += 2
                    while (i < lines.size && lines[i].contains('|')) {
                        val r = cells(lines[i])
                        rows += head.indices.map { k -> inline(r.getOrElse(k) { "" }, store) }
                        i++
                    }
                    i--
                    out += Block.Table(head.map { inline(it, store) }, head.indices.map { al.getOrElse(it) { Align.NONE } }, rows)
                }
                h != null -> { flushP(); flushL(); out += Block.Heading(inline(h.groupValues[1], store)) }
                LIST.containsMatchIn(l) -> {
                    val num = Regex("^\\s*\\d").containsMatchIn(l)
                    if (list.isNotEmpty() && num != ordered) flushL()
                    ordered = num
                    flushP()
                    if (list.isEmpty()) start = if (num) LEAD_NUM.find(l)?.groupValues?.get(1)?.toIntOrNull() ?: 1 else 1
                    list += l.replace(LIST, "")
                }
                else -> { flushL(); para += l }
            }
            i++
        }
        flushP(); flushL()
        return out
    }

    // --- inline: same patterns and precedence as the web's inline()

    private data class Rule(val re: Regex, val make: (MatchResult, List<Held>) -> Span)

    private val rules = listOf(
        Rule(Regex("\\*\\*\\*(.+?)\\*\\*\\*", RegexOption.DOT_MATCHES_ALL)) { m, s ->
            Span.Bold(listOf(Span.Italic(inline(m.groupValues[1], s))))
        },
        Rule(Regex("\\*\\*(.+?)\\*\\*", RegexOption.DOT_MATCHES_ALL)) { m, s -> Span.Bold(inline(m.groupValues[1], s)) },
        Rule(Regex("(?<![\\w*])\\*(?!\\s)(.+?)(?<!\\s)\\*(?![\\w*])", RegexOption.DOT_MATCHES_ALL)) { m, s ->
            Span.Italic(inline(m.groupValues[1], s))
        },
        Rule(Regex("~~(.+?)~~", RegexOption.DOT_MATCHES_ALL)) { m, s -> Span.Strike(inline(m.groupValues[1], s)) },
        Rule(Regex("\\[(.+?)]\\((https?://[^\\s)]+)\\)")) { m, s -> Span.Link(inline(m.groupValues[1], s), m.groupValues[2]) },
    )

    /** Earliest match wins; on a tie, the rule listed first (as the web applies them in order). */
    private fun inline(t: String, store: List<Held>): List<Span> {
        if (t.isEmpty()) return emptyList()
        var best: Pair<MatchResult, Rule>? = null
        for (r in rules) {
            val m = r.re.find(t) ?: continue
            if (best == null || m.range.first < best.first.range.first) best = m to r
        }
        val out = mutableListOf<Span>()
        if (best == null) {
            out += plain(t, store)
        } else {
            val (m, r) = best
            out += plain(t.substring(0, m.range.first), store)
            out += r.make(m, store)
            out += inline(t.substring(m.range.last + 1), store)
        }
        return out.merged()
    }

    /** Text with held inline code put back as Code spans. */
    private fun plain(t: String, store: List<Held>): List<Span> {
        if (t.isEmpty()) return emptyList()
        val out = mutableListOf<Span>()
        var at = 0
        for (m in HELD.findAll(t)) {
            if (m.range.first > at) out += Span.Text(t.substring(at, m.range.first))
            when (val h = store[m.groupValues[1].toInt()]) {
                is Held.Inline -> out += Span.Code(h.text)
                is Held.Fence -> out += Span.Code(h.text)      // fence inside a cell: inline
            }
            at = m.range.last + 1
        }
        if (at < t.length) out += Span.Text(t.substring(at))
        return out
    }

    private fun List<Span>.merged(): List<Span> {
        val out = mutableListOf<Span>()
        for (s in this) {
            val last = out.lastOrNull()
            if (s is Span.Text && last is Span.Text) out[out.lastIndex] = Span.Text(last.text + s.text)
            else out += s
        }
        return out
    }
}
