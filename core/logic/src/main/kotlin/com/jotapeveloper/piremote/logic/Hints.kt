package com.jotapeveloper.piremote.logic

/**
 * Old sessions carried follow-up suggestions as `<hint: ...>` lines at the
 * end of the reply (web: splitHints). They are hidden from the text and
 * become rows; while streaming, a half-typed marker is hidden too.
 */
data class SplitHints(val visible: String, val hints: List<String>)

private val CLEAN = Regex("""\s*>?\s*</?\s*hint\s*>?\s*$""", RegexOption.IGNORE_CASE)
private val LIST_PREFIX = Regex("""^([-*•]\s+|\d+[.)]\s+)""")
private val HINT_COLON = Regex("""^<hint:\s*([\s\S]*?)>$""")
private val HINT_TAG = Regex("""^<hint>\s*([\s\S]*?)</hint>\s*$""")
private val HINT_LOOSE = Regex("""^<hint>([\s\S]*?)>?$""")
private val HINT_PARTIAL = Regex("""^<(h(i(n(t((:[\s\S]*)?|>([\s\S]*)?)?)?)?)?)?$""")

private fun cleanHint(x: String) = x.replace(CLEAN, "").trim()

fun splitHints(t: String, streaming: Boolean): SplitHints {
    if (t.isEmpty()) return SplitHints("", emptyList())
    val lines = t.split("\n")
    var i = lines.lastIndex
    while (i >= 0 && lines[i].isBlank()) i--
    val end = i
    val hints = ArrayList<String>()
    var saw = false
    while (i >= 0) {
        val s = lines[i].trim().replace(LIST_PREFIX, "")
        val done = HINT_COLON.find(s) ?: HINT_TAG.find(s) ?: if (!streaming) HINT_LOOSE.find(s) else null
        when {
            done != null -> { hints.add(0, cleanHint(done.groupValues[1])); saw = true; i-- }
            i == end && HINT_PARTIAL.matches(s) -> { saw = true; i-- }
            s.isEmpty() && saw -> i--
            else -> break
        }
    }
    val visible = lines.subList(0, i + 1).joinToString("\n").trimEnd()
    return SplitHints(visible, hints.filter { it.isNotEmpty() }.take(3))
}

fun visibleText(t: String, streaming: Boolean): String = splitHints(t, streaming).visible
