package com.jotapeveloper.piremote.bg

import com.jotapeveloper.piremote.data.Prefs
import android.content.Context
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.logic.Ask
import com.jotapeveloper.piremote.logic.Paths
import com.jotapeveloper.piremote.logic.TurnFx
import com.jotapeveloper.piremote.logic.TurnView
import com.jotapeveloper.piremote.logic.turnEffects
import com.jotapeveloper.piremote.protocol.Conversation
import com.jotapeveloper.piremote.protocol.Kind
import com.jotapeveloper.piremote.protocol.ServerMessage
import com.jotapeveloper.piremote.protocol.obj
import com.jotapeveloper.piremote.protocol.str
import com.jotapeveloper.piremote.protocol.link.BridgeLink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Follows the turn and the app's visibility and applies the background
 * rules (logic: turnEffects). While the service lives, the link keeps
 * retrying as if the app were in front.
 */
class TurnWatcher(private val ctx: Context, private val link: BridgeLink, scope: CoroutineScope, private val prefs: Prefs) {
    private val visible = MutableStateFlow(true)
    private var serviceOn = false
    private var prev = TurnView()
    private var awake: Boolean? = null

    init {
        Notices.channels(ctx)
        scope.launch(Dispatchers.Main) {
            combine(link.conversation, visible) { c, v -> c to v }.collect { (c, v) -> step(c, v) }
        }
        scope.launch(Dispatchers.Main) { link.events.collect(::schedNote) }
    }

    fun setVisible(v: Boolean) { visible.value = v }

    /** A task's end note with the app away: a notification, as its Notify said (the bridge only sends what it wants told). */
    private fun schedNote(m: ServerMessage) {
        if (m !is ServerMessage.ItemAdded || visible.value || !prefs.behaviour.value.notify) return
        val key = m.item.data.str("key") ?: return
        if (!key.startsWith("sched_") || key == "sched_busy") return
        val a = m.item.data.obj("args") ?: return
        val id = a.str("id") ?: return
        val st = key.removePrefix("sched_")
        var body = ctx.getString(com.jotapeveloper.piremote.ui.settings.statusLabel(st))
        a.str("line")?.takeIf { it.isNotBlank() }?.let { body += " · $it" }
        if (body.length > 220) body = body.take(219).trimEnd() + "…"
        Notices.show(ctx, Notices.schedId(id), Notices.sched(ctx, id, a.str("name") ?: ctx.getString(R.string.app_name), body))
    }

    private fun openAsk(c: Conversation): Ask? =
        c.items.lastOrNull { it.kind == Kind.ASK }?.let(::Ask)?.takeIf { !it.closed }

    private fun slot() = if (serviceOn) Notices.ID_TURN else Notices.ID_ASK

    private fun title(c: Conversation) =
        c.state.sessionName ?: Paths.name(c.cwd).ifEmpty { ctx.getString(R.string.app_name) }

    private fun step(c: Conversation, v: Boolean) {
        if (!c.ready) return
        val ask = openAsk(c)
        val now = TurnView(
            busy = c.state.running || c.state.waiting || ask != null,
            waiting = c.state.waiting || ask != null,
            ask = ask?.rid?.toString(),
            visible = v,
        )
        for (fx in turnEffects(prev, now, serviceOn)) when (fx) {
            TurnFx.START -> serviceOn = TurnService.start(ctx, title(c), now.waiting)
            TurnFx.REFRESH -> Notices.show(ctx, Notices.ID_TURN, Notices.turn(ctx, title(c), now.waiting))
            TurnFx.STOP -> { TurnService.stop(ctx); serviceOn = false }
            // one notice, not two: the question takes the turn's slot while it waits
            // notices off: the turn's own line still says it waits, nothing pops up
            TurnFx.ASK -> if (!prefs.behaviour.value.notify) Unit
                else ask?.let { Notices.show(ctx, slot(), Notices.ask(ctx, it, title(c), ongoing = serviceOn)) }
            TurnFx.ASK_GONE -> {
                Notices.cancel(ctx, Notices.ID_ASK)
                if (serviceOn && now.busy) Notices.show(ctx, Notices.ID_TURN, Notices.turn(ctx, title(c), now.waiting))
            }
            TurnFx.DONE -> if (prefs.behaviour.value.notify) {
                // the start of the last reply: enough to know if it is worth opening
                val last = c.items.lastOrNull { it.kind == Kind.ASSISTANT }?.text.orEmpty().trim()
                Notices.show(ctx, Notices.ID_DONE, Notices.done(ctx, title(c), last.take(400)))
            }
            TurnFx.DONE_GONE -> Notices.cancel(ctx, Notices.ID_DONE)
        }
        prev = now
        val keep = v || serviceOn
        if (keep != awake) { awake = keep; link.setForeground(keep) }
    }
}
