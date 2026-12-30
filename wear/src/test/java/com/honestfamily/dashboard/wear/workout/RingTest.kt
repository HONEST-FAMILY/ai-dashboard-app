package com.honestfamily.dashboard.wear.workout

import org.junit.Assert.assertEquals
import org.junit.Test

class RingTest {
    @Test
    fun oneRoundIsTheEndOfTheTimer() {
        assertEquals(listOf(0L, 320L, 110L, 320L, 110L, 620L), Ring.times(1).toList())
        assertEquals(listOf(0, 255, 0, 255, 0, 255), Ring.force(1).toList())
    }

    @Test
    fun moreRoundsRepeatItWithABreakBetween() {
        val times = Ring.times(3).toList()
        val force = Ring.force(3).toList()
        assertEquals(18, times.size)
        assertEquals(times.size, force.size)
        assertEquals(listOf(700L, 320L, 110L, 320L, 110L, 620L), times.subList(6, 12))
        assertEquals(times.subList(6, 12), times.subList(12, 18))
        assertEquals(9, force.count { it == 255 })
        assertEquals(5_840L, times.sum())
        force.forEachIndexed { at, one -> assertEquals(if (at % 2 == 0) 0 else 255, one) }
    }
}
