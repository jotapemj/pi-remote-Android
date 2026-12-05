package com.jotapeveloper.piremote.ui.chat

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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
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

/** Reply text as blocks; same spacing as the web's .said (1.5 line height, .6em between). */
@Composable
fun MarkdownBlocks(blocks: List<Block>, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodyMedium, color: Color = Pi.colors.ink) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (b in blocks) {
            when (b) {
                is Block.Paragraph -> Text(rich(b.spans, Pi.colors), style = style, color = color)
                is Block.Heading -> Text(
                    rich(b.spans, Pi.colors), style = style.copy(fontSize = style.fontSize * 1.07f, lineHeight = 1.4.em),
                    fontWeight = FontWeight.SemiBold, color = color, modifier = Modifier.padding(top = 6.dp),
                )
                is Block.ListBlock -> ListView(b, style, color)
                is Block.Code -> CodeBox(b)
                is Block.Table -> TableView(b)
                Block.TableSkeleton -> TableSkeleton()
            }
        }
    }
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
            is Span.Code -> withStyle(
                SpanStyle(fontFamily = MonoData.fontFamily, fontSize = 0.93.em, background = c.raise, color = c.lit),
            ) { append(' '); append(x.text); append(' ') }
            is Span.Link -> withLink(LinkAnnotation.Url(x.url, TextLinkStyles(SpanStyle(color = c.mint)))) { add(x.children) }
        }
    }
    add(spans)
}

@Composable
private fun ListView(b: Block.ListBlock, style: TextStyle, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        b.items.forEachIndexed { i, spans ->
            Row {
                Text(
                    if (b.ordered) "${i + 1}." else "•", style = style, color = Pi.colors.dim,
                    modifier = Modifier.width(if (b.ordered) 22.dp else 16.dp),
                )
                Text(rich(spans, Pi.colors), style = style, color = color)
            }
        }
    }
}

@Composable
private fun CodeBox(b: Block.Code) {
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

// --- tables: instrument grid, data in mono; own horizontal scroll when wide

private val CELL_MIN = 56.dp
private val CELL_MAX = 240.dp

@Composable
private fun TableView(t: Block.Table) {
    val c = Pi.colors
    val cellStyle = MonoData.copy(fontSize = 12.5.sp, lineHeight = 19.sp)
    val cols = t.head.size
    Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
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
}

@Composable
private fun Cell(text: AnnotatedString, style: TextStyle, color: Color, bg: Color, align: Align) {
    Box(Modifier.background(bg).border(0.5.dp, Pi.colors.rule).padding(horizontal = 11.dp, vertical = 6.dp)) {
        Text(
            text, style = style, color = color, modifier = Modifier.fillMaxWidth(),
            textAlign = when (align) {
                Align.CENTER -> TextAlign.Center
                Align.RIGHT -> TextAlign.End
                else -> TextAlign.Start
            },
        )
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
