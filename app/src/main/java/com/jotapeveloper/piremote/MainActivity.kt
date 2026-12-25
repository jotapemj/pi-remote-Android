package com.jotapeveloper.piremote

import android.content.Context
import com.jotapeveloper.piremote.data.Lang
import com.jotapeveloper.piremote.ui.chat.LightboxHost
import com.jotapeveloper.piremote.ui.common.LinkGate
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Box
import com.jotapeveloper.piremote.ui.common.Boot
import com.jotapeveloper.piremote.ui.common.BootCurtain
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jotapeveloper.piremote.ui.home.HomeScreen
import com.jotapeveloper.piremote.ui.login.LoginRoot
import com.jotapeveloper.piremote.ui.login.LoginViewModel
import com.jotapeveloper.piremote.ui.theme.PiTheme

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = (application as PiApp).container
        takeSched(intent)
        setContent {
            val look by app.prefs.look.collectAsStateWithLifecycle()
            PiTheme(look.family, look.mode) {
                // no saved bridge -> login; saving credentials switches to the app
                val creds by app.credentials.current.collectAsStateWithLifecycle()
                // no bridge yet: nothing to wait for, the curtain leaves once drawn
                if (creds == null) Boot.ready = true
                Box {
                    AnimatedContent(
                        targetState = creds != null,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "root",
                    ) { loggedIn ->
                        if (loggedIn) LightboxHost { LinkGate { HomeScreen(app) } }
                        else LoginRoot(viewModel { LoginViewModel(app) })
                    }
                    BootCurtain()
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        takeSched(intent)
    }

    /** A task's notification: its sheet opens over the chat. */
    private fun takeSched(i: android.content.Intent?) {
        val id = i?.getStringExtra(com.jotapeveloper.piremote.bg.Notices.EXTRA_SCHED) ?: return
        i.removeExtra(com.jotapeveloper.piremote.bg.Notices.EXTRA_SCHED)
        (application as PiApp).container.openSched.value = id
    }
}
