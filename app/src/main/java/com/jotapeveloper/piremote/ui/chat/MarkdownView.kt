package com.jotapeveloper.piremote.ui.chat

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.key
import androidx.compose.animation.core.Animatable
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.withAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.markdown.Align
import com.jotapeveloper.piremote.markdown.Block
import com.jotapeveloper.piremote.markdown.Span
import com.jotapeveloper.piremote.ui.theme.MonoData
import com.jotapeveloper.piremote.ui.theme.Pi
import com.jotapeveloper.piremote.ui.theme.PiColors
import kotlinx.coroutines.delay

/**
 * Reply text as blocks; same spacing as the web's .said (1.5 line height, .6em between).
 * [tail]: characters at the end not yet revealed (smooth mode); the text
 * fades in over the [fade] characters before them, across blocks. [enterFrom]: blocks from this index fade in
 * when they first appear (block mode).
 */
@Composable
fun MarkdownBlocks(
    blocks: List<Block>, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodyMedium, color: Color = Pi.colors.ink,
    tail: Float = Float.NEGATIVE_INFINITY, enterFrom: Int = Int.MAX_VALUE, fade: Float = REVEAL_FADE,
) {
    val cs = Pi.colors
    // the unrevealed tail spreads back over the last blocks: one that is still
    // behind the front keeps its own share instead of popping in whole
    val sizes = remember(blocks) { blocks.map { blockLen(it, cs).toFloat() } }
    // each block's own pending count; negative = the front is past its end by that
    // much, and its last characters may still be inside the fading edge
    val shares = FloatArray(blocks.size).also { sh ->
        var after = 0f
        for (i in blocks.indices.reversed()) { sh[i] = if (tail > -fade) minOf(tail - after, sizes[i]) else -Float.MAX_VALUE; after += sizes[i] }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEachIndexed { i, b ->
            // not reached by the front yet: no room taken (see RichText)
            if (tail > -fade && shares[i] >= sizes[i] && sizes[i] > 0f) return@forEachIndexed
            key(i) {
                val enter = remember { if (i >= enterFrom) Animatable(0f) else null }
                if (enter != null) LaunchedEffect(Unit) { enter.animateTo(1f, tween(typeMs(b, cs))) }
                val t = shares[i]
                // blocks without a typed tail (lists, code, tables) fade as the front crosses them
                val whole = b !is Block.Paragraph && b !is Block.Heading && b !is Block.ListBlock
                val reveal = if (whole && t > -fade) (1f - (t + fade) / (sizes[i] + fade)).coerceIn(0f, 1f) else 1f
                Box(if (enter != null || reveal < 1f) Modifier.graphicsLayer { alpha = (enter?.value ?: 1f) * reveal } else Modifier) {
                    when (b) {
                        is Block.Paragraph -> RichText(rich(b.spans, Pi.colors), style, color, tail = t, fade = fade)
                        is Block.Heading -> RichText(
                            rich(b.spans, Pi.colors), style.copy(fontSize = style.fontSize * 1.07f, lineHeight = 1.4.em, fontWeight = FontWeight.SemiBold),
                            color, Modifier.padding(top = 6.dp), tail = t, fade = fade,
                        )
                        is Block.ListBlock -> ListView(b, style, color, t, fade)
                        is Block.Code -> CodeBox(b)
                        is Block.Table -> TableView(b, style)
                        Block.TableSkeleton -> TableSkeleton()
                        is Block.Svg -> SvgBox(b, style)
                    }
                }
            }
        }
    }
}

/** Characters a block shows, to share the smooth tail out. */
internal fun blockLen(b: Block, c: PiColors): Int = when (b) {
    is Block.Paragraph -> rich(b.spans, c).length
    is Block.Heading -> rich(b.spans, c).length
    is Block.ListBlock -> b.items.sumOf { rich(it, c).length + 1 }
    is Block.Code -> b.text.length
    is Block.Table -> (b.rows + listOf(b.head)).sumOf { r -> r.sumOf { rich(it, c).length + 1 } }
    Block.TableSkeleton -> 1
    is Block.Svg -> 1                     // drawn whole: it fades in over the edge
}

/** A new block enters as fast as typing at 1400 chars/s, 90-450 ms (web: TYPE_CPS). */
private fun typeMs(b: Block, c: PiColors): Int {
    val n = when (b) {
        is Block.Paragraph -> rich(b.spans, c).length
        is Block.Code -> b.text.length
        else -> 300
    }
    return (n * 1000 / 1400).coerceIn(90, 450)
}

const val REVEAL_FADE = 24f       // the edge at slow rates; fast ones widen it (see AssistantText)

