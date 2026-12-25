package com.honestfamily.dashboard.act

import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale

class MoveRules(json: JSONObject) {
    inner class Line(private val slots: List<Set<String>>, private val closed: Boolean) {
        fun whole(heard: String, start: Set<Int>): Boolean? {
            var at = start
            slots.forEachIndexed { index, words ->
                at = step(heard, if (index == 0) at else many(heard, at, between), words)
                if (at.isEmpty()) return null
            }
            val rest = many(heard, at, loose)
            val ended = many(heard, step(heard, rest, closers), tail)
            return when {
                heard.length in ended -> true
                heard.length in rest -> closed
                else -> null
            }
        }
    }

    private val same = lists(json.optJSONArray("same"))
    private val also = json.optJSONObject("also").let { row -> row?.keys()?.asSequence()?.associate { compact(it) to compacted(row.optJSONArray(it)) }.orEmpty() }
    private val endings = compacted(json.optJSONArray("ending"))
    private val open = compacted(json.optJSONArray("open")).flatMap { alike(it) }.toSet()
    private val tail = compacted(json.optJSONArray("tail"))
    private val loose = tail intersect open
    private val closers = tail - open
    private val between = compacted(json.optJSONArray("mid"))
    private val lead = compacted(json.optJSONArray("lead")) + between

    fun line(words: String): Line? {
        val parts = words.split(' ').map { compact(it) }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        val kept = parts.take(maxOf(1, parts.indexOfLast { it !in tail } + 1)).map { bare(it) }
        return Line(kept.map { if (kept.size > 1) alike(it) else setOf(it) }, kept.last() !in open)
    }

    fun start(heard: String): Set<Int> = many(heard, setOf(0), lead)

    private fun bare(part: String): String {
        if (alike(part).size > 1) return part
        return endings.filter { part.endsWith(it) }.map { part.dropLast(it.length) }.firstOrNull { alike(it).size > 1 } ?: part
    }

    private fun alike(part: String): Set<String> {
        val group = same.firstOrNull { part in it } ?: setOf(part)
        return group + group.flatMap { also[it].orEmpty() }
    }

    private fun step(heard: String, from: Set<Int>, words: Set<String>): Set<Int> =
        from.flatMapTo(HashSet()) { at -> words.filter { heard.startsWith(it, at) }.map { at + it.length } }

    private fun many(heard: String, from: Set<Int>, words: Set<String>): Set<Int> {
        val all = HashSet(from)
        var edge = from
        while (edge.isNotEmpty()) edge = step(heard, edge, words).filterTo(HashSet()) { all.add(it) }
        return all
    }

    companion object {
        const val LONGEST = 40

        fun compact(text: String): String =
            Normalizer.normalize(text, Normalizer.Form.NFC).lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

        private fun compacted(words: JSONArray?): Set<String> =
            (0 until (words?.length() ?: 0)).map { compact(words!!.optString(it)) }.filter { it.isNotEmpty() }.toSet()

        private fun lists(rows: JSONArray?): List<Set<String>> = (0 until (rows?.length() ?: 0)).map { compacted(rows!!.optJSONArray(it)) }
    }
}
