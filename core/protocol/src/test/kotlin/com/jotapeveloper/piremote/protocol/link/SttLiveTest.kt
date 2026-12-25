package com.jotapeveloper.piremote.protocol.link

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Live dictation against a fake bridge answering like /api/stt/live. */
class SttLiveTest {

    private lateinit var server: MockWebServer
    private val http = bridgeHttpClient("pi remote test (Android)")

    @Before fun up() { server = MockWebServer().apply { start() } }
    @After fun down() = server.shutdown()

    private fun json(code: Int, body: String) =
        MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)

    private fun live(lang: String = "") = SttLive(http, server.url("/"), "tok", lang, sid = "abc12345xyz")

    @Test
    fun offsetGrowsOnlyWithAcceptedChunks() = runBlocking {
        server.enqueue(json(200, """{"text":"hola","tent":"que tal"}"""))
        server.enqueue(json(409, """{"error":"gap"}"""))
        server.enqueue(json(200, """{"text":"hola que tal"}"""))
        val s = live("es")

        val a = s.chunk(ByteArray(9600))
        assertEquals("hola que tal", a.shown)
        assertEquals(9600, s.sent)
        val r1 = server.takeRequest()
        assertEquals("/api/stt/live?token=tok&sid=abc12345xyz&off=0&lang=es", r1.path)
        assertEquals(9600, r1.bodySize)

        val b = s.chunk(ByteArray(100))
        assertFalse(b.ok)
        assertEquals("gap", b.error)
        assertEquals(9600, s.sent, "a refused chunk is not counted")
        assertTrue(server.takeRequest().path!!.contains("off=9600"))

        val c = s.finish(ByteArray(0))
        assertTrue(c.ok)
        assertEquals("hola que tal", c.text)
        assertTrue(server.takeRequest().path!!.endsWith("off=9600&lang=es&end=1"))
    }

    @Test
    fun fullAndErrors() = runBlocking {
        server.enqueue(json(200, """{"text":"x","full":true}"""))
        server.enqueue(json(502, """{"text":"","error":"server down"}"""))
        val s = live()
        assertTrue(s.chunk(ByteArray(2)).full)
        val f = s.finish(ByteArray(0))
        assertEquals(502, f.code)
        assertEquals("server down", f.error)
    }

    @Test
    fun noAnswerIsCodeZero() = runBlocking {
        val s = live()
        server.shutdown()
        assertEquals(0, s.chunk(ByteArray(2)).code)
        assertEquals(0, s.sent)
    }

    @Test
    fun cancelSaysSo() {
        server.enqueue(json(200, "{}"))
        live().cancel()
        val r = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertTrue(r.path!!.endsWith("&end=cancel"))
    }

    @Test
    fun sidAndPcm() {
        val sid = SttLive.newSid()
        assertTrue(Regex("[a-z0-9]{12}").matches(sid))
        // little endian, as the bridge's numpy int16 reads it
        val b = SttLive.pcmBytes(shortArrayOf(1, -2, 0x1234))
        assertEquals(listOf(1, 0, -2, -1, 0x34, 0x12), b.map { it.toInt() })
    }
}
