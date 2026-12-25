package com.jotapeveloper.piremote.protocol.link

import com.jotapeveloper.piremote.protocol.Conversation
import com.jotapeveloper.piremote.protocol.Reducer
import com.jotapeveloper.piremote.protocol.ServerMessage
import com.jotapeveloper.piremote.protocol.toJson
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/** Tunables; tests shrink them. Defaults match the web client. */
data class LinkTiming(
    val firstBackoffMs: Long = 500,
    val maxBackoffMs: Long = 8_000,
    /** No pong this fast after coming back = the socket is dead. */
    val pongWaitMs: Long = 1_500,
    val requestTimeoutMs: Long = 15_000,
)

sealed interface LinkStatus {
    /** Not started, or stopped (logged out). */
    data object Idle : LinkStatus
    /** Socket open and the snapshot arrived. */
    data object Up : LinkStatus
    /**
     * Trying to (re)connect. [sinceMs]: when the link went missing, so the
     * UI only speaks after a grace period. [failures]: attempts that failed.
     */
    data class Down(val sinceMs: Long, val failures: Int) : LinkStatus
    /** The bridge refused the token: retrying is pointless. */
    data object Rejected : LinkStatus
}

class LinkDownException : Exception("no link to the bridge")

/**
 * The one connection to the bridge. Owns the transcript state, reconnects
 * silently and merges what it missed (no redraw).
 *
 * All mutable state lives on one confined dispatcher; OkHttp callbacks hop
 * onto it and are dropped if they belong to an older socket ([gen]).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BridgeLink(
    private val http: OkHttpClient,
    parent: CoroutineScope,
    private val timing: LinkTiming = LinkTiming(),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val confined = Dispatchers.Default.limitedParallelism(1)
    private val scope = CoroutineScope(parent.coroutineContext + SupervisorJob() + confined)

    private val _conversation = MutableStateFlow(Conversation())
    val conversation: StateFlow<Conversation> = _conversation.asStateFlow()

    private val _status = MutableStateFlow<LinkStatus>(LinkStatus.Idle)
    val status: StateFlow<LinkStatus> = _status.asStateFlow()

    /** Every message except pongs, for what isn't transcript (rpc, drop...). */
    private val _events = MutableSharedFlow<ServerMessage>(extraBufferCapacity = 64)
    val events: SharedFlow<ServerMessage> = _events.asSharedFlow()

    private var address: BridgeAddress? = null
    private var token: String = ""
    @Volatile private var ws: WebSocket? = null
    private var gen = 0
    private var backoff = timing.firstBackoffMs
    private var downSince = 0L
    private var failures = 0
    private var foreground = true
    private var retryJob: Job? = null
    private var pongJob: Job? = null
    private val waiters = mutableListOf<Pair<String, CompletableDeferred<JsonObject>>>()

    fun start(address: BridgeAddress, token: String) {
        scope.launch {
            this@BridgeLink.address = address
            this@BridgeLink.token = token
            _conversation.value = Conversation()
            failures = 0
            relink()
        }
    }

    /** Closes the link; the returned job completes once it's closed. */
    fun stop(): Job =
        scope.launch {
            address = null
            gen++
            ws?.close(1000, null)
            ws = null
            retryJob?.cancel(); pongJob?.cancel()
            waiters.forEach { it.second.completeExceptionally(LinkDownException()) }
            waiters.clear()
            _status.value = LinkStatus.Idle
            _conversation.value = Conversation()
        }

    /**
     * App in front again (or network back): the socket may be dead without
     * knowing it. Ask with a ping; no pong in time = reconnect now.
     */
    fun checkAlive() {
        scope.launch {
            if (address == null || _status.value == LinkStatus.Rejected) return@launch
            val s = ws ?: return@launch relink()
            if (!s.send(PING)) return@launch relink()
            // back in front: the bridge re-probes the model now, not in 15 s
            s.send(HEALTH)
            pongJob?.cancel()
            pongJob = scope.launch {
                delay(timing.pongWaitMs)
                relink()
            }
        }
    }

    /** In the background a dead link waits for [checkAlive] instead of retrying. */
    fun setForeground(value: Boolean) {
        scope.launch {
            foreground = value
            if (value && _status.value is LinkStatus.Down && ws == null) relink()
        }
    }

    /**
     * Asked before every [send]: false holds the message (the app asks the
     * user first, then calls [sendNow]). A held message counts as taken.
     */
    @Volatile var gate: ((JsonObject) -> Boolean)? = null

    /** Fire and forget. False when there is no open socket. */
    fun send(message: JsonObject): Boolean = if (gate?.invoke(message) == false) true else sendNow(message)

    /** Past the [gate]. */
    fun sendNow(message: JsonObject): Boolean = ws?.send(message.toString()) ?: false

    /**
     * Command with an answer: waits for the `rpc` reply named [type].
     * The bridge matches by name only, like the web client. [timeoutMs]
     * grows for work that takes minutes (a package install).
     */
    suspend fun request(type: String, fields: Map<String, Any?> = emptyMap(), timeoutMs: Long = timing.requestTimeoutMs): JsonObject {
        val waiter = CompletableDeferred<JsonObject>()
        val entry = type to waiter
        withContext(confined) { waiters += entry }
        try {
            if (!send(command(type, fields))) throw LinkDownException()
            return withTimeout(timeoutMs) { waiter.await() }
        } finally {
            withContext(NonCancellable + confined) { waiters.remove(entry) }
        }
    }

    // --- internals, all on `confined`

    private fun relink() {
        retryJob?.cancel()
        pongJob?.cancel()
        backoff = timing.firstBackoffMs
        markDown()
        connect()
    }

    private fun connect() {
        val addr = address ?: return
        gen++
        val my = gen
        ws?.cancel()
        val req = Request.Builder().url(addr.wsUrl(token)).build()
        ws = http.newWebSocket(req, Listener(my))
    }

    private fun markDown() {
        if (_status.value !is LinkStatus.Down) downSince = clock()
        _status.value = LinkStatus.Down(downSince, failures)
    }

    private fun failed(response: Response?) {
        ws = null
        pongJob?.cancel()
        if (response?.code == 403) {               // token refused at the handshake
            _status.value = LinkStatus.Rejected
            return
        }
        failures++
        markDown()
        if (!foreground) return                     // wait for checkAlive
        val wait = backoff
        backoff = (backoff * 2).coerceAtMost(timing.maxBackoffMs)
        retryJob?.cancel()
        retryJob = scope.launch {
            delay(wait)
            connect()
        }
    }

    private fun handle(text: String) {
        val m = ServerMessage.parse(text) ?: return
        pongJob?.cancel()                           // any message proves it's alive
        if (m == ServerMessage.Pong) return
        if (m is ServerMessage.Rpc) {
            waiters.firstOrNull { it.first == m.command }?.let {
                waiters.remove(it)
                it.second.complete(m.data)
            }
        }
        val next = Reducer.reduce(_conversation.value, m)
        if (next !== _conversation.value) _conversation.value = next
        if (m is ServerMessage.Snapshot) {
            failures = 0
            backoff = timing.firstBackoffMs
            _status.value = LinkStatus.Up
        }
        _events.tryEmit(m)
    }

    private inner class Listener(private val my: Int) : WebSocketListener() {
        private fun onLink(block: () -> Unit) {
            scope.launch { if (my == gen) block() }
        }

        override fun onMessage(webSocket: WebSocket, text: String) = onLink { handle(text) }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) =
            onLink { failed(response) }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(code, null)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = onLink {
            if (code == 4003) {
                ws = null
                _status.value = LinkStatus.Rejected
            } else {
                failed(null)
            }
        }
    }

    companion object {
        private const val PING = """{"type":"ping"}"""
        private const val HEALTH = """{"type":"health_check"}"""

        fun command(type: String, fields: Map<String, Any?>): JsonObject =
            JsonObject(mapOf("type" to JsonPrimitive(type)) + fields.mapValues { (_, v) -> toJson(v) })
    }
}
