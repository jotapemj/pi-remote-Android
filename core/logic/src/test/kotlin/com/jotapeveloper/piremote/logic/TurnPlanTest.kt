package com.jotapeveloper.piremote.logic

import com.jotapeveloper.piremote.logic.TurnFx.ASK
import com.jotapeveloper.piremote.logic.TurnFx.ASK_GONE
import com.jotapeveloper.piremote.logic.TurnFx.DONE
import com.jotapeveloper.piremote.logic.TurnFx.DONE_GONE
import com.jotapeveloper.piremote.logic.TurnFx.REFRESH
import com.jotapeveloper.piremote.logic.TurnFx.START
import com.jotapeveloper.piremote.logic.TurnFx.STOP
import org.junit.Test
import kotlin.test.assertEquals

class TurnPlanTest {
    private val idle = TurnView()

    @Test
    fun startsOnlyInFront() {
        assertEquals(setOf(START), turnEffects(idle, TurnView(busy = true), serviceOn = false))
        // Android 12+ refuses a start from the background
        assertEquals(emptySet(), turnEffects(idle.copy(visible = false), TurnView(busy = true, visible = false), serviceOn = false))
    }

    @Test
    fun stopsWhenSettled() {
        val busy = TurnView(busy = true)
        assertEquals(setOf(STOP), turnEffects(busy, idle, serviceOn = true))
        // away: plus the "finished" notice
        assertEquals(setOf(STOP, DONE), turnEffects(busy.copy(visible = false), idle.copy(visible = false), serviceOn = true))
    }

    @Test
    fun questionWhileAway() {
        val away = TurnView(busy = true, visible = false)
        val asked = away.copy(waiting = true, ask = "a1")
        assertEquals(setOf(REFRESH, ASK), turnEffects(away, asked, serviceOn = true))
        // answered: the notice goes
        assertEquals(setOf(REFRESH, ASK_GONE), turnEffects(asked, away, serviceOn = true))
        // on screen: the card is there, no notice
        assertEquals(setOf(REFRESH), turnEffects(TurnView(busy = true), TurnView(busy = true, waiting = true, ask = "a1"), serviceOn = true))
    }

    @Test
    fun leavingWithOpenQuestionNotifies() {
        val open = TurnView(busy = true, waiting = true, ask = "a1")
        assertEquals(setOf(ASK), turnEffects(open, open.copy(visible = false), serviceOn = true))
    }

    @Test
    fun comingBackClears() {
        val away = TurnView(visible = false)
        assertEquals(setOf(DONE_GONE, ASK_GONE), turnEffects(away, idle, serviceOn = false))
    }

    @Test
    fun turnStartedAwayStartsOnReturn() {
        val away = TurnView(busy = true, visible = false)
        assertEquals(setOf(START, DONE_GONE, ASK_GONE), turnEffects(away, away.copy(visible = true), serviceOn = false))
    }
}
