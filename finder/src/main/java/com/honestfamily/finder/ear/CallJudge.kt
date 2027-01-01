package com.honestfamily.finder.ear

import org.json.JSONObject

class CallJudge(rules: JSONObject) {
    private class Near(val from: Long, val to: Long, val at: Long)

    private val base = rules.getDouble("base").toFloat()
    private val weights = rules.getJSONObject("weights").let { all -> FloatArray(CallProof.NAMES.size) { all.optDouble(CallProof.NAMES[it], 0.0).toFloat() } }
    private val lead = rules.getDouble("lead").toFloat()
    private val clear = rules.getDouble("clear").toFloat()
    private val weak = rules.getDouble("weak").toFloat()
    private val within = rules.getLong("withinMs")
    private var near: Near? = null
    private var rung = -1L

    fun score(facts: FloatArray): Float {
        if (facts[RIVAL] < lead) return CallLattice.NEVER
        var sum = base
        for (i in weights.indices) sum += weights[i] * facts[i]
        return sum
    }

    fun judge(score: Float, from: Long, to: Long, nowMs: Long): Kind? {
        if (score < weak || from <= rung) return null
        if (score >= clear) return ring(Kind.CLEAR, to)
        val before = near
        if (before != null && nowMs - before.at <= within && from > before.to) return ring(Kind.AGAIN, to)
        if (before == null || from > before.to) near = Near(from, to, nowMs)
        return null
    }

    fun reset() {
        near = null
        rung = -1
    }

    private fun ring(kind: Kind, to: Long): Kind {
        near = null
        rung = to
        return kind
    }

    private companion object {
        val RIVAL = CallProof.NAMES.indexOf("rival")
    }
}
