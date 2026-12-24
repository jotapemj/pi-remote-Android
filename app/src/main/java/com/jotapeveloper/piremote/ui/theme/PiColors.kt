package com.jotapeveloper.piremote.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Design tokens, one-to-one with the web client's CSS variables
 * (static/index.html :root blocks). Keep names aligned to port features 1:1.
 */
@Immutable
data class PiColors(
    val isDark: Boolean,
    val panel: Color,      // app background
    val surface: Color,    // cards
    val raise: Color,      // raised controls, user bubble
    val rule: Color,       // hairlines
    val ink: Color,        // body text
    val dim: Color,        // secondary text
    val faint: Color,      // tertiary text
    val amber: Color,      // accent (VFD readout)
    val mint: Color,       // allowed / ok
    val coral: Color,      // denied / error
    val onAmber: Color,    // ink over an amber fill
    val plate: Color,      // toolbar
    val askA: Color,       // approval card gradient start
    val askB: Color,       // approval card gradient end
    val lit: Color,        // inline code
    val veil: Color,       // scrim behind sheets
    val mintWash: Color,
    val coralWash: Color,
    val add: Color,        // diff +
    val del: Color,        // diff -
    val head: Color,       // folding box header
    val headInk: Color,
    val box: Color,        // folding box body, code blocks
    val boxInk: Color,
    val fieldInk: Color,   // typed text
    val youInk: Color,     // user bubble text
    val you: Color = raise,     // user bubble fill
    val youRule: Color = rule,  // user bubble border
)

private fun c(hex: Long) = Color(hex)

// --- pi remote (lab instrument: graphite + VFD amber)

val PiDark = PiColors(
    isDark = true,
    panel = c(0xFF12151A), surface = c(0xFF191E25), raise = c(0xFF212832), rule = c(0xFF2B333E),
    ink = c(0xFFDDE2E8), dim = c(0xFF8B95A2), faint = c(0xFF7D8794),
    amber = c(0xFFF2A63B), mint = c(0xFF4FB894), coral = c(0xFFE2574C), onAmber = c(0xFF12151A),
    plate = c(0xFF151A21), askA = c(0xFF1E1C16), askB = c(0xFF191E25), lit = c(0xFFE8C98A),
    veil = c(0x99000000), mintWash = c(0x1A00F100), coralWash = c(0x1AC22F36),
    add = c(0xFF00F100), del = c(0xFFE0454C),
    head = c(0xFF191E25), headInk = c(0xFF8B95A2), box = c(0xFF191E25), boxInk = c(0xFF8B95A2),
    fieldInk = c(0xFFDDE2E8), youInk = c(0xFFDDE2E8),
)

val PiLight = PiColors(
    isDark = false,
    panel = c(0xFFECEEF2), surface = c(0xFFFFFFFF), raise = c(0xFFE4E8EE), rule = c(0xFFCFD5DE),
    ink = c(0xFF151920), dim = c(0xFF59636F), faint = c(0xFF6F7987),
    amber = c(0xFF8F5405), mint = c(0xFF0D7355), coral = c(0xFFB8342A), onAmber = c(0xFFFFF8EC),
    plate = c(0xFFF3F5F9), askA = c(0xFFFDF5E6), askB = c(0xFFFFFFFF), lit = c(0xFF8A5A10),
    veil = c(0x991B2028), mintWash = c(0x1F00F100), coralWash = c(0x1FC22F36),
    add = c(0xFF008F00), del = c(0xFFC22F36),
    head = c(0xFFFFFFFF), headInk = c(0xFF59636F), box = c(0xFFFFFFFF), boxInk = c(0xFF59636F),
    fieldInk = c(0xFF151920), youInk = c(0xFF151920),
)

// --- Klaude

val KlaudeDark = PiColors(
    isDark = true,
    panel = c(0xFF151515), surface = c(0xFF1B1B1B), raise = c(0xFF262625), rule = c(0xFF353535),
    ink = c(0xFFE6E6E4), dim = c(0xFFA2A298), faint = c(0xFF7C7C75),
    amber = c(0xFFDA7757), mint = c(0xFF5FAE86), coral = c(0xFFC22F36), onAmber = c(0xFFFFFFFF),
    plate = c(0xFF151515), askA = c(0xFF231C18), askB = c(0xFF1B1B1B), lit = c(0xFF689BD4),
    veil = c(0x99000000), mintWash = c(0x1A00F100), coralWash = c(0x1AC22F36),
    add = c(0xFF00F100), del = c(0xFFC22F36),
    head = c(0xFF0D0D0D), headInk = c(0xFFA2A298), box = c(0xFF111111), boxInk = c(0xFF878D93),
    fieldInk = c(0xFFE6E6E4), youInk = c(0xFFD6D6DC),
    // the user bubble of Claude's app, measured from a screen recording: navy, no border
    you = c(0xFF1B2D41), youRule = c(0x00000000),
)

