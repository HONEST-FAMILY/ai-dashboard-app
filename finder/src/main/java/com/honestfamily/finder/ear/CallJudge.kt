package com.honestfamily.finder.ear

import org.json.JSONObject

class CallJudge(limits: JSONObject) {
    private class Near(val from: Long, val to: Long, val at: Long)

    private val clear = limits.getDouble("clear").toFloat()
    private val weak = limits.getDouble("weak").toFloat()
    private val within = limits.getLong("withinMs")
    private var near: Near? = null

    fun judge(score: Float, from: Long, to: Long, nowMs: Long): Kind? {
        if (score >= clear) {
            near = null
            return Kind.CLEAR
        }
        if (score < weak) return null
        val before = near
        if (before != null && nowMs - before.at <= within && from > before.to) {
            near = null
            return Kind.AGAIN
        }
        if (before == null || from > before.to) near = Near(from, to, nowMs)
        return null
    }

    fun reset() {
        near = null
    }
}
