package com.jotapeveloper.piremote.protocol.link

import com.jotapeveloper.piremote.protocol.str
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The link against a fake bridge speaking the real WebSocket protocol. */
class BridgeLinkTest {

    private val snapshot =
        """{"type":"snapshot","cwd":"C:/p","state":{"sessionFile":"a.jsonl","running":false},""" +
            """"items":[{"id":1,"kind":"user","text":"hi"}]}"""

    private lateinit var server: MockWebServer
    private lateinit var scope: CoroutineScope
    private lateinit var link: BridgeLink
    private val received = LinkedBlockingQueue<String>()

    @Before fun up() {
        server = MockWebServer().apply { start() }
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val fast = LinkTiming(firstBackoffMs = 50, maxBackoffMs = 200, pongWaitMs = 300, requestTimeoutMs = 2_000)
        link = BridgeLink(bridgeHttpClient("test (Android)"), scope, fast)
    }

    @After fun down() {
        runBlocking { link.stop().join() }
        scope.cancel()
        // sockets the server side still holds make MockWebServer give up waiting; harmless here
        runCatching { server.shutdown() }
    }

    private val address get() = BridgeAddress.parse(server.url("/").toString())!!

    /** One accepted socket: sends the snapshot, then runs [script] on each message. */
    private fun accept(
        answerPings: Boolean = true,
        onOpen: (WebSocket) -> Unit = {},
        script: (WebSocket, String) -> Unit = { _, _ -> },
    ) = server.enqueue(MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            webSocket.send(snapshot)
            onOpen(webSocket)
        }
        override fun onMessage(webSocket: WebSocket, text: String) {
            received.add(text)
            if (text.contains("\"ping\"")) {
                if (answerPings) webSocket.send("""{"type":"pong"}""")
            } else script(webSocket, text)
        }
    }))

    private fun <T> wait(block: suspend () -> T): T = runBlocking { withTimeout(5_000) { block() } }

    @Test
    fun connectsWithTheTokenAndGetsTheSnapshot() {
        accept()
        link.start(address, "tok")
        wait { link.status.first { it == LinkStatus.Up } }
        val c = link.conversation.value
        assertTrue(c.ready)
        assertEquals(listOf(1L), c.items.map { it.id })
        assertEquals("/ws?token=tok", server.takeRequest().path)
    }

    @Test
    fun streamedDeltasReachTheConversation() {
        accept(onOpen = { ws ->
            ws.send("""{"type":"item","item":{"id":2,"kind":"assistant","text":"He","streaming":true}}""")
            ws.send("""{"type":"delta","id":2,"delta":"llo"}""")
        })
        link.start(address, "tok")
        wait { link.conversation.first { it.items.lastOrNull()?.text == "Hello" } }
    }

    @Test
    fun droppedSocketReconnectsAndMergesWithoutChange() {
        accept(onOpen = { ws -> ws.close(1001, "bye") })   // dies right after the snapshot
        accept()
        link.start(address, "tok")
        val first = wait { link.conversation.first { it.ready } }
        wait {
            while (server.requestCount < 2) delay(10)
            link.status.first { it == LinkStatus.Up }
        }
        Thread.sleep(100)
        assertSame(first, link.conversation.value, "same snapshot after reconnect: nothing redrawn")
    }

    @Test
    fun refusedTokenStopsRetrying() {
        server.enqueue(MockResponse().setResponseCode(403))
        link.start(address, "bad")
        wait { link.status.first { it == LinkStatus.Rejected } }
        Thread.sleep(400)
        assertEquals(1, server.requestCount, "no retries after a refused token")
    }

    @Test
    fun gateHoldsAMessageUntilSentNow() {
        accept()
        link.start(address, "tok")
        wait { link.status.first { it == LinkStatus.Up } }
        var held: kotlinx.serialization.json.JsonObject? = null
        link.gate = { m -> if (m.str("type") == "new_session") { held = m; false } else true }
        val m = kotlinx.serialization.json.buildJsonObject { put("type", kotlinx.serialization.json.JsonPrimitive("new_session")) }
        assertTrue(link.send(m), "held counts as taken")
        assertTrue(link.send(kotlinx.serialization.json.buildJsonObject { put("type", kotlinx.serialization.json.JsonPrimitive("prompt")) }))
        assertEquals("prompt", kotlinx.serialization.json.Json.parseToJsonElement(received.poll(2, TimeUnit.SECONDS)!!).let { (it as kotlinx.serialization.json.JsonObject).str("type") })
        assertSame(m, held)
        assertTrue(link.sendNow(held!!))
        assertTrue(received.poll(2, TimeUnit.SECONDS)!!.contains("new_session"))
    }

    @Test
    fun requestGetsItsRpcReply() {
        accept(script = { ws, text ->
            if (text.contains("git_status"))
                ws.send("""{"type":"rpc","command":"git_status","data":{"branch":"main"}}""")
        })
        link.start(address, "tok")
        wait { link.status.first { it == LinkStatus.Up } }
        val data = wait { link.request("git_status") }
        assertEquals("main", data.str("branch"))
    }

    @Test
    fun deadSocketFoundByCheckAliveReconnects() {
        accept(answerPings = false)                         // frozen: never answers
        accept()
        link.start(address, "tok")
        wait { link.status.first { it == LinkStatus.Up } }
        link.checkAlive()
        wait { while (server.requestCount < 2) delay(10) }
        wait { link.status.first { it == LinkStatus.Up } }
    }

    @Test
    fun liveSocketAnswersThePingAndStays() {
        accept()
        link.start(address, "tok")
        wait { link.status.first { it == LinkStatus.Up } }
        link.checkAlive()
        assertEquals("""{"type":"ping"}""", received.poll(2, TimeUnit.SECONDS))
        assertEquals("""{"type":"health_check"}""", received.poll(2, TimeUnit.SECONDS), "the model is probed again too")
        Thread.sleep(600)                                   // past pongWaitMs
        assertEquals(1, server.requestCount, "a pong keeps the socket")
        assertEquals(LinkStatus.Up, link.status.value)
    }
}
