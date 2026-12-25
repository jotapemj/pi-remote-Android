package com.jotapeveloper.piremote.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jotapeveloper.piremote.R
import com.jotapeveloper.piremote.protocol.arr
import com.jotapeveloper.piremote.protocol.bool
import com.jotapeveloper.piremote.protocol.long
import com.jotapeveloper.piremote.protocol.obj
import com.jotapeveloper.piremote.protocol.str
import com.jotapeveloper.piremote.ui.composer.Confirm
import com.jotapeveloper.piremote.ui.theme.Pi
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** faster-whisper sizes by name (web: STT_NAMES). */
private val STT_NAMES = mapOf("tiny" to "Tiny", "base" to "Base", "small" to "Small", "medium" to "Medium", "turbo" to "Large v3 Turbo")

private fun modelLabel(m: String?) = STT_NAMES[m] ?: m.orEmpty()

private fun JsonObject.models(): Map<String, Long> =
    obj("models")?.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.content?.toDoubleOrNull()?.let { k to it.toLong() } }?.toMap().orEmpty()

private fun JsonObject.downloaded(): List<String> = arr("downloaded")?.mapNotNull { (it as? JsonPrimitive)?.content }.orEmpty()

/** Download what the local engine lacks: package, CUDA with an NVIDIA card, model (web: sttAskInstall). */
private fun SettingsAccess.sttAskInstall(model: String?) {
    val s = state.stt ?: return
    val m = if (model == null || model == "auto") s.str("resolved") else model
    val mb = s.models()[m] ?: 0
    val body = strings(R.string.stt_dl_b).format(modelLabel(m), mb) +
        (if (s.str("gpu") != null) " " + strings(R.string.stt_dl_cuda) else "")
    confirm(Confirm(strings(R.string.stt_dl_t), body, strings(R.string.vo_download), onOk = { dictation?.askInstall(send) }))
}

/** The dictation block under read aloud (web: paintSttVoice). On and language are this phone's; engine and model the PC's. */
@Composable
internal fun DictationSection(a: SettingsAccess, go: (Page) -> Unit) {
    val c = Pi.colors
    val v by a.prefs.voice.collectAsStateLocal()
    val want by (a.dictation?.want ?: kotlinx.coroutines.flow.MutableStateFlow(false)).collectAsStateLocal()
    val s = a.state.stt ?: return               // a bridge before 0.147: nothing to show
    val busy = a.state.sttBusy
    val local = s.str("engine") != "remote"
    Head(stringResource(R.string.stt_dictation))
    SwitchCard(stringResource(R.string.stt_on), v.stt || want || busy) { on ->
        val cur = a.prefs.voice.value
        when {
            busy -> Unit
            !on -> { a.prefs.setVoice(cur.copy(stt = false)); a.dictation?.stop(false) }
            local && !s.bool("ready") -> a.sttAskInstall(s.str("model"))
            else -> {
                a.prefs.setVoice(cur.copy(stt = true))
                if (!local && s.str("url").isNullOrEmpty()) go(Page.STT_SERVER)
            }
        }
    }
    if (busy) {
        val done = s.long("done") ?: 0
        val total = s.long("total") ?: 0
        androidx.compose.material3.LinearProgressIndicator(
            progress = { if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 8.dp).height(3.dp).clip(RoundedCornerShape(2.dp)),
            color = c.amber, trackColor = c.rule, drawStopIndicator = {})
    }
    PickRow(null, stringResource(R.string.stt_where), value = stringResource(if (local) R.string.stt_local else R.string.stt_remote),
        chevron = true) { go(Page.STT_WHERE) }
    if (local) {
        val m = s.str("model")
        val label = if (m == null || m == "auto") stringResource(R.string.stt_auto) + " · " + modelLabel(s.str("resolved")) else modelLabel(m)
        PickRow(null, stringResource(R.string.stt_model), value = label, chevron = true) { go(Page.STT_MODEL) }
    } else {
        val url = s.str("url").orEmpty()
        val host = runCatching { java.net.URI(url).let { u -> u.host?.let { h -> if (u.port > 0) "$h:${u.port}" else h } } }.getOrNull() ?: url
        PickRow(null, stringResource(R.string.stt_server), value = host.ifEmpty { stringResource(R.string.stt_no_server) }, chevron = true) {
            go(Page.STT_SERVER)
        }
    }
    PickRow(null, stringResource(R.string.stt_lang), value = stringResource(if (v.sttUi) R.string.stt_lang_ui else R.string.stt_lang_auto),
        chevron = true) { go(Page.STT_LANG) }
}

