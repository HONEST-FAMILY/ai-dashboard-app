package com.honestfamily.dashboard.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinePaceTest {
    private val pace = LinePace().apply { opened(0, ROOM) }
    private var now = 0L

    private fun run(ms: Long, step: () -> Long): List<Pair<Long, LineFault>> {
        val found = mutableListOf<Pair<Long, LineFault>>()
        val until = now + ms
        while (now < until) {
            now += step()
            pace.fault(BLOCK, now)?.let {
                found.add(now to it)
                pace.opened(now, ROOM)
            }
        }
        return found
    }

    @Test
    fun `a line in time is left alone for days`() {
        var count = 0
        assertTrue(run(3 * 24 * 3_600_000L) { if (++count % 125 == 0) 79 else 80 }.isEmpty())
        assertTrue(run(3 * 24 * 3_600_000L) { if (++count % 125 == 0) 81 else 80 }.isEmpty())
    }

    @Test
    fun `sound that waited in the buffer and comes at once is no fault`() {
        repeat(200) { time ->
            assertTrue(run(5_000) { 80 }.isEmpty())
            assertNull(pace.fault(BLOCK, now + ROOM).also { now += ROOM })
            repeat((ROOM / BLOCK).toInt() - 1) { assertNull("$time", pace.fault(BLOCK, now)) }
        }
    }

    @Test
    fun `a line that runs ahead of the clock is opened anew at once, then less and less often`() {
        val found = run(700_000) { 16 }
        assertTrue(found.all { it.second == LineFault.FAST })
        assertEquals(listOf(0L, 15L, 45L, 105L, 405L), found.map { it.first / 1_000 }.take(5))
    }

    @Test
    fun `half as fast again is found within seconds`() {
        val found = run(20_000) { 53 }
        assertEquals(LineFault.FAST, found.first().second)
        assertTrue("${found.first().first}", found.first().first in 5_000..8_000)
    }

    @Test
    fun `a line that lags behind the clock is opened anew`() {
        val found = run(60_000) { 160 }
        assertEquals(LineFault.SLOW, found.first().second)
        assertTrue("${found.first().first}", found.first().first in 20_000..30_000)
    }

    @Test
    fun `a minute in time makes it quick again`() {
        assertEquals(1, run(10_000) { 16 }.size)
        assertTrue(run(75_000) { 80 }.isEmpty())
        val began = now
        assertTrue(run(5_000) { 16 }.first().first - began < 1_500)
    }

    companion object {
        private const val BLOCK = 80L
        private const val ROOM = 2_000L
    }
}
