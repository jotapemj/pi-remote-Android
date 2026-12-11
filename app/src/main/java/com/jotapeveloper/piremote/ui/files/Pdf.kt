package com.jotapeveloper.piremote.ui.files

import android.graphics.Bitmap
import android.graphics.Color as AColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.ui.common.keepFling
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import kotlin.math.min
import kotlin.math.sqrt

private const val ZMAX = 4f
private const val MAX_PX = 12_000_000f      // pixels per rendered page

/** A document open in PdfRenderer; one page at a time (it is not thread safe). */
private class PdfDoc(file: File) {
    private val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val r = PdfRenderer(fd)
    private val lock = Mutex()
    /** Width / height of every page, in points. */
    val sizes: List<Pair<Int, Int>> = (0 until r.pageCount).map { i -> r.openPage(i).use { it.width to it.height } }

    suspend fun render(i: Int, widthPx: Int): Bitmap = withContext(Dispatchers.IO) {
        lock.withLock {
            r.openPage(i).use { p ->
                val h = (widthPx.toLong() * p.height / p.width).toInt().coerceAtLeast(1)
                Bitmap.createBitmap(widthPx, h, Bitmap.Config.ARGB_8888).also {
                    it.eraseColor(AColor.WHITE)
                    p.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                }
            }
        }
    }

    fun close() { runCatching { r.close() }; runCatching { fd.close() } }
}

/** Downloads [url] once into the cache; the same URL reuses the copy while the app lives. */
suspend fun fetchToCache(http: OkHttpClient, dir: File, url: String): File = withContext(Dispatchers.IO) {
    val f = File(dir, "view-" + url.hashCode().toUInt().toString(16) + ".pdf")
    if (f.length() > 0) return@withContext f
    http.newCall(Request.Builder().url(url).build()).execute().use { r ->
        if (!r.isSuccessful) error("HTTP ${r.code}")
        val tmp = File(dir, f.name + ".part")
        tmp.outputStream().use { out -> (r.body ?: error("empty")).byteStream().copyTo(out) }
        tmp.renameTo(f)
    }
    f
}

/**
 * PDF pages at the sheet's width (web: pdfView). Pinch zooms 1x-4x around
 * the fingers, double tap toggles 2x; while zooming the old picture
 * stretches and redraws sharp once the fingers rest. Pages far away are
 * dropped by the list, so x4 doesn't pile up memory.
 */
@Composable
fun PdfView(http: OkHttpClient, url: String, modifier: Modifier = Modifier) {
    val c = Pi.colors
    val ctx = LocalContext.current
    val state by produceState<Result<PdfDoc>?>(null, url) {
        value = runCatching {
            val dir = File(ctx.cacheDir, "view").apply { mkdirs() }
            val f = fetchToCache(http, dir, url)
            withContext(Dispatchers.IO) { PdfDoc(f) }
        }
    }
    // capture the value: `state` read inside onDispose is the NEW one, and the
    // null -> doc change closed the doc just opened (white pages)
    val opened = state?.getOrNull()
    DisposableEffect(opened) { onDispose { opened?.close() } }
    val doc = state?.getOrNull()
    if (doc == null) {
        val err = state?.exceptionOrNull()
        Text(err?.message ?: stringResource(R.string.git_loading), modifier.padding(horizontal = 2.dp, vertical = 6.dp),
            fontSize = 13.sp, color = c.dim)
        return
    }
    var zoom by remember { mutableFloatStateOf(1f) }
    var sharp by remember { mutableFloatStateOf(1f) }        // the zoom pages are drawn at
    LaunchedEffect(zoom) { delay(160); sharp = zoom }
    val ls = rememberLazyListState()
    val hs = rememberScrollState()
    val density = LocalDensity.current
    var pendX by remember { mutableStateOf<Float?>(null) }
    var pendY by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    BoxWithConstraints(modifier.background(c.panel)) {
        val viewW = constraints.maxWidth.toFloat()
        // keeps the point under the fingers still while the scale changes.
        // The new width is laid out a frame later: scrolling now would clamp to
        // the old size, so the target is kept and applied once it is measured.
        // Events before that build on the pending target, not the stale scroll.
        fun zoomTo(z: Float, cx: Float, cy: Float) {
            val nz = z.coerceIn(1f, ZMAX)
            val f = nz / zoom
            if (f == 1f) return
            zoom = nz
            val baseX = pendX ?: hs.value.toFloat()
            val (idx, off) = pendY ?: (ls.firstVisibleItemIndex to ls.firstVisibleItemScrollOffset)
            pendX = ((baseX + cx) * f - cx).coerceAtLeast(0f)
            pendY = idx to ((off + cy) * f - cy).toInt().coerceAtLeast(0)
        }
        Box(
            Modifier.fillMaxHeight().horizontalScroll(hs, enabled = zoom > 1f)
                .pointerInput(Unit) {
                    // taps come in content coordinates: back to the visible frame
                    detectTapGestures(onDoubleTap = { at -> zoomTo(if (zoom > 1.05f) 1f else 2f, at.x - hs.value, at.y) })
                }
                .pointerInput(Unit) {
                    // two fingers: zoom; one finger is left to the lists' scrolling
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val ev = awaitPointerEvent()
                            if (ev.changes.count { it.pressed } >= 2) {
                                val z = ev.calculateZoom()
                                val at = ev.calculateCentroid()
                                if (z != 1f) zoomTo(zoom * z, at.x - hs.value, at.y)
                                ev.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } while (ev.changes.any { it.pressed })
                    }
                },
        ) {
            val pageW = with(density) { (viewW * zoom).toDp() }
            LazyColumn(Modifier.width(pageW).fillMaxHeight().keepFling().onSizeChanged {
                // the new width is measured: the scrolls can reach their target now
                pendX?.let { hs.dispatchRawDelta(it - hs.value) }
                pendY?.let { (i, o) -> ls.requestScrollToItem(i, o) }
                pendX = null; pendY = null
            }, ls,
                contentPadding = PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                userScrollEnabled = true) {
                items(doc.sizes.size) { i ->
                    val (w, h) = doc.sizes[i]
                    Box(Modifier.width(pageW).height(pageW * (h.toFloat() / w)).background(Color.White), contentAlignment = Alignment.Center) {
                        // pixels: the sheet's width times the zoom, capped per page
                        val px = min(viewW * sharp, sqrt(MAX_PX * w / h)).toInt().coerceAtLeast(1)
                        var shown by remember { mutableStateOf<Bitmap?>(null) }
                        LaunchedEffect(px) { runCatching { doc.render(i, px) }.getOrNull()?.let { shown = it } }
                        shown?.let { Image(it.asImageBitmap(), null, Modifier.width(pageW).height(pageW * (h.toFloat() / w)), contentScale = ContentScale.FillBounds) }
                    }
                }
            }
        }
    }
}
