package com.honestfamily.finder.ear

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class TapeTest {
    @Test
    fun `only the last sounds are kept and each keeps its place`() {
        val tape = Tape(10)
        tape.put(ShortArray(25) { it.toShort() }, 0, 25)
        assertEquals(25, tape.count)
        assertEquals(15, tape.first)
        assertArrayEquals(shortArrayOf(18, 19, 20), tape.piece(18, 21))
        assertArrayEquals(shortArrayOf(15, 16), tape.piece(3, 17))
        assertArrayEquals(shortArrayOf(24), tape.piece(24, 99))
        tape.clear()
        assertEquals(0, tape.piece(0, 5).size)
    }
}
