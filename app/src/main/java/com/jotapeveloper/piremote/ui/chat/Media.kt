package com.jotapeveloper.piremote.ui.chat

import android.util.Base64
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.protocol.bool
import com.jotapeveloper.piremote.protocol.long
import com.jotapeveloper.piremote.protocol.str
import com.jotapeveloper.piremote.ui.theme.MonoData
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl
import kotlin.math.max
import kotlin.math.roundToInt

// --- what the transcript carries

private val RASTER = Regex("^image/(png|jpe?g|webp|gif)$")

/** An image in an item: inline base64, or served by the bridge when it was big (web: imgSrc). */
@Immutable
data class ImageRef(val mime: String, val data: String?, val url: String?)

/** Raster images only; anything else (svg...) is never shown inline. */
fun JsonArray?.rasterImages(): List<ImageRef> = this.orEmpty().mapNotNull { e ->
    val o = e as? JsonObject ?: return@mapNotNull null
    val mime = o.str("mimeType") ?: return@mapNotNull null
    if (!RASTER.matches(mime)) return@mapNotNull null
    ImageRef(mime, o.str("data"), o.str("url")).takeIf { it.data != null || it.url != null }
}

/** A file the agent passed to the chat with send_file (web: fileTile). */
@Immutable
data class SentFile(val key: String, val name: String, val kind: String, val size: Long, val missing: Boolean, val mime: String = "")

/** Opens a sent file's sheet (player, PDF, download). */
val LocalSentOpen = staticCompositionLocalOf<(SentFile) -> Unit> { {} }

fun JsonArray?.sentFiles(): List<SentFile> = this.orEmpty().mapNotNull { e ->
    val o = e as? JsonObject ?: return@mapNotNull null
    val key = o.str("key") ?: return@mapNotNull null
    SentFile(key, o.str("name").orEmpty(), o.str("kind") ?: "other", o.long("size") ?: 0, o.bool("missing"), o.str("mime").orEmpty())
}

/** Human size, like the web's fileSize. */
fun fileSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = listOf("KB", "MB", "GB")
    var n = bytes.toDouble()
    var i = -1
    do { n /= 1024; i++ } while (n >= 1024 && i < 2)
    return (if (n < 10) "%.1f".format(n) else n.roundToInt().toString()) + " " + units[i]
}

// --- where it comes from

/** Bridge base and token, to fetch /api/img and /api/dl. Null before login. */
@Immutable
class MediaLinks(private val base: HttpUrl, private val token: String) {
    fun img(path: String, thumb: Boolean): String? = base.resolve(path)?.newBuilder()
        ?.addQueryParameter("token", token)?.apply { if (thumb) addQueryParameter("thumb", "1") }
        ?.build()?.toString()

    fun dl(key: String, thumb: Boolean): String = base.newBuilder().addPathSegments("api/dl").addPathSegment(key)
        .addQueryParameter("token", token).apply { if (thumb) addQueryParameter("thumb", "1") }
        .build().toString()
}

val LocalMedia = staticCompositionLocalOf<MediaLinks?> { null }

/** Opens an image model full screen. */
val LocalLightbox = staticCompositionLocalOf<(Any) -> Unit> { {} }

/** Coil model for an image: the bridge URL (small JPEG for the thumb) or the inline bytes. */
@Composable
private fun ImageRef.model(thumb: Boolean): Any? {
    val links = LocalMedia.current
    if (url != null) return links?.img(url, thumb)
    return remember(data) { runCatching { Base64.decode(data, Base64.DEFAULT) }.getOrNull() }
}

// --- thumbnails and tiles

/** Square, cropped thumbnail; the whole image is a tap away (web: .gimgs .tim, .uimgs img). */
@Composable
private fun Thumb(model: Any?, full: Any?, size: Dp, radius: Dp, desc: String? = null) {
    val c = Pi.colors
    val open = LocalLightbox.current
    val shape = RoundedCornerShape(radius)
    AsyncImage(
        model, desc, contentScale = ContentScale.Crop,
        modifier = Modifier.size(size).clip(shape).background(c.raise).border(1.dp, c.rule, shape)
            .pressable { full?.let(open) },
    )
}

@Composable
fun ImageThumb(im: ImageRef, size: Dp = 120.dp, radius: Dp = 12.dp) =
    Thumb(im.model(thumb = true), im.model(thumb = false), size, radius)

/** Image a tool returned, inside its open card: natural shape, at most 160 high (web: .toolimgs .tim). */
@Composable
fun ToolImage(im: ImageRef) {
    val c = Pi.colors
    val open = LocalLightbox.current
    val full = im.model(thumb = false)
    AsyncImage(
        im.model(thumb = true), null, contentScale = ContentScale.Fit,
        modifier = Modifier.heightIn(max = 160.dp).clip(RoundedCornerShape(8.dp))
            .border(1.dp, c.rule, RoundedCornerShape(8.dp)).pressable { full?.let(open) },
    )
}

