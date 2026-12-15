package com.jotapeveloper.piremote.ui.composer

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Base64
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.ui.chat.fileSize
import com.jotapeveloper.piremote.ui.chat.pressable
import com.jotapeveloper.piremote.ui.theme.MonoData
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Same cap as the bridge. */
const val UPLOAD_MAX = 100L * 1024 * 1024

/** A photo as the model sees it: base64 for the WS, plus a small preview. */
class PreparedImage(val data: String, val mime: String, val preview: ImageBitmap)

/**
 * Something waiting under the field (web: pendingImages / pendingFiles).
 * An image travels twice, like in the web: reduced to the model, and the
 * original uploaded to the PC so its path goes in the prompt.
 */
@Stable
class Attachment(val id: Long, val name: String, val size: Long, val image: PreparedImage?, val uploads: Boolean) {
    var pct by mutableIntStateOf(0)
    var key by mutableStateOf<String?>(null)
    var failed by mutableStateOf(false)
    @Volatile var call: Call? = null

    /** Still on its way: sending waits. */
    val busy get() = uploads && key == null && !failed
}

/** Where uploads go: `POST /api/upload?token=&name=`, raw body. */
class Uploads(http: OkHttpClient, private val base: HttpUrl, private val token: String, val resolver: ContentResolver) {
    // a big file over a slow phone link: no write deadline, generous read
    private val client = http.newBuilder().writeTimeout(0, TimeUnit.SECONDS).readTimeout(2, TimeUnit.MINUTES).build()

    /** Blocking; fills a.pct as it goes and a.key or a.failed at the end. */
    fun upload(a: Attachment, mime: String?, open: () -> InputStream) {
        val url = base.newBuilder().addPathSegments("api/upload")
            .addQueryParameter("token", token).addQueryParameter("name", a.name).build()
        val body = StreamBody(a.size, mime?.toMediaTypeOrNull(), open) { a.pct = it }
        val call = client.newCall(Request.Builder().url(url).post(body).build())
        a.call = call
        try {
            call.execute().use { r ->
                val key = if (r.isSuccessful) runCatching {
                    (Json.parseToJsonElement(r.body?.string().orEmpty()) as JsonObject)["key"]?.jsonPrimitive?.content
                }.getOrNull() else null
                if (key != null) a.key = key else a.failed = true
            }
        } catch (_: Exception) {
            a.failed = true                         // cut, refused, or removed by hand
        } finally {
            a.call = null
        }
    }

    fun nameOf(uri: Uri): Pair<String?, Long> = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (!c.moveToFirst()) null else {
                val n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let(c::getString)
                val s = c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !c.isNull(it) }?.let(c::getLong) ?: -1L
                n to s
            }
        }
    }.getOrNull() ?: (null to -1L)
}

/** Streams from the source and reports the percentage sent. */
private class StreamBody(
    private val size: Long,
    private val type: MediaType?,
    private val open: () -> InputStream,
    private val progress: (Int) -> Unit,
) : RequestBody() {
    override fun contentType() = type
    override fun contentLength() = size
    override fun writeTo(sink: BufferedSink) {
        open().use { ins ->
            val buf = ByteArray(64 * 1024)
            var done = 0L
            while (true) {
                val n = ins.read(buf)
                if (n < 0) break
                sink.write(buf, 0, n)
                done += n
                if (size > 0) progress((done * 100 / size).toInt().coerceAtMost(100))
            }
        }
    }
}

// --- images: a vision model resamples to ~2k, so bigger ones shrink first

private const val MAX_EDGE = 2048
private val RASTER = setOf("image/png", "image/jpeg", "image/webp", "image/gif")

/**
 * Reduces a photo for the WS (jpeg q85; png keeps its alpha). Formats the
 * model may not read (heic...) are re-encoded too. Null if it won't decode.
 */
fun prepareImage(bytes: ByteArray, mime: String): PreparedImage? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val edge = max(bounds.outWidth, bounds.outHeight)
    val shrink = edge > MAX_EDGE
    val bmp = decode(bytes, if (shrink) MAX_EDGE else edge.coerceAtLeast(1)) ?: return null
    val (data, type) = if (!shrink && mime in RASTER) bytes to mime else {
        val png = mime == "image/png"
        val out = ByteArrayOutputStream()
        bmp.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 85, out)
        out.toByteArray() to if (png) "image/png" else "image/jpeg"
    }
    // the tile (80 dp) crops it square: the SHORT side must fill it sharp, ~3x for dense screens
    val s = 320f / min(bmp.width, bmp.height)
    val preview = if (s < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * s).roundToInt().coerceAtLeast(1),
        (bmp.height * s).roundToInt().coerceAtLeast(1), true) else bmp
    return PreparedImage(Base64.encodeToString(data, Base64.NO_WRAP), type, preview.asImageBitmap())
}

