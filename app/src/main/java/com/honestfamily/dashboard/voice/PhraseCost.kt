package com.honestfamily.dashboard.voice

class PhraseCost(private val sounds: Int, private val floor: Float = FLOOR, private val skip: Float = SKIP) {
    class Match(val cost: Float, val from: Int, val to: Int)

    private val width = sounds + 1

    fun of(costs: FloatArray, steps: Int): Match {
        val at = FloatArray(sounds) { NEVER }
        val rest = FloatArray(sounds) { NEVER }
        val atFrom = IntArray(sounds)
        val restFrom = IntArray(sounds)
        var best = Match(NEVER, 0, 0)
        for (step in 0 until steps) {
            val row = step * width
            val gap = maxOf(costs[row + sounds], floor)
            var before = NEVER
            var beforeFrom = 0
            var beforeRest = NEVER
            var beforeRestFrom = 0
            var twoBefore = NEVER
            var twoBeforeFrom = 0
            var twoBeforeRest = NEVER
            var twoBeforeRestFrom = 0
            for (i in 0 until sounds) {
                val now = at[i]
                val nowFrom = atFrom[i]
                val nowRest = rest[i]
                val nowRestFrom = restFrom[i]
                var value = now
                var from = nowFrom
                if (i == 0) {
                    if (value < 0f) {
                        value = 0f
                        from = step
                    }
                } else {
                    if (beforeRest > value) {
                        value = beforeRest
                        from = beforeRestFrom
                    }
                    if (before > value) {
                        value = before
                        from = beforeFrom
                    }
                    if (i > 1) {
                        if (twoBefore + skip > value) {
                            value = twoBefore + skip
                            from = twoBeforeFrom
                        }
                        if (twoBeforeRest + skip > value) {
                            value = twoBeforeRest + skip
                            from = twoBeforeRestFrom
                        }
                    } else if (value < skip) {
                        value = skip
                        from = step
                    }
                }
                at[i] = value + maxOf(costs[row + i], floor)
                atFrom[i] = from
                if (now >= nowRest) {
                    rest[i] = now + gap
                    restFrom[i] = nowFrom
                } else {
                    rest[i] = nowRest + gap
                }
                twoBefore = before
                twoBeforeFrom = beforeFrom
                twoBeforeRest = beforeRest
                twoBeforeRestFrom = beforeRestFrom
                before = now
                beforeFrom = nowFrom
                beforeRest = nowRest
                beforeRestFrom = nowRestFrom
            }
            val last = sounds - 1
            if (at[last] > best.cost) best = Match(at[last], atFrom[last], step)
        }
        return best
    }

    companion object {
        const val FLOOR = -6f
        const val SKIP = -4f
        private const val NEVER = -1e9f
    }
}
