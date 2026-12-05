package com.jotapeveloper.piremote

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jotapeveloper.piremote.ui.home.HomeScreen
import com.jotapeveloper.piremote.ui.login.LoginRoot
import com.jotapeveloper.piremote.ui.login.LoginViewModel
import com.jotapeveloper.piremote.ui.theme.PiTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = (application as PiApp).container
        setContent {
            PiTheme {
                // no saved bridge -> login; saving credentials switches to the app
                val creds by app.credentials.current.collectAsStateWithLifecycle()
                AnimatedContent(
                    targetState = creds != null,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "root",
                ) { loggedIn ->
                    if (loggedIn) HomeScreen(app)
                    else LoginRoot(viewModel { LoginViewModel(app) })
                }
            }
        }
    }
}
