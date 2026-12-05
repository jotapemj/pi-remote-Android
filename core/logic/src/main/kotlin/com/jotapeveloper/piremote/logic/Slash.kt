package com.jotapeveloper.piremote.logic

/**
 * Reading "/commands" out of the composer (web: query / afterCmd / runLine).
 * The command is what lies between the leading "/" and the caret, not the
 * whole box: with text already written, putting "/" in front opens the list
 * and what follows is kept as the argument.
 */
object Slash {
    private val WS = Regex("""\s""")
    private val LINE = Regex("""^/(\S+)\s*([\s\S]*)$""")

    /** Typed part of the command name, or null when the palette shouldn't show. */
    fun query(text: String, caret: Int): String? {
        if (!text.startsWith("/")) return null
        val tok = text.substring(1, caret.coerceIn(1, text.length))
        // a space or break before the caret: the argument is being written
        return if (WS.containsMatchIn(tok)) null else tok
    }

    /** What is written after the command (argument or draft), without it. */
    fun after(text: String, caret: Int): String =
        if (text.isEmpty()) "" else text.substring(caret.coerceIn(1, text.length)).trimStart()

    /** "/name rest" into name (lower case) and trimmed rest; null if not a command line. */
    fun parse(line: String): Pair<String, String>? {
        val m = LINE.find(line) ?: return null
        return m.groupValues[1].lowercase() to m.groupValues[2].trim()
    }
}
