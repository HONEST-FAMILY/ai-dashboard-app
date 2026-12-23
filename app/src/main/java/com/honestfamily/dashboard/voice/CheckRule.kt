package com.honestfamily.dashboard.voice

import org.json.JSONObject
import kotlin.math.exp
import kotlin.math.ln

class CheckRule(
    val again: Int,
    val agreeMs: Long,
    private val trust: Float,
    private val phrase: Float,
    private val call: Float,
    private val score: Float,
    private val bias: Float,
    private val limits: Map<String, Float>,
    private val aloud: Float,
    private val calm: Float,
    private val soon: Float,
    private val near: Float,
    val soonMs: LongRange,
    private val sure: Float,
    private val alone: Map<String, Float>,
    private val aloneCalm: Float,
    val voice: VoiceLift?,
) {
    class VoiceLift(private val from: Float, private val to: Float, private val usual: Float, private val aloud: Float) {
        fun most(playingAloud: Boolean): Float = if (playingAloud) aloud else usual

        fun of(likeness: Float, playingAloud: Boolean): Float = most(playingAloud) * ((likeness - from) / (to - from)).coerceIn(0f, 1f)
    }

    fun weigh(reading: WakeReading, level: Float): Float =
        phrase * maxOf(reading.phrase, LEAST) + call * reading.call.coerceIn(-MOST, MOST) + score * odds(level) + bias

    fun limit(sensitivity: String, playingAloud: Boolean, calming: Boolean, calledAgain: Boolean): Float {
        var limit = limits[sensitivity] ?: limits.getValue(NORMAL)
        if (playingAloud) limit += aloud
        if (calming) limit += calm
        if (calledAgain) limit -= soon
        return limit
    }

    fun trusts(level: Float): Boolean = level >= trust

    fun nearly(weight: Float, limit: Float): Boolean = weight >= limit - near

    fun sure(weight: Float): Boolean = weight >= sure

    fun alone(sensitivity: String, calming: Boolean): Float {
        val limit = alone[sensitivity] ?: alone.getValue(NORMAL)
        return if (calming) maxOf(limit, aloneCalm) else limit
    }

    fun chance(weight: Float): Float = 1f / (1f + exp(limits.getValue(NORMAL) - weight))

    private fun odds(level: Float): Float {
        val held = level.coerceIn(SMALL, 1f - SMALL)
        return ln(held / (1f - held))
    }

    companion object {
        const val NORMAL = "normal"
        private const val LEAST = -25f
        private const val MOST = 12f
        private const val SMALL = 0.001f

        fun of(json: JSONObject): CheckRule {
            val mix = json.getJSONObject("mix")
            val shift = json.getJSONObject("shift")
            val soon = json.getJSONObject("soon")
            val alone = json.getJSONObject("alone")
            return CheckRule(
                again = json.getInt("again"),
                agreeMs = json.getLong("agreeMs"),
                trust = json.number("trust"),
                phrase = mix.number("phrase"),
                call = mix.number("call"),
                score = mix.number("score"),
                bias = mix.number("bias"),
                limits = levels(json.getJSONObject("limits")),
                aloud = shift.number("aloud"),
                calm = shift.number("calm"),
                soon = soon.number("lower"),
                near = soon.number("near"),
                soonMs = soon.getLong("fromMs")..soon.getLong("toMs"),
                sure = json.number("sure"),
                alone = levels(alone),
                aloneCalm = alone.number("calm"),
                voice = json.optJSONObject("voice")?.let {
                    VoiceLift(it.number("from"), it.number("to"), it.number("most"), it.number("aloud"))
                },
            )
        }

        private fun levels(json: JSONObject) = listOf("low", NORMAL, "high").associateWith { json.number(it) }

        private fun JSONObject.number(name: String): Float = getDouble(name).toFloat()
    }
}
