package com.jotapeveloper.piremote.protocol.link

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** The bridge's default port (`PI_WEB_PORT`). */
const val DEFAULT_PORT = 8770

/**
 * What the user typed, pasted or scanned, normalized.
 * Accepted: `100.1.2.3`, `100.1.2.3:8770`, `http://host:8770/`,
 * the startup link `http://host:8770/?token=…`, the QR link `…/?pair=…`
 * and `https://machine.tailnet.ts.net/` (tailscale serve).
 */
data class BridgeAddress(
    /** Scheme, host and port only, e.g. `http://100.1.2.3:8770/`. */
    val base: HttpUrl,
    val token: String? = null,
    val pairCode: String? = null,
) {
    /** WebSocket endpoint with the token, as the web client opens it. */
    fun wsUrl(token: String): String {
        val ws = if (base.isHttps) "wss" else "ws"
        val q = base.newBuilder().encodedPath("/ws").addQueryParameter("token", token).build()
        return ws + q.toString().removePrefix(base.scheme)
    }

    /** `host:port` for display; the port is hidden when it's the scheme default. */
    val display: String
        get() = if (base.port == HttpUrl.defaultPort(base.scheme)) base.host else "${base.host}:${base.port}"

    companion object {
        fun parse(input: String): BridgeAddress? {
            val raw = input.trim()
            if (raw.isEmpty() || raw.any { it.isWhitespace() }) return null
            val hasScheme = raw.contains("://")
            val withScheme = if (hasScheme) raw else "http://$raw"
            val url = withScheme.toHttpUrlOrNull() ?: return null
            if (url.host.isEmpty()) return null

            // no explicit port on plain http: it's the bridge's, not 80
            val authority = withScheme.substringAfter("://").substringBefore('/').substringBefore('?')
            val explicitPort = authority.substringAfterLast(']').contains(':')
            val port = if (!explicitPort && url.scheme == "http") DEFAULT_PORT else url.port

            val base = HttpUrl.Builder().scheme(url.scheme).host(url.host).port(port).build()
            return BridgeAddress(
                base = base,
                token = url.queryParameter("token")?.takeIf { it.isNotBlank() },
                pairCode = url.queryParameter("pair")?.takeIf { it.isNotBlank() },
            )
        }
    }
}
