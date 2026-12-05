package com.jotapeveloper.piremote

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jotapeveloper.piremote.ui.theme.MonoData
import com.jotapeveloper.piremote.ui.theme.Pi
import com.jotapeveloper.piremote.ui.theme.PiTheme
import com.jotapeveloper.piremote.ui.theme.ThemeFamily

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PiTheme {
                FoundationsScreen()
            }
        }
    }
}

/** F0 placeholder: checks theme tokens and fonts on a real device. */
@Composable
fun FoundationsScreen() {
    val c = Pi.colors
    Box(Modifier.fillMaxSize().background(c.panel), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium, color = c.ink)
            Text("v" + BuildConfig.VERSION_NAME, style = MonoData, color = c.amber)
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.foundations_ready), style = MaterialTheme.typography.bodyMedium, color = c.dim)
            Spacer(Modifier.height(24.dp))
            // accent of each family, light and dark
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeFamily.entries.forEach { f ->
                    listOf(f.light, f.dark).forEach { p ->
                        Box(Modifier.size(20.dp).background(p.amber, RoundedCornerShape(6.dp)))
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun FoundationsPreview() {
    PiTheme { FoundationsScreen() }
}
