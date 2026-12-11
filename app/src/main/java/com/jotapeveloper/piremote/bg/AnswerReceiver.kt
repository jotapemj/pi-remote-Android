package com.jotapeveloper.piremote.bg

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import com.jotapeveloper.piremote.PiApp
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.logic.answerMessage
import kotlinx.serialization.json.Json

/** A button (or a written reply) of the question notification: the answer goes over the open link. */
class AnswerReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val rid = intent.getStringExtra(RID)?.let { runCatching { Json.parseToJsonElement(it) }.getOrNull() }
        val choice = intent.getStringExtra(CHOICE)
            ?: RemoteInput.getResultsFromIntent(intent)?.getCharSequence(Notices.REPLY)?.toString()
            ?: return
        val app = (ctx.applicationContext as PiApp).container
        if (!app.link.send(answerMessage(rid, choice))) return     // link gone: the notice stays, tap opens the app
        // a quiet "sent" in the same slot until the bridge's patch closes the question
        val inTurn = TurnService.running
        Notices.show(ctx, if (inTurn) Notices.ID_TURN else Notices.ID_ASK, NotificationCompat.Builder(ctx, Notices.TURN)
            .setSmallIcon(R.drawable.pi_cube_mask)
            .setContentTitle(ctx.getString(R.string.notif_answered))
            .setContentText(choice)
            .setSilent(true)
            .setOngoing(inTurn)
            .apply { if (!inTurn) setTimeoutAfter(4000) }
            .build())
    }

    companion object {
        const val RID = "rid"
        const val CHOICE = "choice"
    }
}
