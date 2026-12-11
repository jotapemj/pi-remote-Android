package com.jotapeveloper.piremote.voice

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.jotapeveloper.piremote.MainActivity
import com.jotapeveloper.piremote.R

/**
 * Lives only while something is read aloud: media3 puts the player in the
 * notifications (and keeps the process up) while it sounds, like any
 * music app. Voice starts it with the session and stops it with the read.
 */
@UnstableApi
class SpeechService : MediaSessionService() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        setMediaNotificationProvider(DefaultMediaNotificationProvider.Builder(this)
            .setChannelName(R.string.tts_reading).build().apply { setSmallIcon(R.drawable.pi_cube_mask) })
        Voice.live?.let { addSession(it) }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = Voice.live

    // swiped from recents while reading: the read ends with the app
    override fun onTaskRemoved(rootIntent: Intent?) { pauseAllPlayersAndStopSelf() }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    companion object {
        @Volatile var instance: SpeechService? = null

        fun open(ctx: android.content.Context): PendingIntent = PendingIntent.getActivity(
            ctx, 1, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