val KlaudeLight = PiColors(
    isDark = false,
    panel = c(0xFFFCFCFB), surface = c(0xFFFBFBF9), raise = c(0xFFF0EFEA), rule = c(0xFFD8D8D7),
    ink = c(0xFF0B0B0B), dim = c(0xFF6D6D64), faint = c(0xFF8B8B80),
    amber = c(0xFFD06D4B), mint = c(0xFF2A7D5A), coral = c(0xFFC0342A), onAmber = c(0xFFFFFFFF),
    plate = c(0xFFF6F6F3), askA = c(0xFFFDF2EC), askB = c(0xFFFBFBF9), lit = c(0xFF2F6AB5),
    veil = c(0x99262624), mintWash = c(0x1A00F100), coralWash = c(0x1AC22F36),
    add = c(0xFF00D100), del = c(0xFFEA6257),  // over the dark code box, not paper
    head = c(0xFF232833), headInk = c(0xFFB6BCC6), box = c(0xFF2B303B), boxInk = c(0xFFCBD1DA),
    fieldInk = c(0xFF0B0B0B), youInk = c(0xFF0B0B0B),
    you = c(0xFFE9F1FC), youRule = c(0x00000000),
)

// --- Jipiti

val JipitiDark = PiColors(
    isDark = true,
    panel = c(0xFF000000), surface = c(0xFF212121), raise = c(0xFF173E76), rule = c(0xFF333333),
    ink = c(0xFFFFFFFF), dim = c(0xFFA8A8A8), faint = c(0xFF8D8D8D),
    amber = c(0xFF2C67C5), mint = c(0xFF4FB894), coral = c(0xFFE2574C), onAmber = c(0xFFFFFFFF),
    plate = c(0xFF212121), askA = c(0xFF14243F), askB = c(0xFF212121), lit = c(0xFFB8D2F2),
    veil = c(0x99000000), mintWash = c(0x1A00F100), coralWash = c(0x1AC22F36),
    add = c(0xFF00F100), del = c(0xFFE0454C),
    head = c(0xFF1A1A1A), headInk = c(0xFFA8A8A8), box = c(0xFF212121), boxInk = c(0xFFFFFFFF),
    fieldInk = c(0xFFFFFFFF), youInk = c(0xFFF6FAFE),
)

val JipitiLight = PiColors(
    isDark = false,
    panel = c(0xFFFCFCFC), surface = c(0xFFFFFFFF), raise = c(0xFFE8F3FE), rule = c(0xFFECECEC),
    ink = c(0xFF0D0D0D), dim = c(0xFF5D5D5D), faint = c(0xFF6E6E6E),
    amber = c(0xFF3A83F7), mint = c(0xFF0D7355), coral = c(0xFFC0342A), onAmber = c(0xFFFFFFFF),
    plate = c(0xFFF4F4F4), askA = c(0xFFEAF3FF), askB = c(0xFFFFFFFF), lit = c(0xFF0D0D0D),
    veil = c(0xAA1B2028), mintWash = c(0x1F00F100), coralWash = c(0x1FC0342A),
    add = c(0xFF008F00), del = c(0xFFC0342A),
    head = c(0xFFFFFFFF), headInk = c(0xFF5D5D5D), box = c(0xFFF3F3F3), boxInk = c(0xFF0D0D0D),
    fieldInk = c(0xFF0D0D0D), youInk = c(0xFF0C274A),
)

// --- Gemma (no hairlines: separation by color)

val GemmaDark = PiColors(
    isDark = true,
    panel = c(0xFF0F0F0F), surface = c(0xFF1E1F20), raise = c(0xFF171717), rule = c(0x00000000),
    ink = c(0xFFE3E3E3), dim = c(0xFFA0A0A0), faint = c(0xFF8A8A8A),
    amber = c(0xFFA8C7FA), mint = c(0xFF4FB894), coral = c(0xFFE45E53), onAmber = c(0xFF062E6F),
    plate = c(0xFF0F0F0F), askA = c(0xFF17203A), askB = c(0xFF1E1F20), lit = c(0xFFC9C9C9),
    veil = c(0xAA000000), mintWash = c(0x1A00F100), coralWash = c(0x1AC22F36),
    add = c(0xFF00F100), del = c(0xFFE0454C),
    head = c(0xFF141414), headInk = c(0xFFA0A0A0), box = c(0xFF141414), boxInk = c(0xFFFFFFFF),
    fieldInk = c(0xFFE3E3E3), youInk = c(0xFFE3E3E3),
)

val GemmaLight = PiColors(
    isDark = false,
    panel = c(0xFFFAF9F9), surface = c(0xFFFFFFFF), raise = c(0xFFF2F0F0), rule = c(0x00000000),
    ink = c(0xFF1F1F1F), dim = c(0xFF5F5F5F), faint = c(0xFF6F6F6F),
    amber = c(0xFF0B57D0), mint = c(0xFF0D7355), coral = c(0xFFC0342A), onAmber = c(0xFFFFFFFF),
    plate = c(0xFFFAF9F9), askA = c(0xFFEAF4FF), askB = c(0xFFFFFFFF), lit = c(0xFF444746),
    veil = c(0xAA1F1F1F), mintWash = c(0x1F00F100), coralWash = c(0x1FC0342A),
    add = c(0xFF00C800), del = c(0xFFFF6B6B),
    head = c(0xFF141414), headInk = c(0xFFCFCFCF), box = c(0xFF000000), boxInk = c(0xFFFFFFFF),
    fieldInk = c(0xFF1F1F1F), youInk = c(0xFF1F1F1F),
)

/** A theme family is a light/dark pair, like the web's FAMILIES. */
enum class ThemeFamily(val light: PiColors, val dark: PiColors) {
    PI(PiLight, PiDark),
    KLAUDE(KlaudeLight, KlaudeDark),
    JIPITI(JipitiLight, JipitiDark),
    GEMMA(GemmaLight, GemmaDark),
}

enum class ThemeMode { AUTO, LIGHT, DARK }
