package com.jotapeveloper.piremote.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jotapeveloper.piremote.AppContainer
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.protocol.Conversation
import com.jotapeveloper.piremote.protocol.link.LinkStatus
import com.jotapeveloper.piremote.ui.theme.MonoData
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.coroutines.delay

/** Web: the cut is only said after this, under the title (LINK_GRACE). */
private const val LINK_GRACE_MS = 1_500L
/** Web: with nothing shown yet, the No link card after this (OFFLINE_AFTER). */
private const val OFFLINE_AFTER_MS = 8_000L

/** What the header says about the link, derived like the web client does. */
sealed interface LinkView {
    data object Fine : LinkView
    /** Chat stays; the line under the title counts the seconds. */
    data class Lagging(val seconds: Long) : LinkView
    /** Nothing to show and it keeps failing: card with retry. */
    data object Lost : LinkView
    data object Refused : LinkView
}

fun linkView(status: LinkStatus, conv: Conversation, now: Long): LinkView = when (status) {
    LinkStatus.Rejected -> LinkView.Refused
    is LinkStatus.Down -> {
        val ms = now - status.sinceMs
        when {
            conv.ready && ms >= LINK_GRACE_MS -> LinkView.Lagging(ms / 1000)
            !conv.ready && status.failures > 0 && ms >= OFFLINE_AFTER_MS -> LinkView.Lost
            else -> LinkView.Fine
        }
    }
    else -> LinkView.Fine
}

/** F1 placeholder: header with session and link state. The chat comes in F2. */
@Composable
fun HomeScreen(app: AppContainer) {
    val c = Pi.colors
    val conv by app.link.conversation.collectAsStateWithLifecycle()
    val status by app.link.status.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) { now = System.currentTimeMillis(); delay(500) }
    }
    val view = linkView(status, conv, now)
    val logOut = {
        app.link.stop()
        app.credentials.clear()
    }

    Column(Modifier.fillMaxSize().background(c.panel)) {
        Header(conv, view, onLogOut = logOut)
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
            AnimatedContent(view is LinkView.Lost || view is LinkView.Refused,
                transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "body") { blocked ->
                when {
                    blocked && view is LinkView.Refused -> Notice(
                        R.string.rejected_title, R.string.rejected_body, R.string.log_out, logOut,
                    )
                    blocked -> Notice(
                        R.string.link_lost_title, R.string.link_lost_body, R.string.retry, app.link::checkAlive,
                    )
                    conv.ready -> Text(
                        stringResource(R.string.home_placeholder, conv.items.size),
                        Modifier.padding(32.dp), color = c.dim, textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun Header(conv: Conversation, view: LinkView, onLogOut: () -> Unit) {
    val c = Pi.colors
    var menu by remember { mutableStateOf(false) }
    val project = conv.cwd.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\')
    val title = when {
        !conv.ready -> stringResource(R.string.app_name)
        conv.cwd.isEmpty() -> stringResource(R.string.app_name)
        else -> conv.state.sessionName ?: stringResource(R.string.untitled)
    }
    Row(
        Modifier.fillMaxWidth().background(c.plate).statusBarsPadding()
            .padding(start = 20.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = if (conv.ready) c.ink else c.dim,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            // the link state replaces the project line, never covers the chat (JP's call on the web)
            val sub = when {
                view is LinkView.Lagging -> stringResource(R.string.link_down, view.seconds)
                !conv.ready -> null
                project.isEmpty() -> stringResource(R.string.no_project)
                else -> project
            }
            if (sub != null) {
                Text(sub, style = MonoData.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                    color = if (view is LinkView.Lagging) c.amber else c.dim, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(painterResource(R.drawable.ic_more_vert), stringResource(R.string.more), tint = c.dim)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.log_out)) },
                    onClick = { menu = false; onLogOut() },
                )
            }
        }
    }
}

@Composable
private fun Notice(title: Int, body: Int, action: Int, onAction: () -> Unit) {
    val c = Pi.colors
    Column(
        Modifier.widthIn(max = 360.dp).padding(24.dp)
            .background(c.surface, RoundedCornerShape(14.dp)).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium, color = c.ink,
            fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(body), style = MaterialTheme.typography.bodyMedium, color = c.dim,
            textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onAction, shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = c.amber, contentColor = c.onAmber),
        ) { Text(stringResource(action), fontWeight = FontWeight.SemiBold) }
    }
}