@Composable
internal fun SttWherePage(a: SettingsAccess, go: (Page) -> Unit) {
    val s = a.state.stt ?: return
    val cur = s.str("engine") ?: "local"
    listOf("local" to R.string.stt_local, "remote" to R.string.stt_remote).forEach { (e, label) ->
        ChoiceRow(stringResource(label), cur == e) {
            if (cur == e) return@ChoiceRow
            a.send(msg("stt_set", "engine" to e))
            if (e == "remote" && s.str("url").isNullOrEmpty()) go(Page.STT_SERVER)
            else if (e == "local" && a.prefs.voice.value.stt && !s.bool("ready")) a.sttAskInstall(s.str("model"))
        }
    }
}

@Composable
internal fun SttModelPage(a: SettingsAccess) {
    val s = a.state.stt ?: return
    val have = s.downloaded()
    val cur = s.str("model") ?: "auto"
    val pick: (String) -> Unit = { m ->
        a.send(msg("stt_set", "model" to m))
        val target = if (m == "auto") s.str("resolved") else m
        if (a.prefs.voice.value.stt && target !in have) a.sttAskInstall(m)
    }
    val gpu = s.str("gpu")
    ModelRow(stringResource(R.string.stt_auto) + " · " + modelLabel(s.str("resolved")), if (gpu != null) "GPU · $gpu" else "CPU", cur == "auto") { pick("auto") }
    val disk = stringResource(R.string.stt_on_disk)
    s.models().forEach { (m, mb) ->
        ModelRow(modelLabel(m), "$mb MB" + if (m in have) " · $disk" else "", cur == m) { pick(m) }
    }
}

/** A choice with a small line under it (web: ttsRow + mqSpan small). */
@Composable
private fun ModelRow(label: String, hint: String, on: Boolean, onClick: () -> Unit) {
    Column {
        ChoiceRow(label, on) { if (!on) onClick() }
        Text(hint, Modifier.padding(start = 42.dp, bottom = 6.dp).offset(y = (-10).dp), fontSize = 12.sp, color = Pi.colors.faint)
    }
}

@Composable
internal fun SttLangPage(a: SettingsAccess) {
    val v by a.prefs.voice.collectAsStateLocal()
    ChoiceRow(stringResource(R.string.stt_lang_auto), !v.sttUi) { a.prefs.setVoice(v.copy(sttUi = false)) }
    ChoiceRow(stringResource(R.string.stt_lang_ui), v.sttUi) { a.prefs.setVoice(v.copy(sttUi = true)) }
}

/** Own server: URL, model and key; the key never comes back, only that there is one (web: sttServer). */
@Composable
internal fun SttServerPage(a: SettingsAccess, back: () -> Unit) {
    val s = a.state.stt ?: return
    var url by remember { mutableStateOf(s.str("url").orEmpty()) }
    var model by remember { mutableStateOf(s.str("rmodel").orEmpty()) }
    var key by remember { mutableStateOf("") }
    val dirty = url.trim() != s.str("url").orEmpty() || model.trim() != s.str("rmodel").orEmpty() || key.isNotBlank()
    Ok(if (!dirty) null else ({
        a.send(msg("stt_set", "url" to url.trim(), "rmodel" to model.trim(), "key" to key.trim()))
        back()
    }))
    ServerField(stringResource(R.string.stt_url), url, "http://host:8000/v1", KeyboardType.Uri) { url = it }
    ServerField(stringResource(R.string.stt_rmodel), model, "whisper-1") { model = it }
    ServerField(stringResource(R.string.stt_key), key, if (s.bool("hasKey")) stringResource(R.string.stt_key_saved) else "",
        KeyboardType.Password, secret = true) { key = it }
}

/** A field whose example shows only with the focus (web: .mfield.phx). */
@Composable
private fun ServerField(label: String, value: String, example: String, type: KeyboardType = KeyboardType.Text, secret: Boolean = false,
                        onChange: (String) -> Unit) {
    val c = Pi.colors
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth().padding(vertical = 5.dp), label = { Text(label) }, singleLine = true,
        placeholder = if (example.isEmpty()) null else ({ Text(example, color = c.faint) }),
        visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = type, autoCorrectEnabled = false),
        textStyle = androidx.compose.material3.LocalTextStyle.current.copy(fontSize = 14.sp, color = c.ink),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.amber, unfocusedBorderColor = c.rule, focusedLabelColor = c.amber,
            unfocusedLabelColor = c.dim, cursorColor = c.amber, focusedContainerColor = c.panel, unfocusedContainerColor = c.panel))
}
