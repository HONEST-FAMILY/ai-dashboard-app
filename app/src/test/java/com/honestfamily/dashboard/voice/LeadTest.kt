package com.honestfamily.dashboard.voice

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class LeadTest {
    private var written = ShortArray(0)

    private fun lead(before: Int = 0) = Lead(ShortArray(before) { -1 }) { pcm, length -> written += pcm.copyOf(length) }

    private fun Lead.put(from: Int, count: Int) = put(ShortArray(count + 9) { ((from + it) % 30_000).toShort() }, count)

    @Test
    fun `nothing is written until someone speaks`() {
        val lead = lead()
        lead.put(0, 1_280)
        assertEquals(0, written.size)
        lead.open()
        lead.open()
        lead.put(1_280, 1_280)
        assertArrayEquals(ShortArray(2_560) { it.toShort() }, written)
    }

    @Test
    fun `a long silence before the words is left out`() {
        val lead = lead()
        repeat(50) { lead.put(it * 1_280, 1_280) }
        lead.open()
        assertEquals(Lead.KEEP, written.size)
        assertEquals((64_000 - 1) % 30_000, written.last().toInt())
    }

    @Test
    fun `the end of our own sound is kept only for words that were already going on`() {
        lead(before = 400).apply { put(0, 3_200) }.open()
        assertEquals(3_600, written.size)
        assertEquals(-1, written.first().toInt())
        written = ShortArray(0)
        lead(before = 400).apply { repeat(10) { put(it * 1_280, 1_280) } }.open()
        assertEquals(12_800, written.size)
        assertEquals(0, written.first().toInt())
    }
}
