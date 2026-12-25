package com.honestfamily.dashboard.act

import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import kotlin.math.max

class MoveGraph private constructor(private val parts: List<IntArray>) {
    constructor(phrases: List<List<String>>, rules: JSONObject?, around: JSONObject?) : this(drawn(phrases, rules, around))

    class Costs(val each: FloatArray, val before: FloatArray, val after: FloatArray, val other: Float, val silence: Float, val steps: Int)

    private class Key(val row: IntArray) {
        private val hash = row.contentHashCode()
        override fun hashCode() = hash
        override fun equals(other: Any?) = other is Key && row.contentEquals(other.row)
    }

    private class Row {
        var all = IntArray(8)
        var size = 0

        fun add(value: Int) {
            if (size == all.size) all = all.copyOf(size * 2)
            all[size++] = value
        }

        fun done(): IntArray = all.copyOf(size)
    }

    private class Draft(rules: JSONObject?, private val between: List<String>) {
        val said = ArrayList<Row>()
        val free = ArrayList<Row>()
        private val heads = Row()
        private val same = lists(rules?.optJSONArray("same"))
        private val also = rules?.optJSONObject("also")
        private val tails = words(rules?.optJSONArray("tail")).toSet() + ASK
        private val known = HashMap<String, IntArray>()

        fun spot(): Int {
            said.add(Row())
            free.add(Row())
            return said.size - 1
        }

        fun skip(from: Int, to: Int) = free[from].add(to)

        fun say(from: Int, word: String, to: Int) {
            if (word == ANYTHING) return anything(from, to)
            val sounds = known.getOrPut(word) { KoreanSounds.of(word) }
            var at = from
            sounds.forEachIndexed { i, sound ->
                val next = if (i == sounds.size - 1) to else spot()
                said[at].add(sound)
                said[at].add(next)
                at = next
            }
        }

        private fun anything(from: Int, to: Int) {
            var at = from
            repeat(LONG) { i ->
                val next = spot()
                said[at].add(if (i == 0) FIRST else REST)
                said[at].add(next)
                at = next
                if (i >= SHORT - 1) skip(at, to)
            }
        }

        fun maybe(from: Int, words: List<String>): Int {
            val to = spot()
            skip(from, to)
            words.forEach { say(from, it, to) }
            return to
        }

        fun call(from: Int): Int {
            val to = spot()
            val part = spot()
            skip(from, to)
            skip(from, part)
            val sounds = CALL.flatMap { KoreanSounds.of(it).asList() }
            var at = part
            sounds.forEachIndexed { i, sound ->
                val last = i == sounds.size - 1
                val next = if (last) to else spot()
                said[at].add(sound)
                said[at].add(next)
                if (sounds.size - i - 1 >= CUT) skip(from, next)
                at = next
            }
            return to
        }

        fun phrases(from: Int, lines: List<String>): Int {
            val end = spot()
            val shared = HashMap<String, Int>()
            for (line in lines) {
                val parts = line.split(' ').filter { it.isNotEmpty() }
                if (parts.isEmpty() || !parts.all { KoreanSounds.sayable(it) }) continue
                val kept = parts.take(max(1, parts.indexOfLast { it !in tails } + 1))
                var at = from
                var path = ""
                kept.forEachIndexed { i, part ->
                    val last = i == kept.size - 1
                    path += if (last) "$part." else "$part "
                    at = shared.getOrPut(path) { word(at, part, last, kept.size == 1).also { heads.add(it) } }
                }
                skip(at, end)
            }
            return end
        }

        fun others(from: Int, chains: JSONArray): Int {
            val end = spot()
            val head = spot()
            for (i in 0 until heads.size) skip(heads.all[i], head)
            say(head, ANYTHING, end)
            for (i in 0 until chains.length()) {
                var at = from
                for (words in lists(chains.optJSONArray(i), true)) {
                    val to = spot()
                    words.forEach { if (it.isEmpty()) skip(at, to) else say(at, it, to) }
                    at = to
                }
                skip(at, end)
            }
            return end
        }

