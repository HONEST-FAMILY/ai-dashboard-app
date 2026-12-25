package com.honestfamily.dashboard.act

import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min

class MoveLimits(json: JSONObject) {
    class Choice(val index: Int, val sure: Boolean)

    private class Line(json: JSONObject) {
        private val cost = json.getDouble("cost").toFloat()
        private val share = json.getDouble("share").toFloat()
        private val gap = json.getDouble("gap").toFloat()

        fun holds(best: Float, left: Float, ahead: Float) = best > -cost && left < share && ahead > gap
    }

    private val least = json.optDouble("least", 0.0).toFloat()
    private val sure = Line(json.getJSONObject("sure"))
    private val near = Line(json.getJSONObject("near"))

    fun choose(costs: List<Float>, other: Float, silence: Float): Choice? {
        if (-silence < least) return null
        val best = costs.max()
        val next = max(costs.filter { it < best - SAME }.maxOrNull() ?: -FAR, other)
        val left = best / min(silence, -LITTLE)
        val ahead = best - next
        return when {
            sure.holds(best, left, ahead) -> Choice(costs.indexOf(best), true)
            near.holds(best, left, ahead) -> Choice(costs.indexOf(best), false)
            else -> null
        }
    }

    private companion object {
        const val SAME = 1e-4f
        const val LITTLE = 0.01f
        const val FAR = 1e9f
    }
}
