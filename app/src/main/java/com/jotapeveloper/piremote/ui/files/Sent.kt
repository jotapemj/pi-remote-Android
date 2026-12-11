package com.jotapeveloper.piremote.ui.files

import com.jotapeveloper.piremote.ui.common.LocalSheetClose
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.protocol.long
import com.jotapeveloper.piremote.protocol.str
import com.jotapeveloper.piremote.ui.chat.LocalLightbox
import com.jotapeveloper.piremote.ui.chat.MediaLinks
import com.jotapeveloper.piremote.ui.chat.SentFile
import com.jotapeveloper.piremote.ui.chat.fileSize
import com.jotapeveloper.piremote.ui.chat.pressable
import com.jotapeveloper.piremote.ui.common.keepFling
import com.jotapeveloper.piremote.ui.rail.BackBar
import com.jotapeveloper.piremote.ui.rail.FullSheet
import com.jotapeveloper.piremote.ui.theme.MonoData
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlin.math.roundToInt

private val SPEEDS = listOf(1f, 1.25f, 1.5f, 2f, 0.75f)

/** 3:07, 1:02:09; --:-- while unknown (web: clock). */
fun clock(ms: Long): String {
    if (ms < 0) return "--:--"
    val t = ms / 1000
    val h = t / 3600
    val m = t / 60 % 60
    val s = t % 60
    return (if (h > 0) "$h:" + m.toString().padStart(2, '0') else "$m") + ":" + s.toString().padStart(2, '0')
}

/** Saves a sent file to Downloads with the system's manager (its own notice and progress). */
fun download(ctx: Context, url: String, name: String) {
    val ok = runCatching {
        val dm = ctx.getSystemService(DownloadManager::class.java)
        dm.enqueue(DownloadManager.Request(Uri.parse(url)).setTitle(name)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name.replace('/', '_')))
    }.isSuccess
    Toast.makeText(ctx, if (ok) ctx.getString(R.string.sent_downloading) else ctx.getString(R.string.pdf_fail), Toast.LENGTH_SHORT).show()
}

/**
 * A file the agent passed (web: sentfile page): size and type, download,
 * and the right viewer: PDF, audio player, video, image; the rest only
 * downloads.
 */
@Composable
fun SentSheet(f: SentFile, links: MediaLinks, http: OkHttpClient, onDismiss: () -> Unit) {
    val c = Pi.colors
    val ctx = LocalContext.current
    FullSheet(onDismiss) {
        BackBar(LocalSheetClose.current) {
            Text(f.name, Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!f.missing) Box(Modifier.clip(RoundedCornerShape(8.dp))
                .pressable(stringResource(R.string.sent_download)) { download(ctx, links.dl(f.key, thumb = false) + "&dl=1", f.name) }
                .padding(8.dp)) {
                Icon(painterResource(R.drawable.ic_download), stringResource(R.string.sent_download), Modifier.size(22.dp), tint = c.dim)
            }
        }
        Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp)) {
            Text(listOf(fileSize(f.size), f.mime).filter { it.isNotEmpty() }.joinToString(" · "),
                Modifier.padding(start = 2.dp, bottom = 8.dp), style = MonoData.copy(fontSize = 13.sp), color = c.faint)
            if (f.missing) {
                Text(stringResource(R.string.file_gone), Modifier.padding(vertical = 6.dp), fontSize = 13.sp, color = c.dim)
                return@Column
            }
            val url = links.dl(f.key, thumb = false)
            when (f.kind) {
                "pdf" -> PdfView(http, url, Modifier.fillMaxWidth().weight(1f).padding(bottom = 18.dp))
                "audio" -> AudioPlayer(f, url, links, http, Modifier.fillMaxWidth().weight(1f))
                "video" -> VideoPlayer(url, Modifier.fillMaxWidth().weight(1f).padding(bottom = 18.dp))
                "image" -> {
                    val lightbox = LocalLightbox.current
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).keepFling()) {
                        AsyncImage(url, f.name, Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).pressable { lightbox(url) },
                            contentScale = ContentScale.FillWidth)
                    }
                }
                else -> Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(painterResource(R.drawable.ic_file_doc), null, Modifier.size(48.dp), tint = c.faint)
                    Text(stringResource(R.string.sent_no_view), fontSize = 13.sp, color = c.dim)
                }
            }
        }
    }
}

/** A player that lives with the sheet and stops when the app leaves the screen. */
@Composable
private fun rememberPlayer(url: String): ExoPlayer {
    val ctx = LocalContext.current
    val player = remember(url) { ExoPlayer.Builder(ctx).build().apply { setMediaItem(MediaItem.fromUri(url)); prepare() } }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(player, owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) player.pause() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs); player.release() }
    }
    return player
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoPlayer(url: String, modifier: Modifier) {
    val player = rememberPlayer(url)
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
        AndroidView({ PlayerView(it).apply { this.player = player; setShowNextButton(false); setShowPreviousButton(false) } },
            Modifier.fillMaxSize())
    }
}

/**
 * Cover, name and what the file is on top; seek bar, ±10 s, play and speed
 * at thumb's reach below (web: audioPlayer).
 */
