package com.honestfamily.dashboard.look

import org.json.JSONArray
import org.json.JSONObject

data class Who(val names: List<String>, val phones: List<String>) {
    val empty: Boolean get() = names.isEmpty() && phones.isEmpty()

    fun inText(): Needles {
        val said = names.map { Called.of(it).written }
        val whole = said.map { it.joinToString("") }.filter { it.length >= 2 }
        val parts = said.filter { it.size > 1 }.flatten().filter { it.length >= 3 }
        return Needles(whole + parts)
    }
}

class Ask(
    val id: String,
    val what: String,
    val who: Who?,
    val words: List<String>,
    val from: Long,
    val to: Long,
    val way: String,
    val limit: Int,
    val album: String,
    val ext: List<String>,
    val ref: String,
) {
    val period: LongRange get() = from..to

    companion object {
        const val ANY = "any"
        const val IN = "in"
        const val OUT = "out"
        const val MISSED = "missed"
        private const val USUAL = 20
        private const val MOST = 200

        fun between(from: Long, to: Long, way: String = ANY, limit: Int = Int.MAX_VALUE): Ask =
            Ask("", "", null, emptyList(), from.coerceAtLeast(0L), to, way, limit, ANY, emptyList(), "")

        fun of(json: JSONObject): Ask {
            val who = json.optJSONObject("who")?.let { Who(texts(it.optJSONArray("names")), texts(it.optJSONArray("phones"))) }
            val from = json.optLong("from", 0L).coerceAtLeast(0L)
            val to = json.optLong("to", 0L).takeIf { it > 0 } ?: Long.MAX_VALUE
            return Ask(
                id = json.optString("id"),
                what = json.optString("what"),
                who = who?.takeIf { !it.empty },
                words = texts(json.optJSONArray("words")),
                from = minOf(from, to),
                to = maxOf(from, to),
                way = word(json, "way"),
                limit = json.optInt("limit", USUAL).let { if (it < 1) USUAL else minOf(it, MOST) },
                album = word(json, "album"),
                ext = texts(json.optJSONArray("ext")).map { it.removePrefix(".").lowercase() },
                ref = if (json.isNull("ref")) "" else json.optString("ref"),
            )
        }

        private fun word(json: JSONObject, name: String): String =
            if (json.isNull(name)) ANY else json.optString(name).ifBlank { ANY }

        private fun texts(list: JSONArray?): List<String> =
            if (list == null) emptyList() else (0 until list.length()).filter { !list.isNull(it) }.map { list.optString(it).trim() }.filter { it.isNotEmpty() }
    }
}

class Needles(words: List<String>) {
    val packed: List<String> = words.map { pack(it) }.filter { it.isNotEmpty() }.distinct()
    val empty: Boolean get() = packed.isEmpty()

    fun inside(text: String?): Boolean {
        if (empty) return true
        if (text.isNullOrEmpty()) return false
        val whole = pack(text)
        return packed.any { it in whole }
    }

    fun likes(): List<String> = packed.map { word -> word.filter { it !in "%_" }.toList().joinToString("%", "%", "%") }

    companion object {
        fun pack(text: String): String {
            val out = StringBuilder(text.length)
            for (letter in text) if (!letter.isWhitespace() && letter != '\u200b' && letter != '\ufeff') out.append(letter.lowercaseChar())
            return out.toString()
        }
    }
}
