package com.jotapeveloper.piremote.voice

import android.annotation.SuppressLint
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.data.Credentials
import com.jotapeveloper.piremote.logic.SttWave
import com.jotapeveloper.piremote.protocol.bool
import com.jotapeveloper.piremote.protocol.link.SttLive
import com.jotapeveloper.piremote.protocol.str
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient
import java.io.ByteArrayOutputStream

/**
 * Live dictation (web: stt*). The mic goes to AudioRecord at 16 kHz mono
 * PCM16 and to the bridge in ~300 ms chunks while one speaks; the bridge
 * answers with the text so far, shown faint in the composer. Stopping sends
 * the rest and waits for the final text.
 */
class Dictation(
    private val http: OkHttpClient,
    private val creds: StateFlow<Credentials?>,
    scope: CoroutineScope,
) {
    enum class Phase { IDLE, INIT, REC, WAIT }

    private val main = CoroutineScope(scope.coroutineContext + Dispatchers.Main.immediate)

    var phase by mutableStateOf(Phase.IDLE)
        private set
    /** What the bridge heard so far (fixed and tentative). */
    var live by mutableStateOf("")
        private set
    /** Hold mode: release sends, over the cross deletes. */
    var hold by mutableStateOf(false)
    var over by mutableStateOf(false)
    /** A Bluetooth mic still opening its link (only zeros for 250 ms). */
    var btWait by mutableStateOf(false)
        private set
    /** Opening the mic takes long: the key spins (web: initT). */
    var slowOpen by mutableStateOf(false)
        private set
    /** A red word in the bar for 2 s, never a note in the chat (web: sttFlash). */
    var flash by mutableStateOf<Int?>(null)
        private set
    private var flashId by mutableIntStateOf(0)
    /** The wave of this recording; null when not recording. */
    var wave by mutableStateOf<SttWave?>(null)
        private set

    /** The final text: into the box, and sent when [send] (voice = straight from the mic into an empty box). */
    var onText: (text: String, send: Boolean, voice: Boolean) -> Unit = { _, _, _ -> }

    private val _want = MutableStateFlow(false)
    /** Install asked from here: when it ends, dictation stays on. */
    val want: StateFlow<Boolean> = _want.asStateFlow()

    private var gen = 0
    private var t0 = 0L
    private var blank = false
    private var session: SttLive? = null
    @Volatile private var capturing = false
    private var reader: Job? = null
    private var pump: Job? = null
    private val pend = ByteArrayOutputStream()

    /** Press of the key that started it, for the hold mode. */
    var pressAt: Long? = null

    fun start(lang: String, blankBox: Boolean) {
        if (phase != Phase.IDLE) return
        val cr = creds.value ?: return
        val g = ++gen
        phase = Phase.INIT
        blank = blankBox
        live = ""; hold = false; over = false; btWait = false; slowOpen = false
        clearFlash()
        main.launch {
            launch { delay(250); if (g == gen && phase == Phase.INIT) slowOpen = true }
            val r = withContext(Dispatchers.IO) { open() }
            if (g != gen) { r?.release(); return@launch }
            slowOpen = false
            if (r == null) { phase = Phase.IDLE; pressAt = null; return@launch flashOf(R.string.stt_fail) }
            val w = SttWave()
            synchronized(pend) { pend.reset() }
            session = SttLive(http, cr.address.base, cr.token, lang)
            wave = w
            t0 = SystemClock.uptimeMillis()
            phase = Phase.REC
            pressAt?.let { if (SystemClock.uptimeMillis() - it >= HOLD) hold = true }
            capturing = true
            reader = launch(Dispatchers.IO) {
                val buf = ShortArray(960)                    // 60 ms: one wave column per read, steady
                try {
                    r.startRecording()
                    while (capturing && g == gen) {
                        val n = r.read(buf, 0, buf.size)
                        if (n < 0) break
                        if (n == 0) continue
                        w.feed(buf, n)
                        synchronized(pend) { pend.write(SttLive.pcmBytes(buf, n)) }
                    }
                } catch (_: Exception) {
                } finally {
                    runCatching { r.stop() }
                    r.release()
                }
            }
            // only zeros at first: a Bluetooth headset opening its link; said at once after 250 ms
            launch {
                delay(250)
                if (g != gen || !w.silentStart || !bluetooth(r)) return@launch
                btWait = true
                while (g == gen && w.silentStart && phase == Phase.REC) delay(50)
                btWait = false
            }
            pump = launch {
                while (g == gen && phase == Phase.REC) {
                    delay(300)
                    if (g != gen || phase != Phase.REC) break
                    send(g)
                    if (SystemClock.uptimeMillis() - t0 > MAX_MS) stop(false)
                }
            }
        }
    }

    /** One chunk at a time: what comes meanwhile goes in the next one. */
    private suspend fun send(g: Int) {
        val chunk = take()
        if (chunk.isEmpty()) return
        val res = session?.chunk(chunk) ?: return
        if (g != gen) return
        if (!res.ok) { cancel(); return flashOf(if (res.error != null) R.string.stt_fail else R.string.stt_conn) }
        if (phase == Phase.REC) live = res.shown
        if (res.full) stop(false)
    }

    private fun take(): ByteArray = synchronized(pend) { pend.toByteArray().also { pend.reset() } }

    /** Stops and transcribes the rest; [sendIt] sends once the text is in. */
    fun stop(sendIt: Boolean) {
        if (phase != Phase.REC) return
        if (SystemClock.uptimeMillis() - t0 < MIN_MS) return cancel()    // a slip of the finger
        val g = gen
        val voice = sendIt && blank
        capturing = false
        phase = Phase.WAIT
        hold = false; over = false; btWait = false; pressAt = null
        val r = reader; val p = pump
        main.launch {
            r?.join()                                    // every sample read is in pend
            p?.join()                                    // the chunk in flight lands (a cut one would leave a gap)
            if (g != gen) return@launch
            val res = session?.finish(take()) ?: return@launch
            if (g != gen) return@launch
            reset()
            if (!res.ok) return@launch flashOf(if (res.error != null) R.string.stt_fail else R.string.stt_conn)
            val t = res.text.trim()
            if (t.isEmpty()) return@launch flashOf(R.string.stt_empty)
            onText(t, sendIt, voice)
        }
    }

    fun cancel() {
        if (phase == Phase.IDLE) return
        val had = phase == Phase.REC || phase == Phase.WAIT
        gen++
        capturing = false
        if (had) session?.cancel()
        reset()
    }

    private fun reset() {
        capturing = false
        phase = Phase.IDLE
        live = ""; hold = false; over = false; btWait = false; slowOpen = false; pressAt = null
        wave = null; session = null; reader = null; pump = null
    }

    private fun flashOf(res: Int) {
        val id = ++flashId
        flash = res
        main.launch { delay(2000); if (flashId == id) flash = null }
    }

    private fun clearFlash() { flashId++; flash = null }

    /** The end of an install asked from here (state.stt). */
    fun sync(stt: JsonObject?, turnOn: () -> Unit, note: (String?) -> Unit) {
        if (!_want.value || stt == null) return
        val phase = stt.str("phase")
        if (phase == "error") { _want.value = false; note(stt.str("error")); return }
        if (stt.bool("ready") && (phase == null || phase == "done")) { _want.value = false; turnOn() }
    }

    fun askInstall(send: (JsonObject) -> Boolean) {
        _want.value = true
        send(kotlinx.serialization.json.buildJsonObject { put("type", kotlinx.serialization.json.JsonPrimitive("stt_install")) })
    }

    @SuppressLint("MissingPermission")    // asked before the first tap
    private fun open(): AudioRecord? = try {
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val r = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, maxOf(min, RATE))      // half a second of room
        if (r.state == AudioRecord.STATE_INITIALIZED) r else { r.release(); null }
    } catch (_: Exception) { null }

    private fun bluetooth(r: AudioRecord): Boolean {
        val t = runCatching { r.routedDevice?.type }.getOrNull() ?: return false
        return t == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || (Build.VERSION.SDK_INT >= 31 && t == AudioDeviceInfo.TYPE_BLE_HEADSET)
    }

    companion object {
        const val RATE = 16000
        /** Press this long and it is hold mode (web: STT_HOLD). */
        const val HOLD = 350L
        /** Shorter is a slip, dropped without a word (web: STT_MIN). */
        const val MIN_MS = 500L
        /** Cut at 5 min (web: STT_MAX). */
        const val MAX_MS = 300_000L
    }
}
