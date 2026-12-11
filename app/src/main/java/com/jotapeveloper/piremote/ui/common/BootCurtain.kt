package com.jotapeveloper.piremote.ui.common

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlin.math.PI
import kotlin.math.cos

/**
 * Cold start curtain (web: #curtain). The title draws letter by letter,
 * outline first and then its fill, ONCE; then it breathes until the app has
 * something to show (first snapshot, or 4 s at most) and fades out. The
 * drawing is always seen whole: the exit waits for it. Only once per
 * process (web: sessionStorage), never on a rotation or a theme change.
 */
object Boot {
    /** The app can be entered: snapshot in, or nothing to wait for (login). */
    var ready by mutableStateOf(false)
    internal var shown = false
}

// "pi remote" in IBM Plex Mono 600, the same outlines as res/drawable/pi_wordmark.xml
private val LETTERS = listOf(
    "M1.52 11.2H4.33V13.2H4.49Q4.95 12.17 5.75 11.55Q6.56 10.93 7.88 10.93Q8.84 10.93 9.65 11.3Q10.45 11.66 11.02 12.4Q11.59 13.13 11.9 14.26Q12.21 15.38 12.21 16.87Q12.21 18.37 11.9 19.49Q11.59 20.61 11.02 21.35Q10.45 22.09 9.65 22.45Q8.84 22.81 7.88 22.81Q6.56 22.81 5.75 22.2Q4.95 21.58 4.49 20.55H4.33V26.95H1.52ZM6.69 20.57Q7.92 20.57 8.59 19.82Q9.26 19.07 9.26 17.78V15.97Q9.26 14.67 8.59 13.93Q7.92 13.18 6.69 13.18Q5.72 13.18 5.03 13.65Q4.33 14.12 4.33 15.09V18.66Q4.33 19.62 5.03 20.1Q5.72 20.57 6.69 20.57Z",
    "M20.94 9.44Q19.95 9.44 19.55 9.02Q19.14 8.6 19.14 8.01V7.48Q19.14 6.89 19.55 6.47Q19.95 6.05 20.94 6.05Q21.93 6.05 22.34 6.47Q22.75 6.89 22.75 7.48V8.01Q22.75 8.6 22.34 9.02Q21.93 9.44 20.94 9.44ZM15.8 20.33H19.54V13.42H15.8V11.2H22.35V20.33H25.83V22.55H15.8Z",
    "M42.57 20.33H45.39V13.42H42.57V11.2H48.2V14.3H48.38Q48.53 13.71 48.81 13.14Q49.08 12.58 49.51 12.15Q49.94 11.73 50.56 11.46Q51.17 11.2 52.03 11.2H53.26V13.84H50.93Q49.65 13.84 48.93 14.59Q48.2 15.33 48.2 16.5V20.33H52.14V22.55H42.57Z",
    "M61.42 22.81Q60.06 22.81 59 22.4Q57.95 21.98 57.23 21.21Q56.52 20.44 56.14 19.35Q55.77 18.26 55.77 16.9Q55.77 15.51 56.15 14.41Q56.54 13.31 57.24 12.54Q57.95 11.77 58.95 11.35Q59.95 10.93 61.2 10.93Q62.44 10.93 63.43 11.34Q64.42 11.75 65.11 12.5Q65.8 13.24 66.18 14.3Q66.55 15.36 66.55 16.63V17.56H58.59V17.84Q58.59 19.07 59.36 19.83Q60.13 20.59 61.51 20.59Q62.57 20.59 63.33 20.16Q64.09 19.73 64.59 19.03L66.2 20.64Q65.58 21.54 64.41 22.18Q63.23 22.81 61.42 22.81ZM61.23 13Q60.04 13 59.31 13.75Q58.59 14.5 58.59 15.73V15.88H63.73V15.69Q63.73 14.45 63.06 13.73Q62.39 13 61.23 13Z",
    "M69.01 22.55V11.2H71.35V12.76H71.48Q71.74 12.01 72.24 11.47Q72.73 10.93 73.63 10.93Q74.49 10.93 75 11.43Q75.5 11.92 75.66 12.83H75.77Q76.05 12.06 76.61 11.49Q77.18 10.93 78.21 10.93Q79.46 10.93 80.01 11.84Q80.56 12.74 80.56 14.5V22.55H78.25V14.83Q78.25 13.84 77.98 13.44Q77.7 13.05 77.15 13.05Q76.65 13.05 76.31 13.38Q75.97 13.71 75.97 14.39V22.55H73.63V14.83Q73.63 13.84 73.37 13.44Q73.11 13.05 72.56 13.05Q72.03 13.05 71.69 13.38Q71.35 13.71 71.35 14.39V22.55Z",
    "M88.44 22.81Q87.14 22.81 86.12 22.4Q85.1 21.98 84.38 21.21Q83.67 20.44 83.28 19.34Q82.9 18.24 82.9 16.87Q82.9 15.51 83.28 14.41Q83.67 13.31 84.38 12.54Q85.1 11.77 86.12 11.35Q87.14 10.93 88.44 10.93Q89.72 10.93 90.75 11.35Q91.78 11.77 92.5 12.54Q93.21 13.31 93.6 14.41Q93.98 15.51 93.98 16.87Q93.98 18.24 93.6 19.34Q93.21 20.44 92.5 21.21Q91.78 21.98 90.75 22.4Q89.72 22.81 88.44 22.81ZM88.44 20.66Q89.65 20.66 90.35 19.92Q91.06 19.18 91.06 17.75V15.99Q91.06 14.56 90.35 13.83Q89.65 13.09 88.44 13.09Q87.23 13.09 86.53 13.83Q85.82 14.56 85.82 15.99V17.75Q85.82 19.18 86.53 19.92Q87.23 20.66 88.44 20.66Z",
    "M102.85 22.55Q101.22 22.55 100.45 21.69Q99.68 20.83 99.68 19.47V13.42H96.38V11.2H98.63Q99.31 11.2 99.59 10.92Q99.88 10.65 99.88 9.94V7.19H102.5V11.2H107.12V13.42H102.5V20.33H107.12V22.55Z",
    "M115.98 22.81Q114.62 22.81 113.56 22.4Q112.51 21.98 111.79 21.21Q111.08 20.44 110.7 19.35Q110.33 18.26 110.33 16.9Q110.33 15.51 110.71 14.41Q111.1 13.31 111.8 12.54Q112.51 11.77 113.51 11.35Q114.51 10.93 115.76 10.93Q117 10.93 117.99 11.34Q118.98 11.75 119.67 12.5Q120.36 13.24 120.74 14.3Q121.11 15.36 121.11 16.63V17.56H113.15V17.84Q113.15 19.07 113.92 19.83Q114.69 20.59 116.07 20.59Q117.13 20.59 117.89 20.16Q118.65 19.73 119.15 19.03L120.76 20.64Q120.14 21.54 118.96 22.18Q117.79 22.81 115.98 22.81ZM115.79 13Q114.6 13 113.87 13.75Q113.15 14.5 113.15 15.73V15.88H118.29V15.69Q118.29 14.45 117.62 13.73Q116.95 13 115.79 13Z",
)
private const val VIEW_W = 122.32f
private const val VIEW_H = 28.6f
private const val CYCLE = 2900f          // the css animation's length; each letter a slice
private const val SLICE = 0.076f         // trace of one letter
private const val STROKE_OFF = 0.039f    // after its trace: outline gone while the fill still enters faint
private const val FILL_IN = 0.086f       // after its trace: fill reaches full
private const val DRAW_MS = 2050L        // the 8 letters drawn and filled
private const val BOOT_MAX = 4000L
private const val BREATHE_MS = 2400f

