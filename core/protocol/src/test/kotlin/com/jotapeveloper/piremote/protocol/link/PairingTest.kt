package com.jotapeveloper.piremote.protocol.link

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Pairing against a fake bridge answering like pi_web_bridge.py. */
class PairingTest {

    private lateinit var server: MockWebServer
    private val client = PairingClient(bridgeHttpClient("pi remote test (Android)"))
    private val addr get() = BridgeAddress.parse(server.url("/").toString())!!

    @Before fun up() { server = MockWebServer().apply { start() } }
    @After fun down() = server.shutdown()

    private fun json(code: Int, body: String) =
        MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)

    @Test
    fun requestThenApproved() = runBlocking {
        server.enqueue(json(200, """{"id":"r1","digits":"0427","wait":120}"""))
        server.enqueue(json(200, """{"status":"pending"}"""))
        server.enqueue(json(200, """{"status":"approved","token":"secret"}"""))

        val t = client.request(addr, "CODE")
        assertEquals(PairTicket("r1", "0427", 120), t)
        assertEquals(PairOutcome.Approved("secret"), client.await(addr, t))

        val first = server.takeRequest()
        assertEquals("/api/pair/request", first.path)
        assertEquals("""{"code":"CODE"}""", first.body.readUtf8())
        assertTrue(first.getHeader("User-Agent")!!.contains("Android"), "PC must see the device")
        assertEquals("/api/pair/wait?id=r1", server.takeRequest().path)
    }

    @Test
    fun usedCodeIsExpired() = runBlocking {
        server.enqueue(json(403, """{"error":"expired"}"""))
        val e = assertFailsWith<PairException> { client.request(addr, "OLD") }
        assertEquals(PairException.Reason.EXPIRED, e.reason)
    }

    @Test
    fun nobodyOnThePc() = runBlocking {
        server.enqueue(json(409, """{"error":"nohost"}"""))
        val e = assertFailsWith<PairException> { client.request(addr, "C") }
        assertEquals(PairException.Reason.NO_HOST, e.reason)
    }

    @Test
    fun deniedAndExpired() = runBlocking {
        val t = PairTicket("r", "1", 120)
        server.enqueue(json(200, """{"status":"denied"}"""))
        assertEquals(PairOutcome.Denied, client.await(addr, t))
        server.enqueue(json(200, """{"status":"expired"}"""))
        assertEquals(PairOutcome.Expired, client.await(addr, t))
    }

    @Test
    fun bridgeDown() = runBlocking {
        val gone = addr
        server.shutdown()
        val e = assertFailsWith<PairException> { client.request(gone, "C") }
        assertEquals(PairException.Reason.UNREACHABLE, e.reason)
    }
}
