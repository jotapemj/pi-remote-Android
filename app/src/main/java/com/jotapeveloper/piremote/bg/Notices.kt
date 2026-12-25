package com.jotapeveloper.piremote.bg

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.jotapeveloper.piremote.MainActivity
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.logic.Ask
import com.jotapeveloper.piremote.logic.AskChoice

/**
 * The app's notifications: the ongoing one of a turn (the foreground
 * service's), a question waiting for an answer, and a finished turn.
 */
object Notices {
    const val TURN = "turn_min"
    const val ASK = "ask"
    const val DONE = "done"

    const val ID_TURN = 1
    const val ID_ASK = 2
    const val ID_DONE = 3

    /** RemoteInput key of a written answer. */
    const val REPLY = "reply"

    fun channels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.deleteNotificationChannel("turn")      // was LOW: the icon stayed in the status bar
        nm.createNotificationChannels(listOf(
            // minimal: the service needs it, but JP only wants to hear of a reply or a question.
            // No status bar icon, folded at the bottom of the shade
            NotificationChannel(TURN, ctx.getString(R.string.notif_channel_turn), NotificationManager.IMPORTANCE_MIN).apply {
                setShowBadge(false)
            },
            // pops up: a turn is stuck until someone answers
            NotificationChannel(ASK, ctx.getString(R.string.notif_channel_ask), NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(DONE, ctx.getString(R.string.notif_channel_done), NotificationManager.IMPORTANCE_DEFAULT),
        ))
    }

    fun allowed(ctx: Context): Boolean = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun open(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun turn(ctx: Context, title: String, waiting: Boolean): Notification =
        NotificationCompat.Builder(ctx, TURN)
            .setSmallIcon(R.drawable.pi_cube_mask)
            .setContentTitle(title)
            .setContentText(ctx.getString(if (waiting) R.string.notif_waiting else R.string.notif_working))
            .setContentIntent(open(ctx))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .build()

    private fun answer(ctx: Context, a: Ask, choice: String, code: Int): PendingIntent = PendingIntent.getBroadcast(
        ctx, code,
        Intent(ctx, AnswerReceiver::class.java).putExtra(AnswerReceiver.RID, a.rid.toString()).putExtra(AnswerReceiver.CHOICE, choice),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /**
     * The question with its real options: yes/no for a confirm, the choices
     * of a select (three fit), a written reply for input. The quiz and the
     * editor need the screen: tapping opens the app.
     */
    fun ask(ctx: Context, a: Ask, project: String, ongoing: Boolean): Notification {
        val b = NotificationCompat.Builder(ctx, ASK)
            .setSmallIcon(R.drawable.pi_cube_mask)
            .setContentTitle(a.head.ifEmpty { ctx.getString(R.string.notif_waiting) })
            .setContentText(project)
            .setStyle(NotificationCompat.BigTextStyle().bigText(listOfNotNull(a.meta.ifEmpty { null }, a.body, project).joinToString("\n")))
            .setContentIntent(open(ctx))
            // in the service's slot it can't be swiped away: the turn is stuck on it
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        var code = 100
        when {
            a.quiz != null -> Unit
            a.method == "confirm" -> {
                b.addAction(0, ctx.getString(R.string.ask_yes), answer(ctx, a, AskChoice.YES, code++))
                b.addAction(0, ctx.getString(R.string.ask_no), answer(ctx, a, AskChoice.NO, code++))
            }
            a.method == "select" -> {
                val opts = a.options
                // more than three don't fit: two and "open"
                val shown = if (opts.size <= 3) opts else opts.take(2)
                for (o in shown) b.addAction(0, o, answer(ctx, a, o, code++))
                if (opts.size > 3) b.addAction(0, ctx.getString(R.string.notif_open), open(ctx))
            }
            a.method == "input" -> {
                val input = RemoteInput.Builder(REPLY).setLabel(a.head).build()
                val pi = PendingIntent.getBroadcast(
                    ctx, code, Intent(ctx, AnswerReceiver::class.java).putExtra(AnswerReceiver.RID, a.rid.toString()),
                    PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,   // RemoteInput fills it in
                )
                b.addAction(NotificationCompat.Action.Builder(0, ctx.getString(R.string.notif_reply), pi).addRemoteInput(input).build())
            }
        }
        return b.build()
    }

    fun done(ctx: Context, title: String, text: String): Notification =
        NotificationCompat.Builder(ctx, DONE)
            .setSmallIcon(R.drawable.pi_cube_mask)
            .setContentTitle(title)
            .setContentText(text.ifEmpty { ctx.getString(R.string.notif_done) })
            .setStyle(NotificationCompat.BigTextStyle().bigText(text.ifEmpty { ctx.getString(R.string.notif_done) }))
            .setContentIntent(open(ctx))
            .setAutoCancel(true)
            .build()

    /** Intent extra: the task its notification opens. */
    const val EXTRA_SCHED = "sched"

    /** A scheduled task ended with the app away: tapping opens the task (web: notifySched). */
    fun sched(ctx: Context, id: String, name: String, text: String): Notification =
        NotificationCompat.Builder(ctx, DONE)
            .setSmallIcon(R.drawable.pi_cube_mask)
            .setContentTitle(name)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(PendingIntent.getActivity(
                ctx, id.hashCode(), Intent(ctx, MainActivity::class.java).putExtra(EXTRA_SCHED, id)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ))
            .setAutoCancel(true)
            .build()

    /** One notification per task, so a second run replaces the first. */
    fun schedId(id: String) = 1000 + (id.hashCode() and 0xFFFF)

    @Suppress("MissingPermission")          // checked by allowed()
    fun show(ctx: Context, id: Int, n: Notification) {
        if (allowed(ctx)) NotificationManagerCompat.from(ctx).notify(id, n)
    }

    fun cancel(ctx: Context, id: Int) = NotificationManagerCompat.from(ctx).cancel(id)
}