@Composable
private fun AudioPlayer(f: SentFile, url: String, links: MediaLinks, http: OkHttpClient, modifier: Modifier) {
    val c = Pi.colors
    val player = rememberPlayer(url)
    var playing by remember { mutableStateOf(false) }
    var pos by remember { mutableLongStateOf(0L) }
    var dur by remember { mutableLongStateOf(-1L) }
    var drag by remember { mutableStateOf<Float?>(null) }
    var speed by remember { mutableFloatStateOf(1f) }
    var failed by remember { mutableStateOf(false) }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onPlaybackStateChanged(state: Int) {
                if (player.duration > 0) dur = player.duration
                if (state == Player.STATE_ENDED) { player.pause(); player.seekTo(0) }
            }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) { failed = true }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }
    LaunchedEffect(player) { while (true) { pos = player.currentPosition; if (player.duration > 0) dur = player.duration; delay(250) } }
    // tags and format (the bridge reads them); the name until then
    val meta by produceState<JsonObject?>(null, f.key) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                http.newCall(Request.Builder().url(links.dl(f.key, thumb = false) + "&meta=1").build()).execute().use { r ->
                    if (r.isSuccessful) Json.parseToJsonElement(r.body?.string().orEmpty()) as? JsonObject else null
                }
            }.getOrNull()
        }
    }
    val locale = LocalConfiguration.current.locales[0]
    Column(modifier.padding(bottom = 22.dp)) {
        Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 4.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
            val shape = RoundedCornerShape(18.dp)
            Box(Modifier.padding(bottom = 10.dp).widthIn(max = 220.dp).fillMaxWidth(0.56f).aspectRatio(1f).clip(shape).background(c.raise)
                .border(1.dp, c.rule, shape), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_music), null, Modifier.fillMaxSize(0.42f), tint = c.mint)
            }
            val m = meta
            Text(if (failed) stringResource(R.string.pdf_fail) else m?.str("title") ?: f.name, fontSize = 15.sp, lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold, color = c.ink, textAlign = TextAlign.Center)
            listOfNotNull(m?.str("artist"), m?.str("album")).forEach { Text(it, fontSize = 13.sp, color = c.dim, textAlign = TextAlign.Center) }
            if (m != null) {
                // format and bitrate together, with the readout's bar; then kHz and channels
                val br = m.long("bitrate")?.let { "$it kbps" }
                    ?: if (dur > 0 && f.size > 0) "~" + (f.size * 8 / (dur / 1000.0) / 1000).roundToInt() + " kbps" else null
                val khz = m.long("sampleRate")?.let { java.text.NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 }.format(it / 1000.0) + " kHz" }
                val ch = when (val n = m.long("channels")) {
                    1L -> stringResource(R.string.audio_mono); 2L -> stringResource(R.string.audio_stereo); null -> null; else -> "$n ch"
                }
                listOfNotNull(listOfNotNull(m.str("format"), br).joinToString(" | ").ifEmpty { null }, khz, ch).forEach {
                    Text(it, style = MonoData.copy(fontSize = 12.sp), color = c.faint, textAlign = TextAlign.Center)
                }
            }
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    val frac = drag ?: if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
                    Slider(frac, { drag = it }, onValueChangeFinished = {
                        drag?.let { if (dur > 0) player.seekTo((it * dur).toLong()) }; drag = null
                    }, colors = SliderDefaults.colors(thumbColor = c.amber, activeTrackColor = c.amber, inactiveTrackColor = c.rule))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        val st = MonoData.copy(fontSize = 12.sp)
                        Text(clock(drag?.let { (it * dur).toLong() } ?: pos), style = st, color = c.dim)
                        Text(clock(dur), style = st, color = c.dim)
                    }
                }
                val shape = RoundedCornerShape(999.dp)
                Text((if (speed % 1f == 0f) "${speed.toInt()}" else speed.toString().let { if (locale.language == "en") it else it.replace('.', ',') }) + "×",
                    Modifier.padding(top = 10.dp).clip(shape).border(1.dp, c.rule, shape).pressable {
                        speed = SPEEDS[(SPEEDS.indexOf(speed) + 1) % SPEEDS.size]; player.setPlaybackSpeed(speed)
                    }.padding(horizontal = 12.dp, vertical = 6.dp), style = MonoData.copy(fontSize = 12.sp), fontWeight = FontWeight.Medium, color = c.ink)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically) {
                val skip: (Long) -> Unit = { d -> if (dur > 0) player.seekTo((player.currentPosition + d).coerceIn(0, dur)) }
                Text("−10", Modifier.clip(CircleShape).pressable { skip(-10_000) }.padding(10.dp), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                Box(Modifier.size(64.dp).clip(CircleShape).background(c.amber).pressable { if (player.isPlaying) player.pause() else player.play() },
                    contentAlignment = Alignment.Center) {
                    Icon(painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play), null, Modifier.size(30.dp), tint = c.panel)
                }
                Text("+10", Modifier.clip(CircleShape).pressable { skip(10_000) }.padding(10.dp), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
            }
        }
    }
}