/** Hides the text past the front and grades the [REVEAL_FADE] before it from 0 to 1 (web: fadeTail). */
private fun AnnotatedString.fadeTail(pending: Float, color: Color, fade: Float, code: Color): AnnotatedString {
    if (pending <= -fade) return this
    val len = length
    val front = len - pending
    val start = kotlin.math.floor(front - fade).toInt().coerceAtLeast(0)
    if (start >= len) return this
    val src = this
    // inline code keeps its own color while it fades, never the text's
    val codes = getStringAnnotations(CODE, start, len)
    return buildAnnotatedString {
        append(src)
        fun tint(a: Float, from: Int, to: Int) {
            addStyle(SpanStyle(color = color.copy(alpha = color.alpha * a)), from, to)
            for (c in codes) {
                val x = maxOf(from, c.start); val y = minOf(to, c.end)
                if (x < y) addStyle(SpanStyle(color = code.copy(alpha = code.alpha * a)), x, y)
            }
        }
        // runs of equal alpha (32 steps): a wide edge stays a handful of spans
        var i = start
        while (i < len) {
            val q = (((front - i) / fade).coerceIn(0f, 1f) * 32f).toInt()
            if (q == 0) { tint(0f, i, len); break }
            var j = i + 1
            while (j < len && (((front - j) / fade).coerceIn(0f, 1f) * 32f).toInt() == q) j++
            if (q < 32) tint(q / 32f, i, j)
            i = j
        }
    }
}

private const val CODE = "code"

/**
 * Text whose inline code sits in rounded boxes (web: .said code, radius 4).
 * One box per line the code crosses; only up to the typing front, so a box
 * never shows ahead of its letters.
 */
@Composable
private fun RichText(text: AnnotatedString, style: TextStyle, color: Color, modifier: Modifier = Modifier, tail: Float = Float.NEGATIVE_INFINITY, fade: Float = REVEAL_FADE) {
    val bg = Pi.colors.raise
    val codes = remember(text) { text.getStringAnnotations(CODE, 0, text.length) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val draw = if (codes.isEmpty()) modifier else modifier.drawBehind {
        val l = layout ?: return@drawBehind
        val front = (text.length - kotlin.math.ceil(tail.coerceIn(0f, text.length.toFloat())).toInt()).coerceAtLeast(0)
        val r = CornerRadius(4.dp.toPx())
        // the glyphs' own height around the baseline, not the airy line box
        val h = (if (style.fontSize.isSp) style.fontSize else 14.sp).toPx() * 0.93f * 1.3f
        for (a in codes) {
            val end = minOf(a.end, front)
            if (end <= a.start) continue
            for (line in l.getLineForOffset(a.start)..l.getLineForOffset(end - 1)) {
                val from = maxOf(a.start, l.getLineStart(line))
                val lineEnd = l.getLineEnd(line, visibleEnd = true)
                val to = minOf(end, lineEnd)
                if (to <= from) continue
                val x0 = l.getHorizontalPosition(from, usePrimaryDirection = true)
                val x1 = if (to == lineEnd && to < end) l.getLineRight(line) else l.getHorizontalPosition(to, usePrimaryDirection = true)
                val top = l.getLineBaseline(line) - h * 0.76f
                drawRoundRect(bg, Offset(minOf(x0, x1), top), Size(kotlin.math.abs(x1 - x0), h), r)
            }
        }
    }
    // while revealing, it is only as tall as the line the front is on: the lines
    // still to come take no room, so the chat grows (and follows) with the reveal
    // and not in jumps with each chunk that arrives.
    // One spare line below (JP): a line opens before its words fade in, so the
    // growth never mixes with the word fade.
    val cut = if (tail <= 0f) draw else Modifier.clipToBounds().layout { m, c ->
        val p = m.measure(c)
        val l = layout
        val front = text.length - tail
        val h = when {
            l == null -> p.height
            front <= 0f -> kotlin.math.ceil(l.getLineBottom(0)).toInt()
            else -> {
                val n = l.getLineForOffset((front.toInt() - 1).coerceIn(0, text.length - 1))
                val bottom = l.getLineBottom(n)
                kotlin.math.ceil(bottom + (bottom - l.getLineTop(n))).toInt()
            }
        }.coerceAtMost(c.maxHeight)
        layout(p.width, h) { p.place(0, 0) }
    }.then(draw)
    Text(text.fadeTail(tail, color, fade, Pi.colors.lit), cut, style = style, color = color, onTextLayout = { layout = it })
}

/** Inline spans to styled text. Links open in the browser (http/https only, by the parser). */
fun rich(spans: List<Span>, c: PiColors): AnnotatedString = buildAnnotatedString {
    fun add(s: List<Span>) {
        for (x in s) when (x) {
            is Span.Text -> append(x.text)
            Span.Break -> append('\n')
            is Span.Bold -> withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { add(x.children) }
            is Span.Italic -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { add(x.children) }
            is Span.Strike -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { add(x.children) }
            // the box behind it is drawn by RichText, rounded (a span background can't be)
            is Span.Code -> withAnnotation(CODE, "") {
                withStyle(SpanStyle(fontFamily = MonoData.fontFamily, fontSize = 0.93.em, color = c.lit)) {
                    append(' '); append(x.text); append(' ')
                }
            }
            is Span.Link -> withLink(LinkAnnotation.Url(x.url, TextLinkStyles(SpanStyle(color = c.mint)))) { add(x.children) }
        }
    }
    add(spans)
}

@Composable
private fun ListView(b: Block.ListBlock, style: TextStyle, color: Color, tail: Float = Float.NEGATIVE_INFINITY, fade: Float = REVEAL_FADE) {
    val cs = Pi.colors
    val texts = remember(b) { b.items.map { rich(it, cs) } }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // the list's pending tail spreads over its items, like blocks in MarkdownBlocks
        var after = 0f
        val pend = FloatArray(texts.size)
        for (i in texts.indices.reversed()) { pend[i] = if (tail > -fade) minOf(tail - after, texts[i].length + 1f) else Float.NEGATIVE_INFINITY; after += texts[i].length + 1 }
        texts.forEachIndexed { i, text ->
            if (tail > -fade && pend[i] >= text.length + 1f) return@forEachIndexed
            Row {
                // the marker shows with the item's first letter
                val mark = if (pend[i] >= text.length) 0f else 1f
                Text(
                    if (b.ordered) "${b.start + i}." else "•", style = style, color = cs.dim.copy(alpha = cs.dim.alpha * mark),
                    modifier = Modifier.width(if (!b.ordered) 16.dp else if (b.start + b.items.size > 10) 30.dp else 22.dp),
                )
                RichText(text, style, color, tail = pend[i], fade = fade)
            }
        }
    }
}

