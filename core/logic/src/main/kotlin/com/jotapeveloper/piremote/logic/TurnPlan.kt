package com.jotapeveloper.piremote.logic

/** What the background side looks at: the turn, the open question, and whether the app is on screen. */
data class TurnView(
    /** pi works or waits for an answer. */
    val busy: Boolean = false,
    val waiting: Boolean = false,
    /** Key of the question still open, if any. */
    val ask: String? = null,
    val visible: Boolean = true,
)

/** Things to do on a change. */
enum class TurnFx { START, REFRESH, STOP, ASK, ASK_GONE, DONE, DONE_GONE }

/**
 * Background rules. The service lives only while the turn does, and can
 * only start with the app in front (Android 12+). Notices are for when the
 * app is away; coming back clears them.
 */
fun turnEffects(prev: TurnView, now: TurnView, serviceOn: Boolean): Set<TurnFx> = buildSet {
    if (now.busy && !serviceOn && now.visible) add(TurnFx.START)
    if (now.busy && serviceOn && now.waiting != prev.waiting) add(TurnFx.REFRESH)
    if (!now.busy && serviceOn) add(TurnFx.STOP)
    if (prev.busy && !now.busy && !now.visible) add(TurnFx.DONE)
    if (now.visible && !prev.visible) { add(TurnFx.DONE_GONE); add(TurnFx.ASK_GONE) }
    // a new question, or the app left with one open
    if (now.ask != null && !now.visible && (now.ask != prev.ask || prev.visible)) add(TurnFx.ASK)
    if (now.ask == null && prev.ask != null) add(TurnFx.ASK_GONE)
}