/** Longest edge at most [edge]; ImageDecoder also applies the EXIF turn of camera shots. */
private fun decode(bytes: ByteArray, edge: Int): Bitmap? = runCatching {
    if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes))) { d, info, _ ->
            val w = info.size.width; val h = info.size.height
            val s = edge.toFloat() / max(w, h)
            if (s < 1f) d.setTargetSize((w * s).roundToInt().coerceAtLeast(1), (h * s).roundToInt().coerceAtLeast(1))
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } else {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        var sample = 1
        while (max(o.outWidth, o.outHeight) / (sample * 2) >= edge) sample *= 2
        val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        val s = edge.toFloat() / max(b.width, b.height)
        if (s < 1f) Bitmap.createScaledBitmap(b, (b.width * s).roundToInt(), (b.height * s).roundToInt(), true) else b
    }
}.getOrNull()

/** The name on the PC: the real one, or image-yyyyMMdd-HHmmss.ext for nameless shots. */
fun imageName(real: String?, mime: String): String {
    if (real != null && !Regex("""^image\.\w+$""", RegexOption.IGNORE_CASE).matches(real)) return real
    val ext = mime.substringAfter('/', "png").replace("jpeg", "jpg").replace(Regex("""\W"""), "")
    return "image-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date()) + "." + ext
}

// --- the row over the field (web: .thumbs)

@Composable
fun AttachmentRow(items: List<Attachment>, onRemove: (Attachment) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (a in items) androidx.compose.runtime.key(a.id) { Tile(a) { onRemove(a) } }
    }
}

@Composable
private fun Tile(a: Attachment, onRemove: () -> Unit) {
    val c = Pi.colors
    val shape = RoundedCornerShape(10.dp)
    val img = a.image
    val veil by animateFloatAsState(if (a.busy) 1f else 0f, tween(300), label = "veil")
    val pct by animateFloatAsState(if (a.key != null) 1f else a.pct / 100f, tween(150), label = "pct")
    Box(
        Modifier.height(80.dp).width(if (img != null) 80.dp else 200.dp).clip(shape)
            .background(lerp(c.raise, Color.Black, 0.22f * veil))       // web: .fchip.up, raise + 22% black
            .border(1.dp, if (a.failed && img == null) c.coral else c.rule, shape),
    ) {
        if (img != null) {
            Image(img.preview, null, Modifier.fillMaxWidth().fillMaxHeight(), contentScale = ContentScale.Crop)
        } else {
            val tone = if (a.failed) c.coral else c.amber
            Row(Modifier.fillMaxHeight().padding(start = 10.dp, end = 26.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // the ring takes the icon's place while it uploads
                Box(Modifier.size(22.dp)) {
                    Icon(painterResource(R.drawable.ic_file_up), null, Modifier.matchParentSize().graphicsLayer { alpha = 1f - veil }, tint = tone)
                    UploadRing(pct, c.amber.copy(alpha = 0.25f), c.amber, Modifier.matchParentSize().graphicsLayer { alpha = veil })
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(a.name, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, color = c.ink,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (a.failed) stringResource(R.string.upload_fail) else fileSize(a.size),
                        style = MonoData.copy(fontSize = 13.sp, lineHeight = 13.sp), color = if (a.failed) c.coral else c.faint)
                }
            }
        }
        // darker while it uploads, with a ring that fills up; gone once done (web: .upr)
        if (img != null) {
            Box(Modifier.matchParentSize().graphicsLayer { alpha = veil }.background(Color(0x99000000)),
                contentAlignment = Alignment.Center) { UploadRing(pct, Color(0x44FFFFFF), Color.White, Modifier.size(26.dp)) }
        }
        Box(
            Modifier.align(Alignment.TopEnd).padding(2.dp).size(18.dp).clip(CircleShape)
                .background(if (img != null) Color(0xAA000000) else Color.Transparent)
                .pressable(stringResource(R.string.close), onRemove),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_close), null, Modifier.size(13.dp), tint = if (img != null) Color.White else c.faint)
        }
    }
}

/** Track and an arc filling clockwise from 12 o'clock (web: .upr, stroke 2.5 on 26). */
@Composable
private fun UploadRing(pct: Float, track: Color, fill: Color, modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.minDimension * 2.5f / 26f
        val inset = size.minDimension * 2.5f / 26f            // r = 10.5 of 13
        val tl = androidx.compose.ui.geometry.Offset(inset, inset)
        val sz = androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2)
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(w)
        drawArc(track, 0f, 360f, false, tl, sz, style = stroke)
        drawArc(fill, -90f, 360f * pct.coerceIn(0f, 1f), false, tl, sz, style = stroke)
    }
}
