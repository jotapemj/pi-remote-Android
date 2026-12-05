package com.jotapeveloper.piremote.logic

/**
 * The user's folder shown as ~ (web: tilde): shorter, and it hides the
 * account name. Display only; paths sent to the bridge stay whole. Without
 * a known home it is guessed from the path, which is regular enough on the
 * three systems.
 */
object Paths {
    private val GUESS = Regex("""^([A-Za-z]:[\\/]Users[\\/][^\\/]+|/Users/[^/]+|/home/[^/]+)""")

    fun tilde(path: String?, home: String?): String {
        if (path.isNullOrEmpty()) return ""
        val h = home?.takeIf { it.isNotEmpty() } ?: GUESS.find(path)?.groupValues?.get(1) ?: return path
        fun norm(x: String) = x.replace('\\', '/').trimEnd('/')
        val a = norm(path)
        val b = norm(h)
        if (a.equals(b, ignoreCase = true)) return "~"
        if (a.lowercase().startsWith(b.lowercase() + "/")) return "~/" + a.substring(b.length + 1)
        return path
    }

    /** Last folder of a path, either slash. */
    fun name(path: String?): String = path.orEmpty().trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\')
}
