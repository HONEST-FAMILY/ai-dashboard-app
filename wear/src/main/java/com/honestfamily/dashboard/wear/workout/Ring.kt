package com.honestfamily.dashboard.wear.workout

object Ring {
    private val TIMES = longArrayOf(0, 320, 110, 320, 110, 620)
    private val FORCE = intArrayOf(0, 255, 0, 255, 0, 255)
    private const val BREAK = 700L

    fun times(rounds: Int): LongArray =
        LongArray(TIMES.size * rounds) { at -> if (at > 0 && at % TIMES.size == 0) BREAK else TIMES[at % TIMES.size] }

    fun force(rounds: Int): IntArray = IntArray(FORCE.size * rounds) { at -> FORCE[at % FORCE.size] }
}
