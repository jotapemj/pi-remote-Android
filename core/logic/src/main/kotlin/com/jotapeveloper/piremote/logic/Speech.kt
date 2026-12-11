package com.jotapeveloper.piremote.logic

import com.jotapeveloper.piremote.protocol.Item

/** Read-aloud speeds (web: TTS_SPEEDS). */
val TTS_SPEEDS = listOf(0.8f, 1f, 1.2f, 1.5f)

/**
 * All the agent said in its turn, not just the last piece: the text between
 * tools and what came later from background tasks (no user message in
 * between). No reasoning, tools or notes (web: turnSaid).
 */
fun turnSaid(items: List<Item>, id: Long): String {
    val end = items.indexOfFirst { it.id == id }
    if (end < 0) return ""
    var i = end
    while (i > 0 && items[i - 1].kind != "user") i--
    return items.subList(i, end + 1)
        .filter { it.kind == "assistant" && !it.streaming }
        .map { visibleText(it.text, false).trim() }
        .filter { it.isNotEmpty() }
        .joinToString("\n\n")
}
