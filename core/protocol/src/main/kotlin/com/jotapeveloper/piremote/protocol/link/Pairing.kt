package com.jotapeveloper.piremote.protocol.link

import com.jotapeveloper.piremote.protocol.PiJson
import com.jotapeveloper.piremote.protocol.long
import com.jotapeveloper.piremote.protocol.str
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/** A pending request: the PC shows the same [digits] and approves it. */
data class PairTicket(val id: String, val digits: String, val waitSeconds: Long)

sealed interface PairOutcome {
    data class Approved(val token: String) : PairOutcome
    data object Denied : PairOutcome
    /** Not answered in time, or the code was already used. */
    data object Expired : PairOutcome
}

class PairException(val reason: Reason) : Exception(reason.name) {
    enum class Reason {
        /** Code used, renewed or older than 5 minutes. */
        EXPIRED,
        /** No pi remote window open on the PC to approve it. */
        NO_HOST,
        UNREACHABLE,
        BAD_RESPONSE,
    }
}

/**
 * Connect device, phone side (bridge: /api/pair/request + /api/pair/wait).
 * The QR never carries the token: the PC approves, then the token comes back.
 */
class PairingClient(private val http: OkHttpClient) {

    // long-poll lasts 25 s on the bridge (PAIR_POLL): read must outlast it
    private val poll = http.newBuilder().readTimeout(40, TimeUnit.SECONDS).build()

    suspend fun request(address: BridgeAddress, code: String): PairTicket {
        val body = buildJsonObject { put("code", code) }.toString()
            .toRequestBody(JSON_TYPE)
        val url = address.base.newBuilder().encodedPath("/api/pair/request").build()
        val (status, json) = call(http, Request.Builder().url(url).post(body).build())
        return when (status) {
            200 -> PairTicket(
                id = json.str("id") ?: throw PairException(PairException.Reason.BAD_RESPONSE),
                digits = json.str("digits") ?: "",
                waitSeconds = json.long("wait") ?: 120,
            )
            403 -> throw PairException(PairException.Reason.EXPIRED)
            409 -> throw PairException(PairException.Reason.NO_HOST)
            else -> throw PairException(PairException.Reason.BAD_RESPONSE)
        }
    }

    /** Long-polls until the PC answers or the request expires. */
    suspend fun await(address: BridgeAddress, ticket: PairTicket): PairOutcome {
        val url = address.base.newBuilder().encodedPath("/api/pair/wait")
            .addQueryParameter("id", ticket.id).build()
        while (true) {
            val (status, json) = call(poll, Request.Builder().url(url).get().build())
            if (status != 200) throw PairException(PairException.Reason.BAD_RESPONSE)
            when (json.str("status")) {
                "pending" -> continue
                "approved" -> return json.str("token")?.let { PairOutcome.Approved(it) }
                    ?: throw PairException(PairException.Reason.BAD_RESPONSE)
                "denied" -> return PairOutcome.Denied
                else -> return PairOutcome.Expired
            }
        }
    }

    private suspend fun call(client: OkHttpClient, req: Request): Pair<Int, JsonObject> {
        val res = try {
            client.newCall(req).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            throw PairException(PairException.Reason.UNREACHABLE)
        }
        return res.use {
            val text = it.body?.string().orEmpty()
            val json = runCatching { PiJson.parseToJsonElement(text).jsonObject }
                .getOrElse { JsonObject(emptyMap()) }
            it.code to json
        }
    }
}
