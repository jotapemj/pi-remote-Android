package com.jotapeveloper.piremote.logic

import com.jotapeveloper.piremote.protocol.Item
import com.jotapeveloper.piremote.protocol.PiJson
import com.jotapeveloper.piremote.protocol.obj
import com.jotapeveloper.piremote.protocol.str
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * Bridge notes come with a `key` and `args`; the client words them
 * (web: NOTES + noteText). notes.json is the web's NOTES table, copied as is.
 */
object Notes {
    private val table: Map<String, Map<String, String>> by lazy {
        val raw = Notes::class.java.getResourceAsStream("notes.json")!!.bufferedReader(Charsets.UTF_8).use { it.readText() }
        PiJson.parseToJsonElement(raw).jsonObject.mapValues { (_, v) ->
            v.jsonObject.mapValues { (_, t) -> (t as JsonPrimitive).content }
        }
    }
    private val SLOT = Regex("""\{(\w+)\}""")

    /** [lang]: two-letter code; unknown ones fall back to English. */
    fun text(item: Item, lang: String): String {
        val key = item.data.str("key") ?: return item.text
        val tpl = (table[lang] ?: table["en"])?.get(key) ?: return item.text
        val args: JsonObject = item.data.obj("args") ?: JsonObject(emptyMap())
        return SLOT.replace(tpl) { m ->
            when (val v = args[m.groupValues[1]]) {
                is JsonNull -> ""
                is JsonPrimitive -> v.content
                null -> ""
                else -> v.toString()
            }
        }
    }
}
