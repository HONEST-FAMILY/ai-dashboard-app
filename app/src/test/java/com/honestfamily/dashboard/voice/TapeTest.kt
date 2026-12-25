package com.honestfamily.dashboard.voice

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class TapeTest {
    private val tape = Tape(100)

    private fun put(from: Int, count: Int, now: Long = 0) = tape.put(ShortArray(count + 5) { (from + it).toShort() }, count, now)

    private fun numbers(from: Int, to: Int) = ShortArray(to - from) { (from + it).toShort() }

    @Test
    fun `sound comes back by its place`() {
        put(0, 30)
        put(30, 30)
        assertEquals(60L, tape.end)
        assertArrayEquals(numbers(0, 60), tape.since(0))
        assertArrayEquals(numbers(25, 60), tape.since(25))
        assertArrayEquals(numbers(25, 40), tape.since(25, 40))
    }

    @Test
    fun `only the last part is kept`() {
        repeat(9) { put(it * 30, 30) }
        assertEquals(270L, tape.end)
        assertArrayEquals(numbers(170, 270), tape.since(0))
        assertArrayEquals(numbers(200, 270), tape.since(200))
        put(270, 250)
        assertArrayEquals(numbers(420, 520), tape.since(300))
    }

    @Test
    fun `nothing is given before the first sound or after the last one`() {
        assertEquals(0, tape.since(0).size)
        put(0, 30)
        assertEquals(0, tape.since(30).size)
        assertEquals(0, tape.since(90).size)
        assertEquals(0, tape.since(20, 10).size)
        assertArrayEquals(numbers(0, 30), tape.since(-50))
    }

    @Test
    fun `a place and a time stand for each other`() {
        val long = Tape()
        long.put(ShortArray(48_000), 48_000, 10_000)
        assertEquals(9_000L, long.timeOf(32_000))
        assertEquals(32_000L, long.placeAt(9_000))
        assertEquals(0L, long.placeAt(1_000))
        assertEquals(48_000L, long.placeAt(12_000))
        long.put(ShortArray(1_280), 1_280, 10_080)
        assertEquals(32_000L, long.placeAt(9_000))
    }

    @Test
    fun `the same moment is found on the tape of the other microphone`() {
        val phone = Tape().apply { put(ShortArray(16_000), 16_000, 5_000) }
        val earphone = Tape().apply { put(ShortArray(8_000), 8_000, 5_040) }
        val call = 12_000L
        assertEquals(4_750L, phone.timeOf(call))
        assertEquals(8_000L - 290 * 16, earphone.placeAt(phone.timeOf(call)))
    }
}