@Composable
internal fun CodeBox(b: Block.Code) {
    val c = Pi.colors
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.box)
            .border(1.dp, c.rule, RoundedCornerShape(12.dp)),
    ) {
        Text(
            b.text, style = MonoData.copy(fontSize = 12.5.sp, lineHeight = 19.sp), color = c.boxInk, softWrap = false,
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(start = 13.dp, top = 12.dp, bottom = 12.dp, end = 52.dp),
        )
        // still arriving: nothing to copy yet
        if (!b.open) CopyButton(b.text, Modifier.align(Alignment.TopEnd).padding(8.dp))
    }
}

fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("pi remote", text))
}

/** Small square button; turns mint with a check for a moment after copying. */
@Composable
fun CopyButton(text: String, modifier: Modifier = Modifier, framed: Boolean = true) {
    val c = Pi.colors
    val context = LocalContext.current
    var done by remember { mutableStateOf(false) }
    LaunchedEffect(done) { if (done) { delay(1400); done = false } }
    val tint = if (done) c.mint else if (framed) c.headInk else c.faint
    Box(
        modifier.size(30.dp).clip(RoundedCornerShape(8.dp))
            .then(if (framed) Modifier.background(c.head).border(1.dp, if (done) c.mint else c.rule, RoundedCornerShape(8.dp)) else Modifier)
            .pressable(stringResource(if (done) R.string.copied else R.string.copy)) { copyToClipboard(context, text); done = true },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(if (done) R.drawable.ic_check else R.drawable.ic_copy), null, Modifier.size(16.dp), tint = tint)
    }
}

// --- tables: instrument grid; too wide for the chat -> one card per row (web v0.139)

private val CELL_MIN = 56.dp
private val CELL_MAX = 240.dp

/** Grid if it fits the width, cards if not. Measured again on every width or font change. */
@Composable
private fun TableView(t: Block.Table, chat: TextStyle) {
    SubcomposeLayout(Modifier.fillMaxWidth()) { cs ->
        val grid = subcompose("grid") { TableGrid(t, chat) }.first().measure(Constraints())
        val fits = grid.width <= cs.maxWidth
        val shown = if (fits) grid else subcompose("cards") { TableCards(t, chat) }.first().measure(cs.copy(minHeight = 0))
        layout(if (fits) shown.width else cs.maxWidth, shown.height) { shown.place(0, 0) }
    }
}

