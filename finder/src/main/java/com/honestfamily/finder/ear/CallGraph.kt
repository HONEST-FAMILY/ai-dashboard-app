package com.honestfamily.finder.ear

import org.json.JSONArray
import org.json.JSONObject

class CallGraph(phrases: JSONArray) {
    private class Spot(val sound: Int, val loose: Int, val part: Int, val before: MutableSet<Int>)

    private val spots = ArrayList<Spot>()
    private val ends = ArrayList<Pair<Int, Int>>()

    val names: List<String>
    val sound: IntArray
    val loose: IntArray
    val part: IntArray
    val offset: IntArray
    val before: IntArray
    val last: IntArray
    val owner: IntArray

    val size: Int get() = sound.size

    init {
        names = (0 until phrases.length()).map { index ->
            val phrase = phrases.getJSONObject(index)
            draw(phrase.getJSONArray("parts"), index)
            phrase.getString("id")
        }
        sound = IntArray(spots.size) { spots[it].sound }
        loose = IntArray(spots.size) { spots[it].loose }
        part = IntArray(spots.size) { spots[it].part }
        offset = spots.runningFold(0) { sum, spot -> sum + spot.before.size }.toIntArray()
        before = spots.flatMap { it.before }.toIntArray()
        last = ends.map { it.first }.toIntArray()
        owner = ends.map { it.second }.toIntArray()
    }

    private fun draw(parts: JSONArray, index: Int) {
        var from = setOf(START)
        for (part in 0 until parts.length()) {
            val words = words(parts.getJSONArray(part))
            val out = word(from, words.filter { it.isNotEmpty() }, part)
            from = if (words.any { it.isEmpty() }) from + out else out
        }
        from.filter { it != START }.forEach { ends.add(it to index) }
    }

    private fun word(from: Set<Int>, words: List<String>, part: Int): Set<Int> {
        val known = HashMap<Pair<Int, Pair<Int, Int>>, Int>()
        return words.map { text ->
            var at = START
            for ((sound, loose) in sounds(text)) {
                at = known.getOrPut(at to (sound to loose)) {
                    spots.add(Spot(sound, loose, part, if (at == START) from.toMutableSet() else mutableSetOf(at)))
                    spots.size - 1
                }
            }
            at
        }.toSet()
    }

    private fun sounds(text: String): List<Pair<Int, Int>> = text.split(' ').filter { it.isNotEmpty() }.flatMap { word ->
        val all = KoreanSounds.of(word)
        all.mapIndexed { i, sound -> sound to if (i == all.size - 1) KoreanSounds.carried(sound) else NONE }
    }

    companion object {
        const val START = -1
        const val NONE = -1

        fun words(columns: JSONArray): List<String> {
            var out = listOf("")
            for (i in 0 until columns.length()) {
                val column = columns.getJSONArray(i).let { row -> (0 until row.length()).map { row.getString(it) } }
                out = out.flatMap { head -> column.filter { KoreanSounds.fits(head, it) }.map { head + it } }
            }
            return out.distinct()
        }

        fun of(json: JSONObject): CallGraph = CallGraph(json.getJSONArray("phrases"))
    }
}
