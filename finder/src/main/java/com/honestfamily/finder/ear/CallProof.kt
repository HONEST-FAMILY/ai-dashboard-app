package com.honestfamily.finder.ear

import org.json.JSONObject

class CallProof(private val phrases: CallGraph, others: CallGraph, rules: JSONObject) {
    class Facts(val phrase: Int, val from: Int, val to: Int, val path: IntArray, val values: FloatArray)

    private val wanted = CallSpotter(phrases, rules)
    private val rivals = CallSpotter(others, rules)

    fun of(look: SoundModel.Look, hint: Float): Facts? {
        val find = wanted.best(look.chances) ?: return null
        val rival = rivals.best(look.chances)?.score ?: 0f
        val sounds = find.spots.size
        var call = CallLattice.NEVER
        for (step in (find.to - BEFORE).coerceAtLeast(0)..(find.to + AFTER).coerceAtMost(look.steps - 1)) call = maxOf(call, look.calls[step])
        return Facts(find.phrase, find.from, find.to, find.spots, floatArrayOf(find.score, find.costs.sum() / sounds, weakest(find), find.score - rival, call, hint, sounds.toFloat(), (find.to - find.from).toFloat() / sounds))
    }

    private fun weakest(find: CallSpotter.Find): Float = find.spots.indices.groupBy { phrases.part[find.spots[it]] }.values.minOf { part -> part.sumOf { find.costs[it].toDouble() } / part.size }.toFloat()

    companion object {
        val NAMES = listOf("spot", "fit", "weakest", "rival", "call", "hint", "sounds", "pace")
        private const val BEFORE = 12
        private const val AFTER = 20
    }
}
