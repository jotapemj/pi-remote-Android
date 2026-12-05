package com.jotapeveloper.piremote.logic

import com.jotapeveloper.piremote.protocol.PiJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * What a command will do, said in words, for the permission card (web:
 * explain/readCmd). The dialog brings no description and asking the model
 * is neither reliable nor free: it is read from the command itself. What is
 * not recognised is not made up; the program is named and that's it.
 * explain.json is the web's CMD/SUB/FL/FIX/ORDER/GLUE/MANY/XS/XW, as is.
 */
object Explain {
    /** Wraps the parts drawn in mono. */
    const val MARK = '\u0001'

    private class Tables(o: JsonObject) {
        private fun JsonObject.strMap() = mapValues { (_, v) -> (v as JsonPrimitive).content }
        private fun JsonObject.nested() = mapValues { (_, v) -> v.jsonObject.strMap() }
        private fun JsonArray.strs() = map { (it as JsonPrimitive).content }

        val cmd = o["CMD"]!!.jsonObject.strMap()
        val sub = o["SUB"]!!.jsonObject.nested()
        val fl = o["FL"]!!.jsonObject.nested()
        val fix = o["FIX"]!!.jsonObject.strMap()
        val order = (o["ORDER"] as JsonArray).strs()
        val glue = (o["GLUE"] as JsonArray).strs().toSet()
        val many = (o["MANY"] as JsonArray).strs().toSet()
        val xs = o["XS"]!!.jsonObject.nested()
        val xw = o["XW"]!!.jsonObject.nested()
    }

    private val t: Tables by lazy {
        val raw = Explain::class.java.getResourceAsStream("explain.json")!!.bufferedReader(Charsets.UTF_8).use { it.readText() }
        Tables(PiJson.parseToJsonElement(raw).jsonObject)
    }

    private fun x(lang: String, k: String) = t.xs[lang]?.get(k) ?: t.xs["en"]?.get(k) ?: ""
    private fun xw(lang: String, k: String) = t.xw[lang]?.get(k) ?: t.xw["en"]?.get(k) ?: k

    private val QUOTED = Regex("""^(["'])([\s\S]*)\1$""")
    private fun unq(s: String) = QUOTED.replace(s, "$2")
    private fun shortArg(a: String) = if (a.length > 46) "…" + a.takeLast(45) else a

