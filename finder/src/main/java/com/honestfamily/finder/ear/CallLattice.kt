package com.honestfamily.finder.ear

import org.json.JSONObject
import kotlin.math.max

class CallLattice(private val graph: CallGraph, rules: JSONObject) {
    private val reward = rules.getDouble("reward").toFloat()
    private val worst = rules.getDouble("worst").toFloat()
    private val rest = rules.getInt("rest")
    private val size = graph.size
    private val final = BooleanArray(size).also { marks -> graph.last.forEach { marks[it] = true } }
    private val cost = FloatArray(KoreanSounds.COUNT)
    private var on = FloatArray(size)
    private var gap = FloatArray(size)
    private var still = IntArray(size)
    private var onFrom = IntArray(size)
    private var gapFrom = IntArray(size)
    private var nextOn = FloatArray(size)
    private var nextGap = FloatArray(size)
    private var nextStill = IntArray(size)
    private var nextOnFrom = IntArray(size)
    private var nextGapFrom = IntArray(size)

    var score = NEVER
        private set
    var spot = -1
        private set
    var from = 0
        private set

    init {
        clear()
    }

    fun clear() {
        on.fill(NEVER)
        gap.fill(NEVER)
        still.fill(0)
    }

    fun advance(chances: FloatArray, row: Int, step: Int, cameOn: IntArray? = null, cameGap: IntArray? = null, at: Int = 0) {
        read(chances, row)
        val blank = cost[0]
        score = NEVER
        spot = -1
        for (i in 0 until size) {
            val own = graph.sound[i]
            var most = on[i]
            var came = i * 2
            var start = onFrom[i]
            for (a in graph.offset[i] until graph.offset[i + 1]) {
                val j = graph.before[a]
                if (j < 0) {
                    if (reward > most) {
                        most = reward
                        came = FRESH
                        start = step
                    }
                    continue
                }
                if (gap[j] + reward > most) {
                    most = gap[j] + reward
                    came = j * 2 + 1
                    start = gapFrom[j]
                }
                if (on[j] + reward > most && graph.sound[j] != own) {
                    most = on[j] + reward
                    came = j * 2
                    start = onFrom[j]
                }
            }
            nextOn[i] = most + price(i)
            nextOnFrom[i] = start
            cameOn?.set(at + i, came)
            if (on[i] >= gap[i] || still[i] >= rest) {
                nextGap[i] = on[i] + blank
                nextGapFrom[i] = onFrom[i]
                nextStill[i] = 1
                cameGap?.set(at + i, i * 2)
            } else {
                nextGap[i] = gap[i] + blank
                nextGapFrom[i] = gapFrom[i]
                nextStill[i] = still[i] + 1
                cameGap?.set(at + i, i * 2 + 1)
            }
            if (final[i] && nextOn[i] > score) {
                score = nextOn[i]
                spot = i
                from = start
            }
        }
        on = nextOn.also { nextOn = on }
        gap = nextGap.also { nextGap = gap }
        still = nextStill.also { nextStill = still }
        onFrom = nextOnFrom.also { nextOnFrom = onFrom }
        gapFrom = nextGapFrom.also { nextGapFrom = gapFrom }
    }

    fun paid(chances: FloatArray, row: Int, spot: Int, sounding: Boolean): Float {
        read(chances, row)
        return if (sounding) price(spot) else cost[0]
    }

    private fun price(spot: Int): Float {
        val other = graph.loose[spot]
        val own = cost[graph.sound[spot]]
        return if (other < 0) own else max(own, cost[other])
    }

    private fun read(chances: FloatArray, row: Int) {
        val at = row * KoreanSounds.COUNT
        var top = chances[at]
        for (i in 1 until KoreanSounds.COUNT) if (chances[at + i] > top) top = chances[at + i]
        for (i in 0 until KoreanSounds.COUNT) cost[i] = max(chances[at + i] - top, worst)
    }

    companion object {
        const val NEVER = -1e9f
        const val FRESH = -1
    }
}
