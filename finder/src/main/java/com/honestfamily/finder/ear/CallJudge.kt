package com.honestfamily.finder.ear

import org.json.JSONObject

class CallJudge(rules: JSONObject) {
    private class Call(val to: Long, val at: Long)

    private val base = rules.getDouble("base").toFloat()
    private val weights = rules.getJSONObject("weights").let { all -> FloatArray(CallProof.NAMES.size) { all.optDouble(CallProof.NAMES[it], 0.0).toFloat() } }
    private val lead = rules.getDouble("lead").toFloat()
    private val limit = rules.getDouble("limit").toFloat()
    private val within = rules.getLong("withinMs")
    private var first: Call? = null
    private var rung = -1L

    fun score(facts: FloatArray): Float {
        if (facts[RIVAL] < lead) return CallLattice.NEVER
        var sum = base
        for (i in weights.indices) sum += weights[i] * facts[i]
        return sum
    }

    fun twice(score: Float, from: Long, to: Long, nowMs: Long): Boolean {
        if (score < limit || from <= rung) return false
        val before = first
        if (before != null && from <= before.to) return false
        if (before == null || nowMs - before.at > within) {
            first = Call(to, nowMs)
            return false
        }
        first = null
        rung = to
        return true
    }

    fun reset() {
        first = null
        rung = -1
    }

    private companion object {
        val RIVAL = CallProof.NAMES.indexOf("rival")
    }
}
