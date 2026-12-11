package com.jotapeveloper.piremote.voice

import android.content.Context
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.data.Credentials
import com.jotapeveloper.piremote.data.Prefs
import com.jotapeveloper.piremote.protocol.bool
import com.jotapeveloper.piremote.protocol.long
import com.jotapeveloper.piremote.protocol.str
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Read aloud (web: tts). The bridge synthesizes sentence by sentence
 * (pi_tts, Kokoro on the PC); here one player takes them as a playlist, so
 * the next one loads while this one sounds. Second tap on the same reply stops.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class Voice(
    private val ctx: Context,
    private val http: OkHttpClient,
    private val prefs: Prefs,
    private val creds: StateFlow<Credentials?>,
    scope: CoroutineScope,
) {
    private val main = CoroutineScope(scope.coroutineContext + Dispatchers.Main.immediate)
    private val _playing = MutableStateFlow<Long?>(null)
    /** The reply being read. */
    val playing: StateFlow<Long?> = _playing.asStateFlow()
    private val _loading = MutableStateFlow(false)
    /** Until the first sentence sounds. */
    val loading: StateFlow<Boolean> = _loading.asStateFlow()
    private val _want = MutableStateFlow(false)
    /** Install asked from here: when it ends, read aloud stays on. */
    val want: StateFlow<Boolean> = _want.asStateFlow()

    private var player: ExoPlayer? = null
    private var session: MediaSession? = null
    private var gen = 0
    private var warmed: Long? = null
    private var onFail: () -> Unit = {}

    /** Play this reply, or stop it if it's the one playing. */
    fun toggle(id: Long, text: String, fail: () -> Unit) {
        val same = _playing.value == id
        stop()
        if (same) return
        val g = ++gen
        onFail = fail
        _playing.value = id
        _loading.value = true
        main.launch {
            val r = withContext(Dispatchers.IO) { runCatching { start(text) }.getOrNull() }
            if (g != gen) return@launch
            val key = r?.str("key")
            val n = r?.long("n")?.toInt() ?: 0
            if (key == null || n <= 0) { stop(); fail(); return@launch }
            val p = newPlayer()
            val meta = metadata()
            p.setMediaItems((0 until n).map { MediaItem.Builder().setUri(partUrl(key, it)).setMediaMetadata(meta).build() })
            p.prepare()
            p.play()
        }
    }

    fun stop() {
        gen++
        _playing.value = null
        _loading.value = false
        session?.let { s -> SpeechService.instance?.removeSession(s); s.release() }
        session = null
        live = null
        if (SpeechService.instance != null) ctx.stopService(Intent(ctx, SpeechService::class.java))
        player?.release()
        player = null
    }

    /** Warm the model before the tap: the first inference costs seconds (web: tts_warm). */
    fun warm(id: Long, send: (JsonObject) -> Boolean) {
        if (warmed == id) return
        warmed = id
        send(buildJsonObject { put("type", "tts_warm") })
    }

    fun askInstall(send: (JsonObject) -> Boolean) {
        _want.value = true
        send(buildJsonObject { put("type", "tts_install") })
    }

    /** The model's state (state.tts): the end of an install asked from here. */
    fun sync(tts: JsonObject?, note: (String?) -> Unit) {
        if (!_want.value || tts == null) return
        val phase = tts.str("phase")
        if (phase == "error") { _want.value = false; note(tts.str("error")); return }
        val busy = phase != null && phase != "done"
        if (tts.bool("ready") && !busy) {
            _want.value = false
            prefs.setVoice(prefs.voice.value.copy(on = true))
        }
    }

    private fun start(text: String): JsonObject? {
        val cr = creds.value ?: return null
        val v = prefs.voice.value
        val url = cr.address.base.newBuilder().addPathSegments("api/tts").addQueryParameter("token", cr.token).build()
        val body = buildJsonObject { put("text", text); put("voice", if (v.male) "male" else "female"); put("speed", v.speed) }
            .toString().toRequestBody("application/json".toMediaType())
        http.newCall(Request.Builder().url(url).post(body).build()).execute().use { res ->
            if (!res.isSuccessful) return null
            return Json.parseToJsonElement(res.body?.string() ?: return null).jsonObject
        }
    }

    private var art: ByteArray? = null

    /** Title, artist and cover for every sentence: one read is one "track". */
    private fun metadata(): MediaMetadata {
        val png = art ?: runCatching { ctx.resources.openRawResource(R.drawable.tts_art).use { it.readBytes() } }.getOrNull()?.also { art = it }
        return MediaMetadata.Builder()
            .setTitle(ctx.getString(R.string.tts_reading))
            .setArtist(ctx.getString(R.string.app_name))
            .setArtworkData(png, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
            .build()
    }

    private fun partUrl(key: String, i: Int): String {
        val cr = creds.value ?: return ""
        return cr.address.base.newBuilder().addPathSegments("api/tts").addPathSegment(key).addPathSegment(i.toString())
            .addQueryParameter("token", cr.token).build().toString()
    }

    private fun newPlayer(): ExoPlayer {
        // a sentence may still be in synthesis when asked: wait for it
        val source = DefaultMediaSourceFactory(DefaultHttpDataSource.Factory().setConnectTimeoutMs(15_000).setReadTimeoutMs(60_000))
        val attrs = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build()
        return ExoPlayer.Builder(ctx).setMediaSourceFactory(source).setAudioAttributes(attrs, true).setHandleAudioBecomingNoisy(true).build()
            .also { p ->
                p.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) { if (isPlaying) _loading.value = false }
                    override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED) stop() }
                    override fun onPlayerError(error: PlaybackException) { stop(); onFail() }
                    // the focus went elsewhere for good (a call, other audio): stop, like the web's pause
                    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                        if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY) stop()
                    }
                })
                player = p
                // the car and the lock screen show what plays (like Claude: "Reading aloud", the cube)
                session = runCatching {
                    MediaSession.Builder(ctx, p).setId("tts-${gen}").setSessionActivity(SpeechService.open(ctx)).build()
                }.getOrNull()
                live = session
                // in the notifications too, with the app in the background (web: none, the browser does it)
                session?.let { s ->
                    SpeechService.instance?.addSession(s) ?: runCatching { ctx.startService(Intent(ctx, SpeechService::class.java)) }
                }
            }
    }

    companion object {
        /** The session of the read in course, for the service. */
        @Volatile var live: MediaSession? = null
    }
}
