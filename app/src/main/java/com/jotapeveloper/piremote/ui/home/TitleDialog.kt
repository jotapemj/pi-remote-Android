package com.jotapeveloper.piremote.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.ui.common.PiModal
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.coroutines.delay

/**
 * Long press on the header title: set the session's name. Saving an
 * unchanged or blank name sends nothing.
 */
@Composable
fun TitleDialog(current: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    val c = Pi.colors
    var v by remember { mutableStateOf(TextFieldValue(current, TextRange(0, current.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(200); runCatching { focus.requestFocus() } }
    val save = { val t = v.text.trim(); if (t.isNotEmpty() && t != current) onSave(t) }
    PiModal(stringResource(R.string.title_set), stringResource(R.string.title_save), onDismiss, onOk = save) {
        val shape = RoundedCornerShape(12.dp)
        BasicTextField(v, { v = it }, singleLine = true, cursorBrush = SolidColor(c.amber),
            textStyle = LocalTextStyle.current.copy(fontSize = 14.sp, color = c.fieldInk),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save(); onDismiss() }),
            modifier = Modifier.fillMaxWidth().focusRequester(focus).clip(shape).background(c.panel)
                .border(1.dp, c.rule, shape).padding(horizontal = 14.dp, vertical = 12.dp))
    }
}
