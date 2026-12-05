package com.jotapeveloper.piremote.logic

import com.jotapeveloper.piremote.protocol.Item
import com.jotapeveloper.piremote.protocol.arr
import com.jotapeveloper.piremote.protocol.bool
import com.jotapeveloper.piremote.protocol.long
import com.jotapeveloper.piremote.protocol.str
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Choices the bridge understands besides a plain option or text. */
object AskChoice {
    const val YES = "__yes__"
    const val NO = "__no__"
    const val CANCEL = "__cancel__"
}

/** A dialog pi opened (kind "ask"): select, confirm, input, editor, or an ask_user quiz. */
@JvmInline
value class Ask(val item: Item) {
    private val d get() = item.data
    val rid: JsonElement? get() = d["rid"]
    val method: String get() = d.str("method").orEmpty()
    val options: List<String> get() = d.arr("options").orEmpty().mapNotNull { (it as? JsonPrimitive)?.content }
    val tool: String? get() = d.str("tool")
    val detail: String? get() = d.str("detail")?.takeIf { it.isNotEmpty() }
    val body: String? get() = d.str("body")?.takeIf { it.isNotEmpty() }
    val prefill: String get() = d.str("prefill").orEmpty()
    val answered: String? get() = d.str("answered")
    val expired: Boolean get() = d.bool("expired")
    val cancelled: Boolean get() = d.bool("cancelled")
    /** Closed by an answer, or by pi itself (timeout, aborted turn). */
    val closed: Boolean get() = answered != null || expired
    val quiz: List<QuizQuestion>? get() = d.arr("quiz")?.let(::parseQuiz)
    val quizAnswers: List<QuizResult?>? get() = d.arr("quizAnswers")?.map(::parseResult)

    /** Extensions pack the detail into the title after line breaks: first line is the title. */
    val titleLines: List<String> get() = d.str("title").orEmpty().split(Regex("\r?\n")).map { it.trimEnd() }.filter { it.isNotBlank() }
    val head: String get() = titleLines.firstOrNull() ?: d.str("title").orEmpty()

    /** The rest of the title, minus the line that repeats the command shown below (web: askmeta). */
    val meta: String get() {
        val cmd = detail?.trim().orEmpty()
        return titleLines.drop(1).filterNot { cmd.isNotEmpty() && it.contains(cmd) }.joinToString("\n")
    }
}

data class QuizOption(val label: String, val description: String?)

data class QuizQuestion(
    val header: String?,
    val question: String,
    val options: List<QuizOption>,
    /** 1-based, as ask_user sends it. */
    val recommended: Int?,
    val multiSelect: Boolean,
)

/** One answer on its way back: options picked, free text, or skipped. */
data class QuizResult(val selected: List<String> = emptyList(), val other: String? = null, val skipped: Boolean = false)

/** Working state of one question while the card is open. */
data class QuizDraft(val sel: List<Int> = emptyList(), val other: String = "", val skipped: Boolean = false) {
    val done: Boolean get() = skipped || sel.isNotEmpty() || other.isNotBlank()

    /** Tapping an option: toggles in a multi-select, otherwise replaces everything. */
    fun pick(i: Int, multi: Boolean) = if (multi) copy(sel = if (i in sel) sel - i else sel + i, skipped = false)
    else QuizDraft(sel = listOf(i))

    /** Typing in "something else": in a single choice it clears the picked option. */
    fun write(text: String, multi: Boolean) = copy(other = text, skipped = false, sel = if (!multi && text.isNotBlank()) emptyList() else sel)
}

private fun parseQuiz(a: JsonArray): List<QuizQuestion> = a.mapNotNull { e ->
    val o = e as? JsonObject ?: return@mapNotNull null
    QuizQuestion(
        header = o.str("header")?.takeIf { it.isNotEmpty() },
        question = o.str("question").orEmpty(),
        options = o.arr("options").orEmpty().mapNotNull { x ->
            (x as? JsonObject)?.let { QuizOption(it.str("label").orEmpty(), it.str("description")?.takeIf { s -> s.isNotEmpty() }) }
        },
        recommended = o.long("recommended")?.toInt(),
        multiSelect = o.bool("multiSelect"),
    )
}

private fun parseResult(e: JsonElement): QuizResult? {
    val o = e as? JsonObject ?: return null
    return QuizResult(
        selected = o.arr("selected").orEmpty().mapNotNull { (it as? JsonPrimitive)?.content },
        other = o.str("other"),
        skipped = o.bool("skipped"),
    )
}

object Quiz {
    fun text(a: QuizResult) = (a.selected + listOfNotNull(a.other)).joinToString(", ")

    /** Readable summary for the folded row (web: quizLabel). */
    fun label(answers: List<QuizResult?>, skippedWord: String) =
        answers.joinToString(" · ") { a -> if (a == null) "" else if (a.skipped) skippedWord else text(a) }

    fun results(qs: List<QuizQuestion>, drafts: List<QuizDraft>): List<QuizResult> = drafts.mapIndexed { i, a ->
        if (a.skipped) QuizResult(skipped = true)
        else QuizResult(selected = a.sel.map { qs[i].options[it].label }, other = a.other.trim().takeIf { it.isNotEmpty() })
    }

    /** What pi reads: JSON {"answers":[...]} (web: quizAnswer). */
    fun json(results: List<QuizResult>): String = buildJsonObject {
        put("answers", buildJsonArray {
            for (r in results) add(buildJsonObject {
                if (r.skipped) put("skipped", true)
                else {
                    put("selected", buildJsonArray { r.selected.forEach { add(JsonPrimitive(it)) } })
                    r.other?.let { put("other", it) }
                }
            })
        })
    }.toString()
}

/** The message that answers a dialog. [label] is the readable form the bridge shows for a quiz. */
fun answerMessage(rid: JsonElement?, choice: String, label: String? = null): JsonObject = buildJsonObject {
    put("type", "answer")
    rid?.let { put("rid", it) }
    put("choice", choice)
    label?.let { put("label", it) }
}
