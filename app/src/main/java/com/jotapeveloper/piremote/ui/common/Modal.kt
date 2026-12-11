package com.jotapeveloper.piremote.ui.common

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.coroutines.flow.first

private val Glide = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

/**
 * The web's modal: a card on a veil that fades in (.2s) while the card
 * rises from .94 and 14 px down (.26s). Title, a scrolling body, one OK
 * ([onOk] runs only from it; the veil and back just close).
 * Closing plays it backwards, then [onDismiss].
 */
@Composable
fun PiModal(title: String, ok: String, onDismiss: () -> Unit, onOk: (() -> Unit)? = null, body: @Composable ColumnScope.() -> Unit) {
    val c = Pi.colors
    val seen = remember { MutableTransitionState(false).apply { targetState = true } }
    val close = { seen.targetState = false }
    LaunchedEffect(Unit) {
        snapshotFlow { seen.isIdle && !seen.currentState && !seen.targetState }.first { it }
        onDismiss()
    }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // our veil, not the window's: it fades with the card
        val view = LocalView.current
        SideEffect { (view.parent as? DialogWindowProvider)?.window?.setDimAmount(0f) }
        val t = rememberTransition(seen, label = "modal")
        val veil by t.animateFloat({ tween(200) }, label = "veil") { if (it) 1f else 0f }
        val k by t.animateFloat({ tween(260, easing = Glide) }, label = "k") { if (it) 1f else 0f }
        val lift = with(LocalDensity.current) { 14.dp.toPx() }
        val maxH = LocalConfiguration.current.screenHeightDp.dp * 0.82f
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = veil }.background(c.veil)
            .clickable(remember { MutableInteractionSource() }, null, onClick = close).padding(20.dp),
            contentAlignment = Alignment.Center) {
            val shape = RoundedCornerShape(14.dp)
            Column(Modifier.widthIn(max = 470.dp).fillMaxWidth().heightIn(max = maxH)
                .graphicsLayer { val s = 0.94f + 0.06f * k; scaleX = s; scaleY = s; translationY = lift * (1 - k); alpha = veil }
                .clip(shape).background(c.surface).border(1.dp, c.rule, shape)
                .clickable(remember { MutableInteractionSource() }, null) { }
                .padding(vertical = 20.dp)) {
                Text(title, Modifier.padding(start = 20.dp, end = 20.dp, bottom = 13.dp), fontSize = 16.sp, lineHeight = 21.sp,
                    fontWeight = FontWeight.SemiBold, color = c.ink)
                val scroll = rememberScrollState()
                Column(Modifier.weight(1f, fill = false).edgeFade(scroll, 14.dp).verticalScroll(scroll).padding(horizontal = 20.dp), content = body)
                Box(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.amber)
                    .clickable { onOk?.invoke(); close() }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                    Text(ok, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.onAmber)
                }
            }
        }
    }
}
