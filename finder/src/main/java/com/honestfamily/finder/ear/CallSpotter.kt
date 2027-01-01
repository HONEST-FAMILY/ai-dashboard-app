package com.honestfamily.finder.ear

import org.json.JSONObject

class CallSpotter(private val graph: CallGraph, rules: JSONObject) {
    class Find(val phrase: Int, val score: Float, val from: Int, val to: Int, val spots: IntArray, val steps: IntArray, val costs: FloatArray)

    private val lattice = CallLattice(graph, rules)
    private val size = graph.size

    fun best(chances: FloatArray): Find? {
        val steps = chances.size / KoreanSounds.COUNT
        val cameOn = IntArray(steps * size)
        val cameGap = IntArray(steps * size)
        var top = CallLattice.NEVER
        var end = -1
        var last = -1
        lattice.clear()
        for (step in 0 until steps) {
            lattice.advance(chances, step, step, cameOn, cameGap, step * size)
            if (lattice.score > top) {
                top = lattice.score
                end = step
                last = lattice.spot
            }
        }
        return if (last < 0) null else walk(chances, cameOn, cameGap, top, end, last)
    }

    private fun walk(chances: FloatArray, cameOn: IntArray, cameGap: IntArray, score: Float, end: Int, last: Int): Find {
        val spots = ArrayList<Int>()
        val times = ArrayList<Int>()
        val costs = ArrayList<Float>()
        var step = end
        var state = last * 2
        var paid = 0f
        while (true) {
            val spot = state / 2
            val sounding = state % 2 == 0
            paid += lattice.paid(chances, step, spot, sounding)
            val came = if (sounding) cameOn[step * size + spot] else cameGap[step * size + spot]
            if (sounding && came != state) {
                spots.add(spot)
                times.add(step)
                costs.add(paid)
                paid = 0f
            }
            if (came == CallLattice.FRESH) break
            state = came
            step--
        }
        spots.reverse()
        times.reverse()
        costs.reverse()
        return Find(graph.owner[graph.last.indexOf(last)], score, step, end, spots.toIntArray(), times.toIntArray(), costs.toFloatArray())
    }
}