@Composable
private fun TableGrid(t: Block.Table, chat: TextStyle) {
    val c = Pi.colors
    // the chat's own font at .93em, 1.5 line height (web: .said table)
    val cellStyle = chat.copy(fontSize = chat.fontSize * 0.93f, lineHeight = 1.5.em)
    val cols = t.head.size
    Layout(
        content = {
            t.head.forEachIndexed { k, h ->
                Cell(rich(h, c), cellStyle.copy(fontWeight = FontWeight.SemiBold), c.amber, c.raise, t.align[k])
            }
            t.rows.forEachIndexed { r, row ->
                val bg = if (r % 2 == 1) c.surface else Color.Transparent
                row.forEachIndexed { k, cell ->
                    Cell(rich(cell, c), cellStyle, if (k == 0) c.ink else c.dim, bg, t.align[k])
                }
            }
        },
        modifier = Modifier.border(1.dp, c.rule),
    ) { measurables, _ ->
        if (cols == 0) return@Layout layout(0, 0) {}
        val min = CELL_MIN.roundToPx()
        val max = CELL_MAX.roundToPx()
        val rows = measurables.size / cols
        // column width: widest cell, wrapped at the cap
        val widths = IntArray(cols) { k ->
            (0 until rows).maxOf { r -> measurables[r * cols + k].maxIntrinsicWidth(Constraints.Infinity) }.coerceIn(min, max)
        }
        // row height from intrinsics (a Measurable may be measured once):
        // every cell of a row as tall as the tallest, so stripes and borders line up
        val heights = IntArray(rows) { r -> (0 until cols).maxOf { k -> measurables[r * cols + k].minIntrinsicHeight(widths[k]) } }
        val sized = measurables.mapIndexed { i, m -> m.measure(Constraints.fixed(widths[i % cols], heights[i / cols])) }
        layout(widths.sum(), heights.sum()) {
            var y = 0
            for (r in 0 until rows) {
                var x = 0
                for (k in 0 until cols) { sized[r * cols + k].place(x, y); x += widths[k] }
                y += heights[r]
            }
        }
    }
}

/**
 * One card per row: a short first cell (<= 40 chars in every row) is the title,
 * the rest "header value" pairs; empty cells skipped; a thin rule between cards.
 */
@Composable
private fun TableCards(t: Block.Table, chat: TextStyle) {
    val c = Pi.colors
    val style = chat.copy(fontSize = chat.fontSize * 0.93f, lineHeight = 1.5.em)
    val head = t.head.map { rich(it, c) }
    val rows = t.rows.map { r -> r.map { rich(it, c) } }
    val titled = head.size > 1 && rows.all { it.getOrNull(0)?.text?.trim()?.length ?: 0 in 1..40 }
    val from = if (titled) 1 else 0
    // label column: the widest header, at most 40% of the width
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cap = maxWidth * 0.4f
        val labelW = with(LocalDensity.current) {
            (head.drop(from).maxOfOrNull { measurer.measure(it, style).size.width } ?: 0).toDp()
        }.coerceAtMost(cap)
        Column(Modifier.fillMaxWidth()) {
            rows.forEachIndexed { i, row ->
                if (i > 0) Box(Modifier.fillMaxWidth().padding(vertical = 10.dp).height(1.dp).background(c.rule))
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (titled) RichText(row[0], style.copy(fontWeight = FontWeight.SemiBold), c.ink)
                    for (k in from until head.size) {
                        val v = row.getOrNull(k) ?: continue
                        if (v.text.isBlank()) continue
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            RichText(head[k], style, c.faint, Modifier.width(labelW))
                            RichText(v, style, c.ink, Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Cell(text: AnnotatedString, style: TextStyle, color: Color, bg: Color, align: Align) {
    Box(Modifier.background(bg).border(0.5.dp, Pi.colors.rule).padding(horizontal = 11.dp, vertical = 6.dp)) {
        RichText(text, style.copy(textAlign = when (align) {
            Align.CENTER -> TextAlign.Center
            Align.RIGHT -> TextAlign.End
            else -> TextAlign.Start
        }), color, Modifier.fillMaxWidth())
    }
}

/** A table still arriving: three bars with a slow sweep, never raw pipes (web: tskel). */
@Composable
private fun TableSkeleton() {
    val c = Pi.colors
    val sweep by rememberInfiniteTransition(label = "skel").animateFloat(
        0f, 1f, infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart), label = "sweep",
    )
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (w in listOf(0.4f, 0.9f, 0.7f)) {
            Box(
                Modifier.fillMaxWidth(w).height(14.dp).drawBehind {
                    val x = (sweep * 2.5f - 0.75f) * size.width
                    drawRoundRect(c.raise, cornerRadius = CornerRadius(7.dp.toPx()))
                    drawRoundRect(
                        Brush.horizontalGradient(listOf(Color.Transparent, c.rule, Color.Transparent), startX = x - size.width * 0.4f, endX = x + size.width * 0.4f),
                        topLeft = Offset.Zero, size = Size(size.width, size.height), cornerRadius = CornerRadius(7.dp.toPx()),
                    )
                },
            )
        }
    }
}