private fun fileIcon(kind: String) = when (kind) {
    "audio" -> R.drawable.ic_music
    "video" -> R.drawable.ic_movie
    "pdf" -> R.drawable.ic_pdf
    "image" -> R.drawable.ic_image
    else -> R.drawable.ic_file_doc
}

/** A sent file as a square: icon and extension, name, size. An image shows itself. */
@Composable
fun FileTile(f: SentFile, radius: Dp = 12.dp) {
    val c = Pi.colors
    val links = LocalMedia.current
    if (f.kind == "image" && !f.missing && links != null) {
        Thumb(links.dl(f.key, thumb = true), links.dl(f.key, thumb = false), 120.dp, radius, f.name)
        return
    }
    val ext = Regex("""\.(\w{1,5})$""").find(f.name)?.groupValues?.get(1)?.uppercase().orEmpty()
    val tint = when (f.kind) {
        "pdf" -> c.coral
        "audio", "video" -> c.mint
        else -> c.amber
    }
    val shape = RoundedCornerShape(radius)
    val open = LocalSentOpen.current
    Column(
        Modifier.size(120.dp).alpha(if (f.missing) 0.55f else 1f).clip(shape).background(c.raise).border(1.dp, c.rule, shape)
            .pressable(f.name) { open(f) }.padding(10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(painterResource(fileIcon(f.kind)), null, Modifier.size(26.dp), tint = tint)
            Text(ext, style = MonoData.copy(fontSize = 12.sp, letterSpacing = 0.6.sp), fontWeight = FontWeight.SemiBold, color = c.faint)
        }
        Text(
            f.name, style = androidx.compose.material3.MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 15.6.sp),
            fontWeight = FontWeight.Medium, color = c.ink, maxLines = 3, overflow = TextOverflow.Ellipsis,
            textDecoration = if (f.missing) TextDecoration.LineThrough else null,
        )
        Text(
            if (f.missing) stringResource(R.string.file_gone) else fileSize(f.size),
            style = MonoData.copy(fontSize = 13.sp), color = c.faint, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** What the agent saw and passed, outside the fold (web: .gimgs). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaStrip(images: List<ImageRef>, files: List<SentFile>, gap: Dp = 8.dp, radius: Dp = 12.dp, modifier: Modifier = Modifier) {
    if (images.isEmpty() && files.isEmpty()) return
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(gap), verticalArrangement = Arrangement.spacedBy(gap)) {
        for (im in images) ImageThumb(im, radius = radius)
        for (f in files) FileTile(f, radius)
    }
}

// --- full screen

/** Holds the lightbox for everything under it. */
@Composable
fun LightboxHost(content: @Composable () -> Unit) {
    var shown by remember { mutableStateOf<Any?>(null) }
    CompositionLocalProvider(LocalLightbox provides { shown = it }) { content() }
    shown?.let { Lightbox(it) { shown = null } }
}

/**
 * One image on a veil (web: .lightbox). Pinch zooms 1x-5x, one finger pans
 * when zoomed; unzoomed, dragging down closes; double tap zooms in and out.
 */
@Composable
private fun Lightbox(model: Any, onClose: () -> Unit) {
    val c = Pi.colors
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val closeAt = with(density) { 90.dp.toPx() }
    val fadeSpan = with(density) { 320.dp.toPx() }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val drag = remember { Animatable(0f) }

    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = max(0f, 1 - drag.value / fadeSpan) }.background(c.veil)
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { at ->
                        if (scale > 1.02f) { scale = 1f; offset = Offset.Zero }
                        else {
                            scale = 2.5f
                            offset = (Offset(size.width / 2f, size.height / 2f) - at) * 1.5f
                        }
                    })
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var dragging = false
                        do {
                            val ev = awaitPointerEvent()
                            val zoom = ev.calculateZoom()
                            val pan = ev.calculatePan()
                            if (ev.changes.size >= 2 || scale > 1.02f) {
                                scale = (scale * zoom).coerceIn(1f, 5f)
                                offset = if (scale > 1.02f) offset + pan else Offset.Zero
                            } else if (pan.y != 0f || dragging) {
                                dragging = true
                                scope.launch { drag.snapTo(max(0f, drag.value + pan.y)) }
                            }
                            ev.changes.forEach { if (it.positionChanged()) it.consume() }
                        } while (ev.changes.any { it.pressed })
                        if (scale <= 1.02f) {
                            scale = 1f; offset = Offset.Zero
                            scope.launch {
                                if (drag.value > closeAt) {
                                    drag.animateTo(fadeSpan * 2, tween(200)); onClose()
                                } else drag.animateTo(0f, tween(200))
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model, null, contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(20.dp).graphicsLayer {
                    scaleX = scale; scaleY = scale
                    translationX = offset.x; translationY = offset.y + drag.value
                },
            )
            Box(
                Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 12.dp, end = 14.dp).size(40.dp)
                    .clip(CircleShape).background(Color(0x77000000)).pressable(stringResource(R.string.close), onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_close), stringResource(R.string.close), Modifier.size(22.dp), tint = Color.White)
            }
        }
    }
}
