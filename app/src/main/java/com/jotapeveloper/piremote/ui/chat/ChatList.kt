package com.jotapeveloper.piremote.ui.chat

import com.jotapeveloper.piremote.data.Behaviour
import com.jotapeveloper.piremote.ui.common.edgeFade
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.logic.Row
import com.jotapeveloper.piremote.logic.Ask
import com.jotapeveloper.piremote.protocol.Item
import com.jotapeveloper.piremote.ui.composer.PendRequest
import com.jotapeveloper.piremote.logic.Tool
import com.jotapeveloper.piremote.logic.buildRows
import com.jotapeveloper.piremote.protocol.Conversation
import com.jotapeveloper.piremote.protocol.Kind
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.coroutines.launch

/**
 * The transcript. Reverse layout: the end of the chat is index 0, so a
 * growing reply stays pinned to the bottom with no scroll work, and when
 * reading higher up the list keeps its place by key (no jumps on merge).
 */
@Composable
fun ChatList(conv: Conversation, items: List<Item>, pend: PendRequest, onNothingWaiting: () -> Unit, modifier: Modifier = Modifier) {
    val running = conv.state.running
    val b = LocalBehaviour.current
    // reasoning and suggestions only when wanted (the run label then doesn't count the thinking)
    val shown = remember(items, b.showThinking, b.suggest) {
        items.filter { (b.showThinking || it.kind != Kind.THINKING) && (b.suggest || it.kind != Kind.SUGGEST) }
    }
    val built = remember(shown, running) { buildRows(shown, running) }
    // suggestions going away (a message was sent): they fold up first, and only
    // then does the rest of the change (the user's bubble) come in
    var rows by remember { mutableStateOf(built) }
    var retiring by remember { mutableStateOf<String?>(null) }
    val latest by rememberUpdatedState(built)
    val retireScope = rememberCoroutineScope()
    LaunchedEffect(built) {
        if (retiring != null) return@LaunchedEffect          // the fold in progress takes the latest
        val gone = rows.firstOrNull { o -> o is Row.Single && o.item.kind == Kind.SUGGEST && built.none { it.key == o.key } }
        if (gone == null) { rows = built; return@LaunchedEffect }
        retiring = gone.key
        retireScope.launch { delay(RETIRE_MS.toLong()); retiring = null; rows = latest }
    }
    val reversed = remember(rows) { rows.asReversed() }
    // copy and tokens go once, under the last finished reply, when the turn is over
    val actionsOn = remember(items, running) {
        if (running) null else items.lastOrNull { it.kind == Kind.ASSISTANT && !it.streaming }?.id
    }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val atBottom by remember { derivedStateOf { list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset < 90 } }

    // a new row at the end: if the bottom was in view, follow it
    val endKey = rows.lastOrNull()?.key
    LaunchedEffect(endKey) {
        if (list.firstVisibleItemIndex <= 1) list.requestScrollToItem(0)
    }

    val askDrafts = remember { AskDrafts() }
    // /pend: jump to the waiting approval, the newest one
    LaunchedEffect(pend.tick) {
        if (pend.tick == 0) return@LaunchedEffect
        val i = reversed.indexOfFirst { r -> r is Row.Single && r.item.kind == Kind.ASK && !Ask(r.item).closed }
        if (i < 0) onNothingWaiting() else list.animateScrollToItem(i)
    }

    Box(modifier) {
        CompositionLocalProvider(LocalAskDrafts provides askDrafts) {
        LazyColumn(
            state = list, reverseLayout = true, modifier = Modifier.fillMaxSize().edgeFade(list, 26.dp, reversed = true),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            items(reversed, key = { it.key }, contentType = { it.type() }) { row ->
                Box(Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(bottom = row.gap()).animateItem(
                    fadeInSpec = androidx.compose.animation.core.tween(220), placementSpec = null, fadeOutSpec = null,
                )) {
                    RowView(row, actionsOn, retiring == row.key)
                }
            }
        }
        }
        // back to the end (web: #godown)
        AnimatedVisibility(
            !atBottom && rows.isNotEmpty(), Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
            enter = fadeIn() + scaleIn(initialScale = 0.8f), exit = fadeOut() + scaleOut(targetScale = 0.8f),
        ) {
            val c = Pi.colors
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(c.surface).border(1.dp, c.rule, CircleShape)
                    .pressable(stringResource(R.string.go_down)) { scope.launch { list.animateScrollToItem(0) } },
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_up), stringResource(R.string.go_down), Modifier.size(20.dp).rotate(180f), tint = c.dim)
            }
        }
    }
}

private fun Row.type(): String = when (this) {
    is Row.Run -> "run"
    is Row.TimeSep -> "sep"
    is Row.Single -> item.kind
}

/** Space under each row (web: .turn 20px, .toolgroup 12px, notes 10px). */
private fun Row.gap() = when (this) {
    is Row.Run -> 12.dp
    is Row.TimeSep -> 18.dp
    is Row.Single -> when (item.kind) {
        Kind.NOTE -> 10.dp
        Kind.THINKING -> 11.dp
        else -> 20.dp
    }
}

@Composable
private fun RowView(row: Row, actionsOn: Long?, retiring: Boolean = false) {
    when (row) {
        is Row.TimeSep -> TimeSepRow(row.t)
        is Row.Run -> RunRow(row.steps, row.live)
        is Row.Single -> {
            val it = row.item
            when (it.kind) {
                Kind.USER -> UserBubble(it)
                Kind.ASSISTANT -> AssistantText(it, actions = it.id == actionsOn)
                Kind.THINKING -> ThinkingRow(it, inRun = false)
                Kind.TOOL -> if (Tool(it).name in Tool.BG_ROWS) BackgroundRow(it) else ToolCard(it)
                Kind.NOTE -> NoteRow(it)
                Kind.SUGGEST -> SuggestRows(it, retiring)
                Kind.ASK -> AskCard(it)
                else -> Unit
            }
        }
    }
}
