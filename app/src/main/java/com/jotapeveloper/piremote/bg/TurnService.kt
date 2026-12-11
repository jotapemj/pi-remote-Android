package com.jotapeveloper.piremote.bg

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Keeps the process (and so the link) alive while pi works or waits for an
 * answer. Nothing else: it stops when the turn settles, so there is no
 * permanent connection and no lasting icon. Type remoteMessaging: the app
 * carries a text conversation with another machine.
 */
class TurnService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() { super.onCreate(); running = true }

    override fun onDestroy() { running = false; super.onDestroy() }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val title = intent?.getStringExtra(TITLE).orEmpty()
        val waiting = intent?.getBooleanExtra(WAITING, false) == true
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING else 0
        runCatching { ServiceCompat.startForeground(this, Notices.ID_TURN, Notices.turn(this, title, waiting), type) }
            .onFailure { stopSelf() }
        // killed by the system: the turn is somebody else's problem now
        return START_NOT_STICKY
    }

    companion object {
        /** Its notification slot is in use: the question takes it instead of a second one. */
        @Volatile var running = false
            private set

        private const val TITLE = "title"
        private const val WAITING = "waiting"

        /** Start or refresh. Only works with the app in front (Android 12+ rule); false otherwise. */
        fun start(ctx: Context, title: String, waiting: Boolean): Boolean = runCatching {
            ContextCompat.startForegroundService(ctx, Intent(ctx, TurnService::class.java).putExtra(TITLE, title).putExtra(WAITING, waiting))
        }.isSuccess

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, TurnService::class.java))
        }
    }
}
