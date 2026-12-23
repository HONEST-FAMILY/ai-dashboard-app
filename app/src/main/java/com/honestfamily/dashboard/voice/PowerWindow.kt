package com.honestfamily.dashboard.voice

class PowerWindow(size: Int) {
    private val powers = DoubleArray(size)
    private var next = 0

    fun push(power: Double): Double {
        powers[next] = power
        next = (next + 1) % powers.size
        return powers.average()
    }

    fun loudest(size: Int): Double = (0..powers.size - size).maxOf { from ->
        (from until from + size).sumOf { powers[(next + it) % powers.size] } / size
    }

    fun clear() = powers.fill(0.0)
}
