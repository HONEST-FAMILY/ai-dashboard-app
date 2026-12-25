package com.honestfamily.dashboard.voice

import org.json.JSONObject
import kotlin.math.sqrt

class CheckedGuard(
    private val rule: CheckRule,
    load: () -> WakeReader?,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
    private val sensitivity: () -> String,
) : WakeGuard {
    private class Look(val at: Long, val weight: Float)

    private val reader = lazy {
        try {
            load()
        } catch (e: Exception) {
            null
        }
    }
    private val looks = HashMap<Mic, Look>()
    private var nearAt: Long? = null
    private var earlierAt: Long? = null

    override val again: Int get() = rule.again

    fun ready(): Boolean = reader.value != null

    override fun judge(call: WakeCall): WakeVerdict {
        val reading = try {
            reader.value?.read(call.sound)
        } catch (e: Exception) {
            null
        } ?: return alone(call)
        val now = clock()
        val trusted = rule.trusts(call.score)
        val limit = rule.limit(sensitivity(), call.playing.aloud, call.calm, calledAgain(now))
        var weight = agreed(call.mic, now, rule.weigh(reading, call.score))
        var like: Float? = null
        if (weight < limit && !trusted) {
            like = likeness(call, reading, weight, limit)
            if (like != null) weight += rule.voice!!.of(like, call.playing.aloud)
        }
        if (weight >= limit || trusted) {
            looks.clear()
            nearAt = null
            earlierAt = null
            return WakeVerdict(null, like, rule.chance(weight), trusted || rule.sure(weight), reading.to)
        }
        if (rule.nearly(weight, limit)) nearAt = now
        return WakeVerdict(if (call.calm) SkipWhy.CALM_DOWN else SkipWhy.STRICT, like, rule.chance(weight), false)
    }

    override fun close() {
        if (reader.isInitialized()) reader.value?.close()
    }

    private fun agreed(mic: Mic, now: Long, weight: Float): Float {
        val before = looks.put(mic, Look(now, weight))
        if (rule.agreeMs == 0L) return weight
        return if (before != null && now - before.at <= rule.agreeMs) minOf(before.weight, weight) else NEVER
    }

    private fun calledAgain(now: Long): Boolean {
        nearAt?.let {
            if (now - it >= rule.soonMs.first) {
                earlierAt = it
                nearAt = null
            }
        }
        return now - (earlierAt ?: return false) in rule.soonMs
    }

    private fun alone(call: WakeCall): WakeVerdict {
        val pass = call.score >= rule.alone(sensitivity(), call.calm)
        return WakeVerdict(if (pass) null else if (call.calm) SkipWhy.CALM_DOWN else SkipWhy.STRICT)
    }

    private fun likeness(call: WakeCall, reading: WakeReading, weight: Float, limit: Float): Float? {
        val lift = rule.voice ?: return null
        val mine = call.owner?.let { it.call ?: it.voice } ?: return null
        if (weight + lift.most(call.playing.aloud) < limit) return null
        val from = ((reading.from - EDGE) * RATE).toInt().coerceIn(0, call.sound.size)
        val to = ((reading.to + EDGE) * RATE).toInt().coerceIn(from, call.sound.size)
        if (to - from < LEAST) return null
        val voice = try {
            call.print(call.sound.copyOfRange(from, to))
        } catch (e: Exception) {
            null
        } ?: return null
        return alike(voice, mine)
    }

    companion object {
        private const val RATE = 16_000f
        private const val EDGE = 0.05f
        private const val LEAST = 8_000
        private const val NEVER = -1e6f

        fun of(rule: String, model: () -> ByteArray, sensitivity: () -> String) =
            CheckedGuard(CheckRule.of(JSONObject(rule)), { WakeCheck(model()) }, sensitivity = sensitivity)

        private fun alike(a: FloatArray, b: FloatArray): Float {
            var dot = 0f
            var left = 0f
            var right = 0f
            for (i in a.indices) {
                dot += a[i] * b[i]
                left += a[i] * a[i]
                right += b[i] * b[i]
            }
            val size = sqrt(left * right)
            return if (size > 0) dot / size else 0f
        }
    }
}