        private fun word(from: Int, part: String, last: Boolean, alone: Boolean): Int {
            val to = spot()
            if (alone) {
                say(from, part, to)
                return to
            }
            for (one in alike(bare(part))) {
                say(from, one, to)
                if (!last) ENDINGS.filter { fits(one, it) }.forEach { say(from, one + it, to) }
            }
            return if (last) to else maybe(to, between)
        }

        private fun bare(part: String): String {
            if (same.any { part in it }) return part
            return ENDINGS.sortedByDescending { it.length }.filter { part.endsWith(it) }.map { part.dropLast(it.length) }.firstOrNull { short -> same.any { short in it } } ?: part
        }

        private fun alike(part: String): Set<String> {
            val group = same.firstOrNull { part in it } ?: setOf(part)
            return (group + group.flatMap { words(also?.optJSONArray(it)) }).filter { KoreanSounds.sayable(it) }.toSet()
        }

        private fun fits(word: String, ending: String): Boolean {
            val coda = KoreanSounds.coda(word.last())
            return when (ending) {
                "으로" -> coda != 0 && coda != RIEUL
                "로" -> coda == 0 || coda == RIEUL
                "을", "이", "은" -> coda != 0
                else -> coda == 0
            }
        }
    }

    private val label = parts[0]
    private val offset = parts[1]
    private val before = parts[2]
    private val finals = parts[3]
    private val owner = parts[4]
    private val count = parts[5][0]
    private val toll = parts[5][1] / TENTHS

    val size: Int get() = label.size

    fun saved(): ByteArray {
        val out = ByteBuffer.allocate(parts.sumOf { it.size + 1 } * Int.SIZE_BYTES)
        val ints = out.asIntBuffer()
        parts.forEach { ints.put(it.size).put(it) }
        return out.array()
    }

    fun costs(chances: FloatArray): Costs {
        val steps = chances.size / KoreanSounds.COUNT
        val size = label.size
        var on = FloatArray(size) { NEVER }
        var fresh = FloatArray(size)
        val gap = FloatArray(size) { NEVER }
        var began = IntArray(size)
        var anew = IntArray(size)
        val gapBegan = IntArray(size)
        val gapEnded = IntArray(size)
        val loud = FloatArray(steps)
        val still = FloatArray(steps)
        val cost = FloatArray(LABELS)
        var silence = 0f
        var quiet = false
        var used = 0
        for (step in 0 until steps) {
            val row = step * KoreanSounds.COUNT
            var top = chances[row]
            for (i in 1 until KoreanSounds.COUNT) if (chances[row + i] > top) top = chances[row + i]
            if (chances[row] == top && top > SURE_QUIET) {
                if (quiet) continue
                quiet = true
            } else {
                quiet = false
            }
            var any = WORST
            for (i in 0 until KoreanSounds.COUNT) {
                cost[i] = max(chances[row + i] - top, WORST)
                if (i > 0 && cost[i] > any) any = cost[i]
            }
            cost[FIRST] = any
            cost[REST] = any
            for (i in 0 until size) {
                var best = on[i]
                var start = began[i]
                val own = label[i]
                val pay = if (own == FIRST) toll else 0f
                for (a in offset[i] until offset[i + 1]) {
                    val j = before[a]
                    if (j < 0) {
                        if (silence - pay > best) {
                            best = silence - pay
                            start = used
                        }
                    } else {
                        if (gap[j] - pay > best) {
                            best = gap[j] - pay
                            start = gapBegan[j]
                        }
                        if (on[j] - pay > best && (label[j] != own || own >= FIRST)) {
                            best = on[j] - pay
                            start = began[j]
                        }
                    }
                }
                fresh[i] = best + cost[own]
                anew[i] = start
            }
            val blank = cost[0]
            for (i in 0 until size) {
                if (on[i] >= gap[i]) {
                    gap[i] = on[i]
                    gapBegan[i] = began[i]
                    gapEnded[i] = used
                }
                gap[i] += blank
            }
            on = fresh.also { fresh = on }
            began = anew.also { anew = began }
            silence += blank
            loud[used] = any
            still[used++] = blank
        }
        val each = FloatArray(count + 1) { NEVER }
        val from = IntArray(count + 1)
        val to = IntArray(count + 1)
        for (i in finals.indices) {
            val spot = finals[i]
            val who = owner[i]
            if (on[spot] > each[who]) {
                each[who] = on[spot]
                from[who] = began[spot]
                to[who] = used
            }
            if (gap[spot] > each[who]) {
                each[who] = gap[spot]
                from[who] = gapBegan[spot]
                to[who] = gapEnded[spot]
            }
        }
        val before = beside(used) { loud[it] to still[it] }
        val after = beside(used) { loud[used - 1 - it] to still[used - 1 - it] }
        return Costs(each.copyOf(count), FloatArray(count) { before[from[it]] }, FloatArray(count) { after[used - to[it]] }, each[count], silence, used)
    }

