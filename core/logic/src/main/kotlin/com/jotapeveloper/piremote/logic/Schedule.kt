package com.jotapeveloper.piremote.logic

import com.jotapeveloper.piremote.protocol.arr
import com.jotapeveloper.piremote.protocol.long
import com.jotapeveloper.piremote.protocol.str
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/**
 * A scheduled task's next run, the same count as the bridge's
 * `pi_sched.next_run` (web: schedNextRun): epoch seconds strictly after
 * [after], in local time, or null when there are no more (once, past).
 */
object Schedule {
    val KINDS = listOf("once", "hours", "daily", "weekly", "monthly")

    fun nextRun(s: JsonObject, after: Long, zone: ZoneId = ZoneId.systemDefault()): Long? {
        val (h, m) = hm(s.str("at"))
        val base = ZonedDateTime.ofInstant(java.time.Instant.ofEpochSecond(after), zone)
        fun at(d: ZonedDateTime) = d.withHour(h).withMinute(m).truncatedTo(ChronoUnit.MINUTES)
        return when (s.str("kind")) {
            "once" -> runCatching { LocalDateTime.parse(s.str("date").orEmpty()).atZone(zone).toEpochSecond() }
                .getOrNull()?.takeIf { it > after }
            "hours" -> {
                val n = (s.long("every") ?: 1L).coerceIn(1, 168)
                var t = at(base)
                while (t.toEpochSecond() > after) t = t.minusHours(n)      // today's anchor, in the past
                while (t.toEpochSecond() <= after) t = t.plusHours(n)
                t.toEpochSecond()
            }
            "daily" -> at(base).let { if (it.toEpochSecond() <= after) it.plusDays(1) else it }.toEpochSecond()
            "weekly" -> {
                val days = s.arr("days")?.mapNotNull { (it as? JsonPrimitive)?.intOrNull }?.filter { it in 0..6 }?.toSet().orEmpty()
                (0L..7L).map { at(base.plusDays(it)) }
                    .firstOrNull { (it.dayOfWeek.value - 1) in days && it.toEpochSecond() > after }?.toEpochSecond()
            }
            "monthly" -> {
                val day = (s.long("day") ?: 1L).toInt().coerceIn(1, 31)
                var ym = java.time.YearMonth.from(base)
                repeat(14) {
                    // 31 = the month's last day
                    val t = ym.atDay(minOf(day, ym.lengthOfMonth())).atTime(h, m).atZone(zone)
                    if (t.toEpochSecond() > after) return t.toEpochSecond()
                    ym = ym.plusMonths(1)
                }
                null
            }
            else -> null
        }
    }

    private fun hm(s: String?): Pair<Int, Int> {
        // anything that doesn't fit is 09:00, as the bridge does
        val p = (s ?: "").split(":")
        val h = p.getOrNull(0)?.toIntOrNull()
        val m = p.getOrNull(1)?.toIntOrNull()
        return if (h != null && m != null && h in 0..23 && m in 0..59) h to m else 9 to 0
    }
}