/** One letter: its contours with their lengths, for the partial trace. */
private class Letter(val path: Path) {
    val contours: List<Pair<android.graphics.Path, Float>>
    val total: Float
    init {
        val m = android.graphics.PathMeasure(path.asAndroidPath(), false)
        val list = mutableListOf<Pair<android.graphics.Path, Float>>()
        do {
            val len = m.length
            val dst = android.graphics.Path()
            m.getSegment(0f, len, dst, true)
            list += dst to len
        } while (m.nextContour())
        contours = list
        total = list.sumOf { it.second.toDouble() }.toFloat()
    }
    /** The outline drawn up to [f] of the whole length; each contour starts at once (Chrome's dashes). */
    fun traced(f: Float): Path {
        val out = android.graphics.Path()
        val upTo = f * total
        for ((c, len) in contours) {
            val m = android.graphics.PathMeasure(c, false)
            m.getSegment(0f, minOf(len, upTo), out, true)
        }
        return out.asComposePath()
    }
}

@Composable
fun BootCurtain() {
    if (Boot.shown) return
    val ctx = LocalContext.current
    val still = remember { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    val letters = remember { LETTERS.map { Letter(PathParser().parsePathString(it).toPath()) } }
    var t by remember { mutableLongStateOf(if (still) DRAW_MS else 0L) }
    var gone by remember { mutableStateOf(false) }
    val out = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        // the clock of the drawing and the breathing, frame by frame
        val t0 = withFrameMillis { it }
        if (!still) while (!gone) { t = withFrameMillis { it } - t0 }
    }
    LaunchedEffect(Unit) {
        delay(if (still) 0 else DRAW_MS)
        // drawn: wait for the app, but never past the cap since launch
        kotlinx.coroutines.withTimeoutOrNull(BOOT_MAX - (if (still) 0 else DRAW_MS)) { snapshotFlow { Boot.ready }.first { it } }
        out.animateTo(0f, tween(if (still) 0 else 340))
        gone = true
        Boot.shown = true
    }
    if (gone) return
    val c = Pi.colors
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = out.value }.background(c.panel)
            // under it the app is still loading: no touch goes through
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.width(200.dp).aspectRatio(VIEW_W / VIEW_H)) {
            val p = t / CYCLE
            // filled: breathe from full opacity (web: breathe 2.4s, -1.2s)
            val breath = if (t <= DRAW_MS) 1f else (0.725f + 0.275f * cos(2 * PI * (t - DRAW_MS) / BREATHE_MS).toFloat())
            scale(size.width / VIEW_W, size.width / VIEW_W, pivot = androidx.compose.ui.geometry.Offset.Zero) {
                letters.forEachIndexed { i, l ->
                    val a = i * SLICE
                    if (p <= a) return@forEachIndexed
                    // the outline traces first; once closed, the fill enters and the outline fades (web: d1-d8, f1-f8)
                    val b = a + SLICE
                    val fill = ((p - b) / FILL_IN).coerceIn(0f, 1f)
                    if (fill > 0f) drawPath(l.path, c.ink, alpha = fill * breath)
                    val sw = 0.7f * (1f - (p - b) / STROKE_OFF).coerceIn(0f, 1f)
                    if (sw > 0f) drawPath(l.traced(((p - a) / SLICE).coerceIn(0f, 1f)), c.ink, style = Stroke(width = sw))
                }
            }
        }
    }
}
