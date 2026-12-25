package com.jotapeveloper.piremote.protocol

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** `state.health` (bridge 0.144): only an explicit false is down. */
class HealthStateTest {
    private fun st(json: String) = BridgeState(Json.parseToJsonElement(json) as JsonObject)

    @Test fun modelInUseDown() {
        val s = st("""{"modelProvider":"lm","health":{"lm":false,"oa":true}}""")
        assertTrue(s.modelDown)
        assertTrue(s.providerDown("lm"))
        assertFalse(s.providerDown("oa"))
    }

    @Test fun unknownCountsAsUp() {
        // an old bridge (no health), a provider not probed yet, no model
        assertFalse(st("""{"modelProvider":"lm"}""").modelDown)
        assertFalse(st("""{"modelProvider":"lm","health":{}}""").modelDown)
        assertFalse(st("""{"health":{"lm":false}}""").modelDown)
    }
}
