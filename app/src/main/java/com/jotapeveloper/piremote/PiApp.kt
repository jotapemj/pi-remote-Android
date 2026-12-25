package com.jotapeveloper.piremote

import com.jotapeveloper.piremote.data.Prefs
import com.jotapeveloper.piremote.bg.TurnWatcher
import android.app.Application
import android.os.Build
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.jotapeveloper.piremote.data.CredentialStore
import com.jotapeveloper.piremote.protocol.link.BridgeLink
import com.jotapeveloper.piremote.protocol.link.PairingClient
import com.jotapeveloper.piremote.protocol.link.bridgeHttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Manual DI: one of each, for the whole process. */
class AppContainer(app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // "Android" in it is what the PC shows in the approval dialog
    private val userAgent =
        "pi remote Android/${BuildConfig.VERSION_NAME} (${Build.MANUFACTURER} ${Build.MODEL})"

    val http = bridgeHttpClient(userAgent)
    val credentials = CredentialStore(app)
    val prefs = Prefs(app)
    val link = BridgeLink(http, scope)
    val pairing = PairingClient(http)
    val turns = TurnWatcher(app, link, scope, prefs)
    /** A task to show, from its notification (MainActivity); the screen takes it and clears it. */
    val openSched = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    val voice = com.jotapeveloper.piremote.voice.Voice(app, http, prefs, credentials.current, scope)
    val dictation = com.jotapeveloper.piremote.voice.Dictation(http, credentials.current, scope)
}

class PiApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // images ride the bridge's own client (same user agent and timeouts)
        SingletonImageLoader.setSafe { ctx ->
            ImageLoader.Builder(ctx)
                .components { add(OkHttpNetworkFetcherFactory(callFactory = { container.http })) }
                .crossfade(180)
                .build()
        }
        container.credentials.current.value?.let { container.link.start(it.address, it.token) }

        // back in front: check the socket at once (it may have died silently)
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                container.turns.setVisible(true)
                container.link.checkAlive()
            }

            override fun onStop(owner: LifecycleOwner) {
                // the turn's service may keep the link going
                container.turns.setVisible(false)
            }
        })
    }
}
