package com.jotapeveloper.piremote.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.ui.chat.pressable
import com.jotapeveloper.piremote.ui.theme.Pi

/** One line asked in a card (web: openModal with input). Ok only with something written. */
@Composable
fun InputDialog(title: String, placeholder: String, ok: String, initial: String = "", onDismiss: () -> Unit, onOk: (String) -> Unit) {
    val c = Pi.colors
    var text by rememberSaveable { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val go = { if (text.isNotBlank()) { onDismiss(); onOk(text.trim()) } }
    Dialog(onDismiss) {
        val shape = RoundedCornerShape(18.dp)
        Column(
            Modifier.fillMaxWidth().clip(shape).background(c.surface).border(1.dp, c.rule, shape).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = c.ink)
            val fs = RoundedCornerShape(10.dp)
            BasicTextField(
                text, { text = it }, singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = c.ink), cursorBrush = SolidColor(c.amber),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { go() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus).clip(fs).background(c.raise).border(1.dp, c.rule, fs)
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                decorationBox = { inner ->
                    Box { if (text.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = c.faint); inner() }
                },
            )
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Btn(stringResource(R.string.ask_cancel), false, Modifier.weight(1f), onDismiss)
                Btn(ok, true, Modifier.weight(1f).alpha(if (text.isBlank()) 0.4f else 1f)) { go() }
            }
        }
    }
}

@Composable
private fun Btn(text: String, primary: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Pi.colors
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier.clip(shape).background(if (primary) c.amber else c.raise)
            .then(if (primary) Modifier else Modifier.border(1.dp, c.rule, shape))
            .pressable(text, onClick).padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text.replaceFirstChar { it.titlecase() }, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
            color = if (primary) c.onAmber else c.ink)
    }
}
