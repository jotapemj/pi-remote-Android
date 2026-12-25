package com.jotapeveloper.piremote.logic

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Same answers as the bridge's pi_sched.next_run (UTC here so the clock doesn't matter). */
class ScheduleTest {
    private val z = ZoneOffset.UTC
    private fun t(y: Int, mo: Int, d: Int, h: Int, m: Int = 0) = ZonedDateTime.of(y, mo, d, h, m, 0, 0, z).toEpochSecond()
    private fun s(json: String) = Json.parseToJsonElement(json) as JsonObject
    // Wednesday 23 Dec 2026, 10:00
    private val now = t(2026, 12, 23, 10)

    @Test fun daily() {
        assertEquals(t(2026, 12, 24, 9), Schedule.nextRun(s("""{"kind":"daily","at":"09:00"}"""), now, z))
        assertEquals(t(2026, 12, 23, 11), Schedule.nextRun(s("""{"kind":"daily","at":"11:00"}"""), now, z))
        // exactly now is not after now
        assertEquals(t(2026, 12, 24, 10), Schedule.nextRun(s("""{"kind":"daily","at":"10:00"}"""), now, z))
    }

    @Test fun badTimeIsNine() {
        assertEquals(t(2026, 12, 24, 9), Schedule.nextRun(s("""{"kind":"daily","at":"25:99"}"""), now, z))
    }

    @Test fun everyFewHoursFromTheAnchor() {
        // from 09:00 every 3 h: 09, 12, 15...
        assertEquals(t(2026, 12, 23, 12), Schedule.nextRun(s("""{"kind":"hours","every":3,"at":"09:00"}"""), now, z))
        // anchor later today walks back first: 23:00 - 4 h steps → 11:00
        assertEquals(t(2026, 12, 23, 11), Schedule.nextRun(s("""{"kind":"hours","every":4,"at":"23:00"}"""), now, z))
    }

    @Test fun weeklyMondayIsZero() {
        // Mon(0) and Fri(4): next is Friday 25
        assertEquals(t(2026, 12, 25, 9), Schedule.nextRun(s("""{"kind":"weekly","days":[0,4],"at":"09:00"}"""), now, z))
        // today (Wed = 2) still ahead
        assertEquals(t(2026, 12, 23, 22), Schedule.nextRun(s("""{"kind":"weekly","days":[2],"at":"22:00"}"""), now, z))
        // today passed: a week on
        assertEquals(t(2026, 12, 30, 9), Schedule.nextRun(s("""{"kind":"weekly","days":[2],"at":"09:00"}"""), now, z))
        assertNull(Schedule.nextRun(s("""{"kind":"weekly","days":[],"at":"09:00"}"""), now, z))
    }

    @Test fun monthlyClampsToTheLastDay() {
        assertEquals(t(2026, 12, 31, 9), Schedule.nextRun(s("""{"kind":"monthly","day":31,"at":"09:00"}"""), now, z))
        assertEquals(t(2027, 2, 28, 9), Schedule.nextRun(s("""{"kind":"monthly","day":31,"at":"09:00"}"""), t(2027, 1, 31, 10), z))
        assertEquals(t(2027, 1, 5, 9), Schedule.nextRun(s("""{"kind":"monthly","day":5,"at":"09:00"}"""), now, z))
    }

    @Test fun onceOnlyAhead() {
        assertEquals(t(2026, 12, 24, 9), Schedule.nextRun(s("""{"kind":"once","date":"2026-12-24T09:00"}"""), now, z))
        assertNull(Schedule.nextRun(s("""{"kind":"once","date":"2026-12-22T09:00"}"""), now, z))
        assertNull(Schedule.nextRun(s("""{"kind":"once","date":"nope"}"""), now, z))
    }
}
