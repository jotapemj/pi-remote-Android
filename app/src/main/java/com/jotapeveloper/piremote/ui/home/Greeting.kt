package com.jotapeveloper.piremote.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import com.jotapeveloper.piremote.ui.theme.SourceSerifFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jotapeveloper.piremote.R
import java.util.Calendar
import kotlin.random.Random
import com.jotapeveloper.piremote.ui.theme.Pi

private enum class Band { MORNING, AFTERNOON, EVENING, LATE }

private fun bandOf(hour: Int) = when (hour) {
    in 6..11 -> Band.MORNING
    in 12..19 -> Band.AFTERNOON
    in 20..23 -> Band.EVENING
    else -> Band.LATE
}

private enum class Src { BAND, DAY, WEEKEND }

/** One pick: the line, by hour, weekday or weekend. */
private class Pick(val band: Band, val src: Src, val day: Int, val line: Int)

private fun pick(r: Random): Pick {
    val cal = Calendar.getInstance()
    val band = bandOf(cal.get(Calendar.HOUR_OF_DAY))
    val day = cal.get(Calendar.DAY_OF_WEEK)
    val weekend = day == Calendar.SATURDAY || day == Calendar.SUNDAY
    val roll = r.nextInt(100)
    // the day shows mostly in the morning (like Claude); the weekend all day long; Friday into the evening
    val src = when (band) {
        Band.MORNING -> if (roll < 40) Src.DAY else Src.BAND
        Band.AFTERNOON -> when {
            weekend && roll < 35 -> Src.WEEKEND
            roll >= 75 -> Src.DAY
            else -> Src.BAND
        }
        Band.EVENING -> when {
            day == Calendar.FRIDAY && roll < 30 -> Src.DAY
            weekend && roll < 25 -> Src.WEEKEND
            else -> Src.BAND
        }
        Band.LATE -> Src.BAND
    }
    // within the hour's set, the plain greeting is the most common: the variants season it
    val line = if (src == Src.BAND && r.nextInt(5) < 2) 0 else 1 + r.nextInt(100)
    return Pick(band, src, day, line)
}

private val DAYS = intArrayOf(R.array.greet_day_1, R.array.greet_day_2, R.array.greet_day_3, R.array.greet_day_4,
    R.array.greet_day_5, R.array.greet_day_6, R.array.greet_day_7)

/** The last greeting shown in this process: the next one differs. */
private var lastShown = ""

private val Rise = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

/**
 * An empty session greets instead of a bare hint (like Claude's start page,
 * in a serif like its own: Source Serif, whatever the chat font):
 * the cube and a greeting for the hour or the day. Picked anew per
 * session and on every return to the app, never the same twice in a row.
 */
@Composable
fun Greeting(session: Any?) {
    val c = Pi.colors
    // a new pick each time the app comes back to the front (and per session), never the same line twice in a row
    var visit by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { visit++ }
    val res = LocalContext.current.resources
    val line = remember(session, visit) {
        var out: String
        var tries = 0
        do {
            val p = pick(Random.Default)
            val lines = res.getStringArray(
                when (p.src) {
                    Src.DAY -> DAYS[p.day - 1]
                    Src.WEEKEND -> R.array.greet_weekend
                    Src.BAND -> when (p.band) {
                        Band.MORNING -> R.array.greet_morning
                        Band.AFTERNOON -> R.array.greet_afternoon
                        Band.EVENING -> R.array.greet_evening
                        Band.LATE -> R.array.greet_late
                    }
                },
            )
            // BAND: index 0 is the plain one; DAY and WEEKEND: any of them
            val l = when {
                p.src != Src.BAND -> lines[p.line % lines.size]
                p.line == 0 || lines.size == 1 -> lines[0]
                else -> lines[1 + (p.line - 1) % (lines.size - 1)]
            }
            out = l
        } while (++tries < 8 && out == lastShown)
        lastShown = out
        out
    }
    val show = remember(session, visit) { Animatable(0f) }
    LaunchedEffect(session, visit) { show.animateTo(1f, tween(520, easing = Rise)) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.padding(horizontal = 28.dp).padding(bottom = 40.dp).graphicsLayer {
                alpha = show.value
                translationY = (1f - show.value) * 10.dp.toPx()
            },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // the cube above, the greeting under it (centered column)
            Icon(painterResource(R.drawable.pi_cube_mask), null, Modifier.padding(bottom = 6.dp).size(40.dp), tint = c.amber)
            Text(line, fontFamily = SourceSerifFamily, fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.Normal,
                color = c.ink, textAlign = TextAlign.Center)
        }
    }
}
