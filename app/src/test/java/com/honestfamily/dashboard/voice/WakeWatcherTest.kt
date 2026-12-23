package com.honestfamily.dashboard.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class WakeWatcherTest {
    private class FakeScorer : WakeScorer {
        var fed = 0
        var resets = 0
        var next = 0f

        override fun accept(pcm: ShortArray, length: Int, onScore: (Float) -> Unit) {
            fed += length
            repeat(length / 1_280) { onScore(next) }
        }

        override fun reset() {
            resets++
        }
    }

    private val quiet = ShortArray(1_280) { if (it % 2 == 0) 6 else -6 }
    private val loud = ShortArray(1_280) { (sin(it * 2 * PI * 220 / 16_000) * 3_000).toInt().toShort() }

    @Test
    fun `a quiet room costs no work`() {
        val scorer = FakeScorer()
        val watcher = WakeWatcher(scorer, WakeDecider(0.7f))
        repeat(200) { assertFalse(watcher.accept(quiet, quiet.size)) }
        assertEquals(0, scorer.fed)
    }

    @Test
    fun `the first sound also brings the two seconds before it`() {
        val scorer = FakeScorer()
        val watcher = WakeWatcher(scorer, WakeDecider(0.7f))
        repeat(50) { watcher.accept(quiet, quiet.size) }
        watcher.accept(loud, loud.size)
        assertEquals(1, scorer.resets)
        assertEquals(32_000 + 1_280, scorer.fed)
        watcher.accept(loud, loud.size)
        assertEquals(32_000 + 2_560, scorer.fed)
    }

    @Test
    fun `it goes back to rest after three quiet seconds`() {
        val scorer = FakeScorer()
        val watcher = WakeWatcher(scorer, WakeDecider(0.7f))
        watcher.accept(loud, loud.size)
        repeat(37) { watcher.accept(quiet, quiet.size) }
        assertTrue(watcher.awake)
        repeat(2) { watcher.accept(quiet, quiet.size) }
        assertFalse(watcher.awake)
        val fed = scorer.fed
        watcher.accept(quiet, quiet.size)
        assertEquals(fed, scorer.fed)
    }

    @Test
    fun `it answers once for one call`() {
        val scorer = FakeScorer().apply { next = 0.95f }
        val watcher = WakeWatcher(scorer, WakeDecider(0.7f, 2, 25))
        val heard = (0 until 20).count { watcher.accept(loud, loud.size) }
        assertEquals(1, heard)
    }

    @Test
    fun `it is stricter only while it is told to be`() {
        val scorer = FakeScorer().apply { next = 0.5f }
        val watcher = WakeWatcher(scorer, WakeDecider(0.36f, 2, 25))
        watcher.strict = true
        val missed = (0 until 20).count {
            assertFalse(watcher.accept(loud, loud.size))
            watcher.missed > 0
        }
        assertTrue(missed in 1..3)
        assertEquals(0.5f, watcher.level, 0.001f)
        scorer.next = 0.9f
        assertEquals(1, (0 until 3).count { watcher.accept(loud, loud.size) })
        watcher.reset()
        watcher.strict = false
        scorer.next = 0.5f
        assertEquals(1, (0 until 20).count { watcher.accept(loud, loud.size) })
    }

    @Test
    fun `it keeps the last three seconds for a second look`() {
        val watcher = WakeWatcher(FakeScorer(), WakeDecider(0.7f))
        repeat(50) { watcher.accept(quiet, quiet.size) }
        watcher.accept(loud, loud.size)
        val lately = watcher.lately()
        assertEquals(48_000, lately.size)
        assertEquals(loud.toList(), lately.takeLast(1_280))
        assertEquals(quiet.toList(), lately.take(1_280))
        watcher.reset()
        assertEquals(0, watcher.lately().size)
    }

    @Test
    fun `it remembers how loud the call was`() {
        val watcher = WakeWatcher(FakeScorer(), WakeDecider(0.7f))
        repeat(30) { watcher.accept(quiet, quiet.size) }
        assertTrue(watcher.loudestSecond() < 10)
        repeat(12) { watcher.accept(loud, loud.size) }
        repeat(10) { watcher.accept(quiet, quiet.size) }
        assertTrue("${watcher.loudestSecond()}", watcher.loudestSecond() in 2_000.0..2_200.0)
        repeat(25) { watcher.accept(quiet, quiet.size) }
        assertTrue(watcher.loudestSecond() < 10)
    }
}
