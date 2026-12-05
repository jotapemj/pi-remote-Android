package com.jotapeveloper.piremote.logic

import com.jotapeveloper.piremote.protocol.Item
import com.jotapeveloper.piremote.protocol.Kind
import com.jotapeveloper.piremote.protocol.arr
import com.jotapeveloper.piremote.protocol.long
import com.jotapeveloper.piremote.protocol.obj
import com.jotapeveloper.piremote.protocol.str
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Tool families, by name (web: toolIcon). Drives icon and wording. */
enum class ToolKind { TERMINAL, READ, EDIT, SEARCH, SEND_FILE, OTHER }

private val TERMINAL = Regex("bash|shell|command|exec|terminal|run")
private val READ = Regex("read|cat|view|fetch|get")
private val EDIT = Regex("edit|write|patch|replace|create|apply")
private val SEARCH = Regex("search|grep|glob|find|list|ls")

fun toolKind(name: String?): ToolKind {
    val t = name.orEmpty().lowercase()
    return when {
        t == "send_file" -> ToolKind.SEND_FILE
        TERMINAL.containsMatchIn(t) -> ToolKind.TERMINAL
        READ.containsMatchIn(t) -> ToolKind.READ
        EDIT.containsMatchIn(t) -> ToolKind.EDIT
        SEARCH.containsMatchIn(t) -> ToolKind.SEARCH
        else -> ToolKind.OTHER
    }
}

/** The one argument worth showing (web: gist). Falls back to the JSON. */
fun gist(args: JsonObject?): String {
    if (args == null || args.isEmpty()) return ""
    for (k in listOf("command", "code", "path", "filePath", "file_path", "pattern", "url", "query")) {
        args.str(k)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
    }
    return args.toString()
}

fun baseName(p: String): String = p.split('/', '\\').last()

/** Typed view of a `tool` item. */
@JvmInline
value class Tool(val item: Item) {
    val name: String get() = item.data.str("name").orEmpty()
    val args: JsonObject? get() = item.data.obj("args")
    /** running | done | error | stale (history: cut off mid-run). */
    val status: String get() = item.data.str("status") ?: "running"
    val output: String get() = item.data.str("output").orEmpty()
    val path: String? get() = args?.let { it.str("path") ?: it.str("filePath") ?: it.str("file_path") }
    /** Edit diff from the bridge (unified lines), with counts. */
    val diffLines: List<String>? get() = item.data.arr("lines")?.mapNotNull { (it as? JsonPrimitive)?.content }
    val added: Long? get() = item.data.long("added")
    val removed: Long? get() = item.data.long("removed")
    val bgTask: Long? get() = item.data.long("bgTask")
    val images: JsonArray? get() = item.data.arr("images")
    val files: JsonArray? get() = item.data.arr("files")
    val kind: ToolKind get() = toolKind(name)

    /** Names of files a send_file call passed (web: sentNames). */
    val sentNames: List<String>
        get() = files?.mapNotNull { (it as? JsonObject)?.str("name") }?.takeIf { it.isNotEmpty() }
            ?: args?.arr("paths")?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.let(::baseName) }
            ?: emptyList()

    companion object {
        /** The user's own /bash: not an agent step, shown whole. */
        const val BASH_DIRECT = "bash (direct)"
        val BG_ROWS = setOf("bg_run", "bg_watch")
    }
}

/**
 * A step of the agent folds into a run (web: isStep): any tool except the
 * user's /bash and background-task rows (they live on their own), and reasoning.
 */
fun isStep(it: Item): Boolean = when (it.kind) {
    Kind.THINKING -> true
    Kind.TOOL -> Tool(it).name.let { n -> n != Tool.BASH_DIRECT && n !in Tool.BG_ROWS }
    else -> false
}