    private fun beside(steps: Int, at: (Int) -> Pair<Float, Float>): FloatArray {
        val out = FloatArray(steps + 1) { NEVER }
        val on = FloatArray(SHORT) { NEVER }
        val gap = FloatArray(SHORT) { NEVER }
        var silence = 0f
        for (step in 0 until steps) {
            val (loud, still) = at(step)
            for (i in SHORT - 1 downTo 0) {
                val come = if (i == 0) silence else max(on[i - 1], gap[i - 1])
                val stay = if (i == SHORT - 1) max(on[i], gap[i]) else on[i]
                gap[i] = max(gap[i], on[i]) + still
                on[i] = max(stay, come) + loud
            }
            silence += still
            out[step + 1] = max(on[SHORT - 1], gap[SHORT - 1]) - silence
        }
        return out
    }

    private class Reach(private val draft: Draft) {
        private val seen = IntArray(draft.said.size)
        private var turn = 0

        fun of(from: IntArray): IntArray {
            turn++
            val out = Row()
            for (spot in from) if (seen[spot] != turn) {
                seen[spot] = turn
                out.add(spot)
            }
            var i = 0
            while (i < out.size) {
                val row = draft.free[out.all[i++]]
                for (j in 0 until row.size) if (seen[row.all[j]] != turn) {
                    seen[row.all[j]] = turn
                    out.add(row.all[j])
                }
            }
            return out.done().also { it.sort() }
        }
    }

