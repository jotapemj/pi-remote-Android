package com.jotapeveloper.piremote.protocol.link

import com.jotapeveloper.piremote.protocol.PiJson
import com.jotapeveloper.piremote.protocol.bool
import com.jotapeveloper.piremote.protocol.str
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.SecureRandom

/**
 * One live dictation on the bridge (web: sttPump, POST /api/stt/live).
 * Raw PCM int16 mono 16 kHz goes in chunks; [sent] is the offset the bridge
 * already holds, so a retry never doubles audio. One call at a time.
 */
class SttLive(
    private val http: OkHttpClient,
    private val base: HttpUrl,
    private val token: String,
    /** Two or three letters, or empty to let the bridge detect it. */
    private val lang: String,
    val sid: String = newSid(),
) {
    /** Bytes the bridge has. */
    var sent = 0L
        private set

    /** [code] 0 = no answer (network). [text] fixed, [tent] still tentative. */
    data class Reply(val code: Int, val text: String = "", val tent: String = "", val error: String? = null, val full: Boolean = false) {
        val ok get() = code in 200..299
        /** Fixed and tentative together, as the box shows it. */
        val shown get() = listOf(text, tent).filter { it.isNotBlank() }.joinToString(" ").trim()
    }

    /** A chunk while recording; the bridge answers with the text so far. */
    suspend fun chunk(pcm: ByteArray): Reply = post(pcm, null).also { if (it.ok) sent += pcm.size }

    /** The last chunk: closes and waits for the final text (502 = error without text). */
    suspend fun finish(pcm: ByteArray): Reply = post(pcm, "1").also { if (it.ok) sent += pcm.size }

    /** Drops it on the bridge; nobody waits for the answer. */
    fun cancel() {
        runCatching { http.newCall(request(ByteArray(0), "cancel")).enqueue(Ignore) }
    }

    // off the main thread: the body is read and parsed after await resumes in the caller's context
    private suspend fun post(pcm: ByteArray, end: String?): Reply = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { postNow(pcm, end) }

    private suspend fun postNow(pcm: ByteArray, end: String?): Reply = try {
        http.newCall(request(pcm, end)).await().use { res ->
            val d = runCatching { PiJson.parseToJsonElement(res.body?.string().orEmpty()).jsonObject }.getOrNull() ?: JsonObject(emptyMap())
            Reply(res.code, d.str("text").orEmpty(), d.str("tent").orEmpty(), d.str("error"), d.bool("full"))
        }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        Reply(0)
    }

    private fun request(pcm: ByteArray, end: String?): Request {
        val url = base.newBuilder().addPathSegments("api/stt/live")
            .addQueryParameter("token", token).addQueryParameter("sid", sid)
            .addQueryParameter("off", sent.toString()).addQueryParameter("lang", lang)
            .apply { if (end != null) addQueryParameter("end", end) }.build()
        return Request.Builder().url(url).post(pcm.toRequestBody(OCTET)).build()
    }

    private object Ignore : okhttp3.Callback {
        override fun onFailure(call: okhttp3.Call, e: java.io.IOException) = Unit
        override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) = response.close()
    }

    companion object {
        private val OCTET = "application/octet-stream".toMediaType()
        private val rnd = SecureRandom()

        /** 12 base-36 characters: the bridge wants 8 to 40 alphanumerics. */
        fun newSid(): String = buildString { repeat(12) { append("0123456789abcdefghijklmnopqrstuvwxyz"[rnd.nextInt(36)]) } }

        /** Shorts to the little-endian bytes the bridge reads. */
        fun pcmBytes(s: ShortArray, n: Int = s.size): ByteArray {
            val out = ByteArray(n * 2)
            for (i in 0 until n) { val v = s[i].toInt(); out[2 * i] = v.toByte(); out[2 * i + 1] = (v shr 8).toByte() }
            return out
        }
    }
}
