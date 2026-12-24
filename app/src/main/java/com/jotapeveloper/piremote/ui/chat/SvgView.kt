package com.jotapeveloper.piremote.ui.chat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Typeface
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.jotapeveloper.piremote.R
import kotlinx.coroutines.delay
import java.io.File
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.caverock.androidsvg.RenderOptions
import com.caverock.androidsvg.SVG
import com.caverock.androidsvg.SVGExternalFileResolver
import com.jotapeveloper.piremote.markdown.Block
import com.jotapeveloper.piremote.ui.theme.Pi

private const val CHAT_FONT = "pichat"

/**
 * A drawn svg fence (web v0.143: .vis). Framed like a code box; scaled to the
 * width by its viewBox, never wider than it. currentColor = the theme's ink,
 * default font = the chat's. Copy gives the source as typed, not the cleaned one.
 */
@Composable
internal fun SvgBox(b: Block.Svg, chat: TextStyle) {
    val c = Pi.colors
    val fonts = chatTypefaces(chat.fontFamily)
    val ink = c.ink.toArgb()
    val css = remember(ink) { "svg { color: #%06X }".format(ink and 0xFFFFFF) }
    val shape = RoundedCornerShape(12.dp)
    Box(Modifier.fillMaxWidth().border(1.dp, c.rule, shape)) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 14.dp, top = 14.dp, bottom = 14.dp, end = 48.dp)) {
            val w = minOf(maxWidth, b.drawing.width.dp)
            val h = w * (b.drawing.height / b.drawing.width)
            val px = with(LocalDensity.current) { w.roundToPx() to h.roundToPx() }
            // painted once to a picture, off the main thread, and kept: a big drawing
            // replayed as vectors on every frame (fades, scroll) froze the app for seconds
            val key = "${b.drawing.svg.hashCode()}:${b.drawing.svg.length}:$ink:${chat.fontFamily}:${px.first}x${px.second}"
            val img by produceState(RASTERS.get(key), key) {
                if (value != null) return@produceState
                value = withContext(Dispatchers.Default) {
                    raster(b.drawing.svg, css, fonts, px.first, px.second)?.also { RASTERS.put(key, it) } ?: BROKEN
                }
            }
            when {
                img === BROKEN -> CodeBox(Block.Code("svg", b.source))
                img != null -> Image(img!!.asImageBitmap(), null, Modifier.size(w, h))
                else -> Box(Modifier.size(w, h))
            }
        }
        SvgCopy(b, css, fonts, Modifier.align(Alignment.TopEnd).padding(8.dp))
    }
}

/** Rasters of the drawings in view, by content, colour, font and size (about 48 MB). */
private val RASTERS = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}
private val BROKEN: Bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ALPHA_8)

/** The drawing at [w] x [h] px, or null if the engine can't read it. */
private fun raster(src: String, css: String, fonts: SVGExternalFileResolver, w: Int, h: Int): Bitmap? {
    val svg = parse(src) ?: return null
    if (w <= 0 || h <= 0) return null
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    synchronized(SVG::class.java) {
        SVG.registerExternalFileResolver(fonts)
        svg.renderToCanvas(android.graphics.Canvas(bmp), RenderOptions().css(css).viewPort(0f, 0f, w.toFloat(), h.toFloat()))
    }
    return bmp
}

// the engine draws no scripts either way; the allow list already ran
private fun parse(src: String): SVG? = try { SVG.getFromString(withChatFont(src)) } catch (_: Exception) { null }

/** Copy button that asks what to copy: the source as typed or the drawing as a picture. */
@Composable
private fun SvgCopy(b: Block.Svg, css: String, fonts: SVGExternalFileResolver, modifier: Modifier) {
    val c = Pi.colors
    val ctx = LocalContext.current
    var ask by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    LaunchedEffect(done) { if (done) { delay(1400); done = false } }
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier.size(30.dp).clip(shape).background(c.head).border(1.dp, if (done) c.mint else c.rule, shape)
            .pressable(stringResource(if (done) R.string.copied else R.string.copy)) { ask = true },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(if (done) R.drawable.ic_check else R.drawable.ic_copy), null, Modifier.size(16.dp),
            tint = if (done) c.mint else c.headInk)
    }
    if (!ask) return
    AlertDialog(
        onDismissRequest = { ask = false }, containerColor = c.surface,
        title = { Text(stringResource(R.string.svg_copy_title), color = c.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CopyChoice(R.drawable.ic_copy, stringResource(R.string.svg_copy_code)) {
                    copyToClipboard(ctx, b.source); ask = false; done = true
                }
                CopyChoice(R.drawable.ic_image, stringResource(R.string.svg_copy_image)) {
                    copyImage(ctx, b.drawing.svg, css, fonts, b.drawing.width, b.drawing.height); ask = false; done = true
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton({ ask = false }) { Text(stringResource(R.string.cancel), color = c.dim) } },
    )
}

@Composable
private fun CopyChoice(icon: Int, label: String, onClick: () -> Unit) {
    val c = Pi.colors
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(c.panel).border(1.dp, c.rule, shape).pressable(label, onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(painterResource(icon), null, Modifier.size(18.dp), tint = c.dim)
        Text(label, color = c.ink, fontSize = 14.sp)
    }
}

/** The drawing as a PNG on the clipboard, at twice its size (longest side at most 2048 px). */
private fun copyImage(ctx: Context, src: String, css: String, fonts: SVGExternalFileResolver, w: Float, h: Float) {
    val k = minOf(2f, 2048f / maxOf(w, h))
    val bmp = raster(src, css, fonts, (w * k).toInt().coerceAtLeast(1), (h * k).toInt().coerceAtLeast(1)) ?: return
    val dir = File(ctx.cacheDir, "clip").apply { mkdirs() }
    val f = File(dir, "drawing.png")
    f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    bmp.recycle()
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newUri(ctx.contentResolver, "pi remote", uri))
}

/** The root takes the chat's font unless the drawing names its own. */
private fun withChatFont(svg: String): String {
    val head = svg.substringBefore('>')
    return if ("font-family" in head) svg else svg.replaceFirst("<svg ", "<svg font-family=\"$CHAT_FONT\" ")
}

/** The chat font, resolved per weight for the engine; everything else falls to its defaults. */
@Composable
private fun chatTypefaces(family: FontFamily?): SVGExternalFileResolver {
    val resolver = LocalFontFamilyResolver.current
    val f = family ?: FontFamily.Default
    val regular = resolver.resolve(f, FontWeight.Normal).value as? Typeface
    val bold = resolver.resolve(f, FontWeight.Bold).value as? Typeface
    return remember(regular, bold) {
        object : SVGExternalFileResolver() {
            override fun resolveFont(fontFamily: String?, fontWeight: Int, fontStyle: String?): Typeface? {
                if (fontFamily != CHAT_FONT) return null
                val base = (if (fontWeight >= 600) bold else regular) ?: return null
                return if (fontStyle == "italic") Typeface.create(base, Typeface.ITALIC) else base
            }
        }
    }
}
