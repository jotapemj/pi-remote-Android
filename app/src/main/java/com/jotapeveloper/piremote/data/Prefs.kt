package com.jotapeveloper.piremote.data

import android.content.Context
import com.jotapeveloper.piremote.ui.theme.ReadingFont
import com.jotapeveloper.piremote.ui.theme.ThemeFamily
import com.jotapeveloper.piremote.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What this phone prefers (web: the pi.* keys in localStorage). The bridge's own settings live in its state. */
data class Look(
    val family: ThemeFamily = ThemeFamily.PI,
    val mode: ThemeMode = ThemeMode.AUTO,
    val font: ReadingFont = ReadingFont.JAKARTA,
    /** Chat text, 12-20 (web: pi.chatPx, 14), scaled with the rest of the text. */
    val chatSp: Int = 14,
)

/** How generated text appears (web: pi.motion): nothing, a left-to-right fade, or paragraph by paragraph. */
enum class Motion(val label: String) { DEFAULT("Default"), SMOOTH("Smooth"), BLOCK("Block") }

data class Behaviour(
    val showThinking: Boolean = true,
    val suggest: Boolean = false,
    val stopSummary: Boolean = false,
    val aggressiveAbort: Boolean = false,
    val notify: Boolean = true,
    val autoName: Boolean = false,
    val motion: Motion = Motion.SMOOTH,
)

/** Read aloud: on, voice and speed are this phone's; the model is the PC's (web: pi.tts*). */
data class VoicePrefs(
    val on: Boolean = false, val male: Boolean = false, val speed: Float = 1f,
    /** Dictation in the composer; its language detected or the system's (web: pi.stt, pi.sttLang). */
    val stt: Boolean = false, val sttUi: Boolean = false,
)

class Prefs(ctx: Context) {
    private val p = ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    private val _look = MutableStateFlow(Look(
        family = enumOr(p.getString("family", null), ThemeFamily.PI),
        mode = enumOr(p.getString("mode", null), ThemeMode.AUTO),
        font = enumOr(p.getString("font", null), ReadingFont.JAKARTA),
        chatSp = p.getInt("chatPx", 14).coerceIn(SIZES.first(), SIZES.last()),
    ))
    val look: StateFlow<Look> = _look.asStateFlow()

    private val _behaviour = MutableStateFlow(Behaviour(
        showThinking = p.getBoolean("showThinking", true),
        suggest = p.getBoolean("suggest", false),
        stopSummary = p.getBoolean("stopSummary", false),
        aggressiveAbort = p.getBoolean("aggressiveAbort", false),
        notify = p.getBoolean("notify", true),
        autoName = p.getBoolean("autoName", false),
        motion = enumOr(p.getString("motion", null), Motion.SMOOTH),
    ))
    val behaviour: StateFlow<Behaviour> = _behaviour.asStateFlow()

    private val _voice = MutableStateFlow(VoicePrefs(
        on = p.getBoolean("tts", false),
        male = p.getBoolean("ttsMale", false),
        speed = p.getFloat("ttsSpeed", 1f).takeIf { it in com.jotapeveloper.piremote.logic.TTS_SPEEDS } ?: 1f,
        stt = p.getBoolean("stt", false),
        sttUi = p.getBoolean("sttUi", false),
    ))
    val voice: StateFlow<VoicePrefs> = _voice.asStateFlow()

    fun setVoice(v: VoicePrefs) {
        _voice.value = v
        p.edit().putBoolean("tts", v.on).putBoolean("ttsMale", v.male).putFloat("ttsSpeed", v.speed)
            .putBoolean("stt", v.stt).putBoolean("sttUi", v.sttUi).apply()
    }

    fun setLook(l: Look) {
        _look.value = l
        p.edit().putString("family", l.family.name).putString("mode", l.mode.name).putString("font", l.font.name)
            .putInt("chatPx", l.chatSp).apply()
    }

    fun setBehaviour(b: Behaviour) {
        _behaviour.value = b
        p.edit().putBoolean("showThinking", b.showThinking).putBoolean("suggest", b.suggest)
            .putBoolean("stopSummary", b.stopSummary).putBoolean("aggressiveAbort", b.aggressiveAbort)
            .putBoolean("notify", b.notify).putBoolean("autoName", b.autoName)
            .putString("motion", b.motion.name).apply()
    }

    companion object {
        val SIZES = (12..20).toList()

        private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
            enumValues<E>().firstOrNull { it.name == name } ?: default
    }
}
