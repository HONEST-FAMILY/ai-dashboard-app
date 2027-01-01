package com.honestfamily.finder.ear

import kotlin.math.max

class CallSpotter(private val graph: CallGraph, private val reward: Float, private val worst: Float, private val rest: Int) {
    class Find(val phrase: Int, val score: Float, val from: Int, val to: Int, val spots: IntArray, val steps: IntArray, val costs: FloatArray)

    private val size = graph.size
    private val final = BooleanArray(size).also { marks -> graph.last.forEach { marks[it] = true } }
    private var on = FloatArray(size)
    private var gap = FloatArray(size)
    private var freshOn = FloatArray(size)
    private var freshGap = FloatArray(size)
    private var still = IntArray(size)
    private var freshStill = IntArray(size)
    private val cost = FloatArray(KoreanSounds.COUNT)

    fun best(chances: FloatArray): Find? {
        val steps = chances.size / KoreanSounds.COUNT
        val cameOn = IntArray(steps * size)
        val cameGap = IntArray(steps * size)
        on.fill(NEVER)
        gap.fill(NEVER)
        var top = NEVER
        var topStep = -1
        var topSpot = -1
        for (step in 0 until steps) {
            read(chances, step)
            val blank = cost[0]
            for (i in 0 until size) {
                val own = graph.sound[i]
                var most = on[i]
                var came = i * 2
                for (a in graph.offset[i] until graph.offset[i + 1]) {
                    val j = graph.before[a]
                    if (j < 0) {
                        if (reward > most) {
                            most = reward
                            came = FRESH
                        }
                        continue
                    }
                    if (gap[j] + reward > most) {
                        most = gap[j] + reward
                        came = j * 2 + 1
                    }
                    if (on[j] + reward > most && graph.sound[j] != own) {
                        most = on[j] + reward
                        came = j * 2
                    }
                }
                val other = graph.loose[i]
                freshOn[i] = most + if (other < 0) cost[own] else max(cost[own], cost[other])
                cameOn[step * size + i] = came
                if (on[i] >= gap[i] || still[i] >= rest) {
                    freshGap[i] = on[i] + blank
                    freshStill[i] = 1
                    cameGap[step * size + i] = i * 2
                } else {
                    freshGap[i] = gap[i] + blank
                    freshStill[i] = still[i] + 1
                    cameGap[step * size + i] = i * 2 + 1
                }
                if (final[i] && freshOn[i] > top) {
                    top = freshOn[i]
                    topStep = step
                    topSpot = i
                }
            }
            on = freshOn.also { freshOn = on }
            gap = freshGap.also { freshGap = gap }
            still = freshStill.also { freshStill = still }
        }
        return if (topSpot < 0) null else walk(chances, cameOn, cameGap, top, topStep, topSpot)
    }

    private fun read(chances: FloatArray, step: Int) {
        val row = step * KoreanSounds.COUNT
        var top = chances[row]
        for (i in 1 until KoreanSounds.COUNT) if (chances[row + i] > top) top = chances[row + i]
        for (i in 0 until KoreanSounds.COUNT) cost[i] = max(chances[row + i] - top, worst)
    }

    private fun walk(chances: FloatArray, cameOn: IntArray, cameGap: IntArray, score: Float, end: Int, last: Int): Find {
        val spots = ArrayList<Int>()
        val times = ArrayList<Int>()
        val costs = ArrayList<Float>()
        var step = end
        var state = last * 2
        var paid = 0f
        while (true) {
            read(chances, step)
            val spot = state / 2
            val sounding = state % 2 == 0
            val other = graph.loose[spot]
            paid += if (!sounding) cost[0] else if (other < 0) cost[graph.sound[spot]] else max(cost[graph.sound[spot]], cost[other])
            val came = if (sounding) cameOn[step * size + spot] else cameGap[step * size + spot]
            if (sounding && came != state) {
                spots.add(spot)
                times.add(step)
                costs.add(paid)
                paid = 0f
            }
            if (came == FRESH) break
            state = came
            step--
        }
        spots.reverse()
        times.reverse()
        costs.reverse()
        return Find(graph.owner[graph.last.indexOf(last)], score, step, end, spots.toIntArray(), times.toIntArray(), costs.toFloatArray())
    }

    private companion object {
        const val NEVER = -1e9f
        const val FRESH = -1
    }
}
