package com.honestfamily.finder.ear

import org.json.JSONObject

class CallScout(graph: CallGraph, rules: JSONObject) {
    class Hint(val score: Float, val from: Int, val to: Int)

    private val lattice = CallLattice(graph, rules)
    private var next = 0

    fun hear(chances: FloatArray, first: Int, from: Int, to: Int): Hint? {
        if (first + from != next) lattice.clear()
        var score = CallLattice.NEVER
        var start = 0
        var end = -1
        for (row in from until to) {
            lattice.advance(chances, row, first + row)
            if (lattice.score > score) {
                score = lattice.score
                start = lattice.from
                end = first + row
            }
        }
        next = first + to
        return if (end < 0) null else Hint(score, start, end)
    }

    fun reset() {
        lattice.clear()
        next = 0
    }
}
