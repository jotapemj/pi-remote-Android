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
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.height
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout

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
    val flight = LocalFlight.current
    val density = LocalDensity.current
    val bubbleGuess = with(density) { 48.dp.roundToPx() }
    // a pinned message sits below the top edge fade (26 dp, 16 of them padding),
    // not under it: the fade would dim it as the flight hands over
    val topGap = with(density) { 10.dp.roundToPx() }
    val marginPx = with(density) { MARGIN.roundToPx() }
    val scope = rememberCoroutineScope()
    val atBottom by remember { derivedStateOf { list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset < 90 } }


    // a message just sent goes to the top of the screen, with room for the reply
    // below (as Claude's app): an empty space at the end of the chat, the screen
    // minus what the message and its reply take. It shrinks as the reply grows,
    // so the end of the chat is "the message at the top" until the reply fills it.
    val lastUser = remember(rows) { rows.lastOrNull { it is Row.Single && it.item.kind == Kind.USER }?.key }
    // the first message of a chat: the greeting gave way to this list mid-flight,
    // so the send happened before it existed. Pin it as if sent here
    val bornFlying = remember { flight.text != null }
    var pinned by remember { mutableStateOf<String?>(if (bornFlying) PRE else null) }
    var dragged by remember { mutableStateOf(false) }

    // a new row at the end: if the bottom was in view, follow it
    val endKey = rows.lastOrNull()?.key
    LaunchedEffect(endKey) {
        if (list.firstVisibleItemIndex <= 1) list.requestScrollToItem(0)
    }
    var seenUser by remember { mutableStateOf(if (bornFlying) null else lastUser) }
    LaunchedEffect(lastUser) {
        // sent here: a new user row at the end while the one before is still there
        // (a session switch replaces it)
        val sent = lastUser != null && lastUser != seenUser && rows.takeLast(2).any { it.key == lastUser } &&
            (seenUser == null || rows.any { it.key == seenUser })
        seenUser = lastUser
        if (!sent) return@LaunchedEffect
        pinned = lastUser; dragged = false
        // a quick scroll to the end, not a ride through the whole history
        if (list.firstVisibleItemIndex > 3) list.scrollToItem(3)
        list.animateScrollToItem(0)
    }
    // sent from the box: the room opens to the whole screen right away, before the
    // bridge echoes the message. The old chat slides up and out while the keyboard
    // goes down (no dip showing older messages); the echo then lands at the top
    var seenSends by remember { mutableLongStateOf(flight.sends) }
    LaunchedEffect(flight.sends) {
        if (flight.sends == seenSends) return@LaunchedEffect
        seenSends = flight.sends
        pinned = PRE; dragged = false
        if (list.firstVisibleItemIndex > 3) list.scrollToItem(3)
        launch { list.animateScrollToItem(0) }
        // no echo (a queued follow-up, a drop): the room goes
        delay(3000)
        if (pinned == PRE) pinned = null
    }
    // scrolled away by hand: the room goes once it is out of view, so coming back
    // down ends at the last line, not at an empty screen
    LaunchedEffect(list) {
        list.interactionSource.interactions.collect { if (it is androidx.compose.foundation.interaction.DragInteraction.Start) dragged = true }
    }
    LaunchedEffect(dragged) {
        if (!dragged) return@LaunchedEffect
        snapshotFlow { list.layoutInfo.visibleItemsInfo.none { it.key == ROOM } }.first { it }
        pinned = null; dragged = false
    }
    val room by remember {
        derivedStateOf {
            val key = pinned ?: return@derivedStateOf 0
            val info = list.layoutInfo
            val avail = info.viewportSize.height - info.beforeContentPadding - info.afterContentPadding - topGap
            // before the echo: the whole screen but the bubble's height, so it lands in view
            if (key == PRE) return@derivedStateOf (avail - flight.height.toInt().takeIf { it > 0 }.let { it ?: bubbleGuess }).coerceAtLeast(0)
            // the message and everything after it; one out of view = they fill the screen
            var used = 0
            var found = false
            for (v in info.visibleItemsInfo) {
                if (v.key == ROOM) continue
                used += v.size
                if (v.key == key) { found = true; break }
            }
            when {
                found -> (avail - used).coerceAtLeast(0)
                // not laid out yet, the room still on screen: hold it (-1)
                info.visibleItemsInfo.any { it.key == ROOM } && info.visibleItemsInfo.size <= 1 -> -1
                else -> 0
            }
        }
    }
    // the room, stepped by hand each frame. Opening glides the message up (a quick
    // ease, τ 70 ms); closing follows the reply at once. While a send is pinned, the
    // screen growing as the keyboard goes down goes to the room in that same frame:
    // the keyboard never moves the chat
    var roomPx by remember { mutableFloatStateOf(0f) }
    val avail by remember { derivedStateOf {
        list.layoutInfo.let { it.viewportSize.height - it.beforeContentPadding - it.afterContentPadding }
    } }
    LaunchedEffect(list) {
        var lastAvail = -1
        var born = bornFlying
        var lastT = 0L
        while (true) {
            val t = withFrameNanos { it }
            val a = avail
            val grow = if (pinned != null && lastAvail in 1 until a) a - lastAvail else 0
            lastAvail = a
            val r = room
            val dt = if (lastT == 0L) 0.016f else ((t - lastT) / 1e9f).coerceIn(0f, 0.05f)
            lastT = t
            // born pinned: the room is there in the first frame, no glide from the bottom
            if (born && a > 0 && r >= 0) { born = false; if (pinned != null) roomPx = r.toFloat() }
            if (r >= 0) {
                var cur = roomPx + grow
                cur = if (r <= cur) r.toFloat() else cur + (r - cur) * (1f - kotlin.math.exp(-dt / 0.07f))
                if (r - cur < 0.5f) cur = r.toFloat()
                roomPx = cur
            } else if (grow > 0) roomPx += grow
            // settled: sleep until the goal or the screen changes
            if (r < 0 || roomPx == r.toFloat()) {
                snapshotFlow { room to avail }.first { (nr, na) -> nr != r || na != a }
                lastT = 0L
            }
        }
    }

    // how far the pinned message sits above the top for a stale room (see the list)
    fun overflow(): Int {
        val key = pinned ?: return 0
        if (key == PRE) return 0
        val info = list.layoutInfo
        val vis = info.visibleItemsInfo
        if (vis.firstOrNull()?.key != ROOM) return 0
        val avail = info.viewportSize.height - info.beforeContentPadding - info.afterContentPadding - topGap
        var used = -list.firstVisibleItemScrollOffset
        var roomSize = 0
        for (v in vis) {
            used += v.size
            if (v.key == ROOM) roomSize = v.size
            // only the room's lag; once the reply fills the screen the chat follows its end
            if (v.key == key) return (used - avail).coerceIn(0, (roomSize - 1).coerceAtLeast(0))
        }
        return 0
    }

    val askDrafts = remember { AskDrafts() }
    // /pend: jump to the waiting approval, the newest one
    LaunchedEffect(pend.tick) {
        if (pend.tick == 0) return@LaunchedEffect
        val i = reversed.indexOfFirst { r -> r is Row.Single && r.item.kind == Kind.ASK && !Ask(r.item).closed }
        if (i < 0) onNothingWaiting() else list.animateScrollToItem(i + 1)     // + the room at the end
    }

    Box(modifier) {
        CompositionLocalProvider(LocalAskDrafts provides askDrafts) {
        LazyColumn(
            state = list, reverseLayout = true, modifier = Modifier.fillMaxSize()
                .onGloballyPositioned {
                    // where a sent message lands: inside the list's padding, below the fade
                    val r = it.boundsInRoot(); val pad = with(density) { 18.dp.toPx() }; val top = with(density) { 26.dp.toPx() }
                    flight.chat = androidx.compose.ui.geometry.Rect(r.left + pad, r.top + top, r.right - pad, r.bottom)
                }
                .clipToBounds()
                .edgeFade(list, 26.dp, reversed = true)
                // the room is sized from the last frame: when the reply grows a line it
                // overflows for one frame and the chat would hop up and back. The list is
                // laid out taller, with a hidden margin on top, and placed right after it
                // measures: the overflow is pushed back down into the empty room, and the
                // margin keeps what was pushed up from being cut by the list's own clip
                .layout { m, c ->
                    val extra = marginPx
                    val p = m.measure(c.copy(minHeight = c.minHeight + extra, maxHeight = c.maxHeight + extra))
                    layout(p.width, p.height - extra) { p.place(0, -extra + overflow().coerceAtMost(extra)) }
                },
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp + MARGIN, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = ROOM, contentType = ROOM) {
                // never 0 px: an empty item is not the list's anchor, and growing it would not push the chat up
                Box(Modifier.height(with(LocalDensity.current) { roomPx.coerceAtLeast(1f).toDp() }))
            }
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

/** The empty space under a message just sent. */
private const val ROOM = "room"
/** Pinned before the echo: the room takes the whole screen. */
private const val PRE = "room:pre"
/** Hidden list margin above the top edge (see the list). */
private val MARGIN = 160.dp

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