    companion object {
        private const val NEVER = -1e9f
        private const val WORST = -6f
        private const val SURE_QUIET = -0.002f
        private const val ASK = "줘"
        private const val RIEUL = 8
        private const val TAILS = 2
        private const val PARTS = 6
        private const val ANYTHING = "*"
        private const val SHORT = 3
        private const val LONG = 8
        private const val CUT = 4
        private const val FIRST = KoreanSounds.COUNT
        private const val REST = FIRST + 1
        private const val LABELS = REST + 1
        private const val TOLL = 12.0
        private const val TENTHS = 10f
        private val CALL = listOf("헤이", "어니스트")
        private val ENDINGS = listOf("으로", "로", "을", "를", "이", "가", "은", "는", "요")

        fun of(saved: ByteArray): MoveGraph {
            val ints = ByteBuffer.wrap(saved).asIntBuffer()
            return MoveGraph(List(PARTS) { IntArray(ints.get()).also { ints.get(it) } })
        }

        private fun drawn(phrases: List<List<String>>, rules: JSONObject?, around: JSONObject?): List<IntArray> {
            val draft = Draft(rules, words(around?.optJSONArray("between")))
            val start = draft.maybe(draft.call(draft.spot()), words(around?.optJSONArray("lead")))
            val tail = words(around?.optJSONArray("tail"))
            val ends = HashMap<Int, Int>()
            fun finish(from: Int, index: Int) {
                var end = from
                val out = draft.spot()
                repeat(TAILS) {
                    draft.skip(end, out)
                    val next = draft.spot()
                    tail.forEach { draft.say(end, it, next) }
                    end = next
                }
                draft.skip(end, out)
                ends[out] = index
            }
            phrases.forEachIndexed { index, lines -> finish(draft.phrases(start, lines), index) }
            around?.optJSONArray("others")?.let { finish(draft.others(start, it), phrases.size) }
            val reach = Reach(draft)
            val number = HashMap<Key, Int>()
            val sets = ArrayList<IntArray>()
            val arcs = ArrayList<IntArray>()
            val done = ArrayList<IntArray>()
            fun state(set: IntArray): Int = number.getOrPut(Key(set)) { sets.add(set); sets.size - 1 }
            state(reach.of(intArrayOf(0)))
            var next = 0
            val split = Array(LABELS) { Row() }
            while (next < sets.size) {
                val set = sets[next++]
                split.forEach { it.size = 0 }
                val won = Row()
                for (spot in set) {
                    val row = draft.said[spot]
                    for (i in 0 until row.size step 2) split[row.all[i]].add(row.all[i + 1])
                    ends[spot]?.let { won.add(it) }
                }
                val out = Row()
                for (sound in split.indices) {
                    if (split[sound].size == 0) continue
                    out.add(sound)
                    out.add(state(reach.of(split[sound].done())))
                }
                arcs.add(out.done())
                done.add(won.done().also { it.sort() })
            }
            val kind = IntArray(sets.size) { -1 }
            val kinds = HashMap<Key, Int>()
            val rows = ArrayList<IntArray>()
            val wins = ArrayList<IntArray>()
            for (state in upward(arcs)) {
                val row = arcs[state].copyOf()
                for (i in 1 until row.size step 2) row[i] = kind[row[i]]
                kind[state] = kinds.getOrPut(Key(done[state] + intArrayOf(-1) + row)) {
                    rows.add(row)
                    wins.add(done[state])
                    rows.size - 1
                }
            }
            val node = HashMap<Long, Int>()
            val labels = Row()
            val into = Array(rows.size) { Row() }
            val sources = ArrayList<Row>()
            into[kind[0]].add(-1)
            for (from in rows.indices) {
                for (i in rows[from].indices step 2) {
                    val sound = rows[from][i]
                    val to = rows[from][i + 1]
                    val id = node.getOrPut(to.toLong() * LABELS + sound) {
                        labels.add(sound)
                        sources.add(Row())
                        into[to].add(labels.size - 1)
                        labels.size - 1
                    }
                    sources[id].add(from)
                }
            }
            val links = Row()
            val starts = Row()
            starts.add(0)
            for (row in sources) {
                for (i in 0 until row.size) for (j in 0 until into[row.all[i]].size) links.add(into[row.all[i]].all[j])
                starts.add(links.size)
            }
            val last = Row()
            val who = Row()
            for (to in rows.indices) for (win in wins[to]) for (j in 0 until into[to].size) {
                last.add(into[to].all[j])
                who.add(win)
            }
            return listOf(labels.done(), starts.done(), links.done(), last.done(), who.done(), intArrayOf(phrases.size, ((around?.optDouble("toll", TOLL) ?: TOLL) * TENTHS).toInt()))
        }

        private fun upward(arcs: List<IntArray>): IntArray {
            val out = Row()
            val seen = BooleanArray(arcs.size)
            val stack = Row()
            val at = IntArray(arcs.size)
            stack.add(0)
            seen[0] = true
            while (stack.size > 0) {
                val state = stack.all[stack.size - 1]
                val row = arcs[state]
                if (at[state] < row.size) {
                    val next = row[at[state] + 1]
                    at[state] += 2
                    if (!seen[next]) {
                        seen[next] = true
                        stack.add(next)
                    }
                } else {
                    out.add(state)
                    stack.size--
                }
            }
            return out.done()
        }

        private fun words(row: JSONArray?, empty: Boolean = false): List<String> =
            (0 until (row?.length() ?: 0)).map { row!!.optString(it) }.filter { empty || it.isNotEmpty() }

        private fun lists(rows: JSONArray?, empty: Boolean = false): List<Set<String>> =
            (0 until (rows?.length() ?: 0)).map { words(rows!!.optJSONArray(it), empty).toSet() }
    }
}