    /** Splits on &&, ||, ;, newline and |, never inside quotes. */
    fun pieces(s: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var q: Char? = null
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                q != null -> { cur.append(c); if (c == q) q = null }
                c == '"' || c == '\'' -> { q = c; cur.append(c) }
                c == ';' || c == '\n' -> { out += cur.toString(); cur.clear() }
                (c == '&' || c == '|') && i + 1 < s.length && s[i + 1] == c -> { out += cur.toString(); cur.clear(); i++ }
                c == '|' -> { out += cur.toString(); cur.clear() }
                else -> cur.append(c)
            }
            i++
        }
        out += cur.toString()
        return out.map { it.trim() }.filter { it.isNotEmpty() }
    }

    private val WORD = Regex(""""[^"]*"|'[^']*'|\S+""")
    private val REDIR_ALONE = Regex("""^\d*(>>|>)$""")
    private val REDIR_IN = Regex("""^\d*<$""")
    private val REDIR_GLUED = Regex("""^(>>|>)(\S+)$""")
    private val REDIR_ANY = Regex("""^\d*(>>|>|<|>&)""")
    private val ASSIGN = Regex("""^[A-Za-z_]\w*=""")
    private val ROOT = Regex("""^(sudo|doas|runas)$""")
    private val PREFIX = Regex("""^(time|nohup|env|exec|command)$""")
    private val EXE = Regex("""\.(exe|cmd|bat|ps1|com)$""")
    private val LONG = Regex("""^--[A-Za-z]""")
    private val SHORT = Regex("""^-[A-Za-z]""")
    private val PERM = Regex("""^(chmod|chown|icacls|attrib)$""")
    private val WORLD_OCT = Regex("""^[0-7]?7{2,3}$""")
    private val WRITERS = Regex("""^(echo|printf|cat|type)$""")

    private class Read(val name: String, var text: String)

    private fun readCmd(piece: String, lang: String): Read? {
        var w = WORD.findAll(piece).map { it.value }.toList()
        val keep = mutableListOf<String>()
        val warn = mutableListOf<String>()
        var redir = ""
        var root = false
        var i = 0
        while (i < w.size) {                                  // redirections out
            val tok = w[i]
            when {
                REDIR_ALONE.matches(tok) -> { redir = unq(w.getOrElse(i + 1) { "" }); i++ }
                REDIR_IN.matches(tok) -> i++
                REDIR_GLUED.matchEntire(tok) != null -> redir = unq(REDIR_GLUED.matchEntire(tok)!!.groupValues[2])
                REDIR_ANY.containsMatchIn(tok) -> Unit
                else -> keep += tok
            }
            i++
        }
        w = keep
        while (w.isNotEmpty()) {                              // prefixes out
            val h = unq(w[0])
            when {
                ASSIGN.containsMatchIn(h) -> w = w.drop(1)
                ROOT.matches(h) -> { root = true; w = w.drop(1) }
                PREFIX.matches(h) -> w = w.drop(1)
                else -> break
            }
        }
        if (w.isEmpty()) return null
        val name = unq(w[0]).replace('\\', '/').split('/').last().lowercase().replace(EXE, "")
        val flags = mutableListOf<String>()
        var args = mutableListOf<String>()
        for (raw in w.drop(1)) {
            val a = unq(raw)
            when {
                LONG.containsMatchIn(a) -> flags += a.substring(2).split('=')[0].lowercase()
                SHORT.containsMatchIn(a) -> a.substring(1).forEach { flags += it.toString() }
                a != "-" && a != "--" -> args += a
            }
        }
        var key = t.cmd[name] ?: ""
        var shown = name
        // `git push -d branch` uploads nothing: it deletes on the remote
        val pushDel = name == "git" && args.firstOrNull()?.lowercase() == "push" && flags.any { it == "d" || it == "delete" }
        if (pushDel) { args.removeAt(0); key = "gitPushDel" }
        val tbl = if (pushDel) null else t.sub[key] ?: t.sub[name]
        if (tbl != null) {
            val s0 = args.firstOrNull()?.lowercase() ?: ""
            val hit = tbl[s0]
            if (hit != null) { key = hit; args.removeAt(0) }
            else { key = ""; if (s0.isNotEmpty()) shown = "$name $s0" }
        }
        if (key == "pkgAdd" && args.isEmpty()) key = "pkgAll"
        if (key == "gitClean" && flags.any { it == "x" || it == "X" }) key = "gitCleanX"
        // in chmod/chown the first argument is the mode, not the file: read it before dropping it
        if (PERM.matches(name) && args.size > 1) {
            val mode = args.removeAt(0)
            if (WORLD_OCT.matches(mode) || mode.contains("o+w")) warn += "world"
        }
        val rules = t.fl[key] ?: t.fl[name] ?: emptyMap()
        for (f in flags) rules[f]?.let { if (it !in warn) warn += it }
        (t.fix[key] ?: t.fix[name])?.let { if (it !in warn) warn += it }
        if (root) warn += "admin"                         // last: it's a nuance
        if (redir.isNotEmpty() && WRITERS.matches(name)) { key = "writeFile"; args = mutableListOf(redir) }
        val a = if (args.isEmpty()) "" else shortArg(args[0]) +
            if (args.size > 1 && key in t.many) " (+${args.size - 1})" else ""
        var tpl = if (key.isNotEmpty()) x(lang, key) else ""
        if (tpl.isEmpty() || (a.isEmpty() && "{a}" in tpl)) tpl = x(lang, "run")
        val text = tpl.replaceFirst("{a}", "$MARK$a$MARK").replaceFirst("{n}", "$MARK$shown$MARK").trim()
        val sorted = warn.sortedBy { t.order.indexOf(it) }
        return Read(name, sorted.fold(text) { acc, k -> acc + (if (k in t.glue) " " else ", ") + xw(lang, k) })
    }

    private val FETCH = Regex("""^(curl|wget|iwr)$""")
    private val SHELL = Regex("""^(sh|bash|zsh|python|python3|node|pwsh|powershell)$""")

    /**
     * Sentences for a tool and its detail, mono parts between [MARK]s.
     * Duplicates dropped and at most four, as the card shows them.
     */
    fun explain(tool: String?, detail: String?, lang: String): List<String> {
        if (detail.isNullOrEmpty()) return emptyList()
        val kind = toolKind(tool)
        if (kind != ToolKind.TERMINAL) {
            val k = when (kind) {
                ToolKind.READ -> "xRead"
                ToolKind.EDIT -> "xEdit"
                ToolKind.SEARCH -> "xFind"
                else -> return emptyList()
            }
            return listOf(x(lang, k).replaceFirst("{a}", "$MARK${shortArg(detail)}$MARK"))
        }
        val out = pieces(detail).mapNotNull { readCmd(it, lang) }
        for (i in 0 until out.size - 1)                      // curl ... | sh
            if (FETCH.matches(out[i].name) && SHELL.matches(out[i + 1].name)) out[i + 1].text = x(lang, "webRun")
        return out.map { it.text }.distinct().take(4)
    }
}
