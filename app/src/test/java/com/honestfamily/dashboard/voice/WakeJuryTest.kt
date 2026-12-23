package com.honestfamily.dashboard.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executor

class WakeJuryTest {
    private class Later : Executor {
        val jobs = ArrayDeque<Runnable>()

        override fun execute(job: Runnable) {
            jobs.addLast(job)
        }

        fun run() = jobs.removeFirst().run()
    }

    private val asked = mutableListOf<Pair<Int, Int>>()
    private val passed = mutableListOf<Pair<String, List<String>>>()
    private val dropped = mutableListOf<Pair<String, WakeVerdict>>()
    private var checks = mapOf<Int, Float>()
    private var limit = 0.5f

    private fun jury(worker: Executor) = WakeJury<String>(
        worker,
        { _, sound, turn ->
            asked.add(turn to sound[0].toInt())
            val check = checks[turn] ?: 0f
            WakeVerdict(if (check >= limit) null else SkipWhy.STRICT, check = check)
        },
        { call, _, others -> passed.add(call to others) },
        { call, verdict -> dropped.add(call to verdict) },
    )

    private fun sound(value: Int) = shortArrayOf(value.toShort())

    @Test
    fun `a clear call wakes at once and nothing more is asked`() {
        checks = mapOf(0 to 0.9f)
        val jury = jury { it.run() }
        jury.open(Mic.PHONE, "one", sound(1), 3)
        repeat(5) { jury.hear(Mic.PHONE) { sound(9) } }
        assertEquals(listOf("one" to emptyList<String>()), passed)
        assertEquals(listOf(0 to 1), asked)
        assertTrue(dropped.isEmpty())
    }

    @Test
    fun `a call whose end comes later wakes on a later block`() {
        checks = mapOf(0 to 0.2f, 1 to 0.4f, 2 to 0.8f)
        val jury = jury { it.run() }
        jury.open(Mic.PHONE, "one", sound(1), 3)
        for (n in 2..6) jury.hear(Mic.PHONE) { sound(n) }
        assertEquals(1, passed.size)
        assertEquals(listOf(0 to 1, 1 to 2, 2 to 3), asked)
    }

    @Test
    fun `it is dropped once, only after every block said no`() {
        checks = mapOf(0 to 0.1f, 1 to 0.45f, 2 to 0.2f, 3 to 0.05f)
        val jury = jury { it.run() }
        jury.open(Mic.PHONE, "one", sound(1), 3)
        jury.hear(Mic.PHONE) { sound(2) }
        jury.hear(Mic.PHONE) { sound(3) }
        assertTrue(dropped.isEmpty())
        repeat(4) { jury.hear(Mic.PHONE) { sound(4) } }
        assertEquals(1, dropped.size)
        assertEquals(0.45f, dropped[0].second.check!!, 0f)
        assertEquals(SkipWhy.STRICT, dropped[0].second.why)
        assertEquals(4, asked.size)
        assertTrue(passed.isEmpty())
    }

    @Test
    fun `with nothing more to ask one no is enough`() {
        val jury = jury { it.run() }
        jury.open(Mic.PHONE, "one", sound(1), 0)
        assertEquals(1, dropped.size)
        assertEquals(1, asked.size)
    }

    @Test
    fun `a slow check skips blocks but still hears the last one`() {
        checks = mapOf(3 to 0.9f)
        val worker = Later()
        val jury = jury(worker)
        jury.open(Mic.PHONE, "one", sound(1), 3)
        for (n in 2..4) jury.hear(Mic.PHONE) { sound(n) }
        assertEquals(1, worker.jobs.size)
        worker.run()
        assertEquals(1, worker.jobs.size)
        worker.run()
        assertEquals(listOf(0 to 1, 3 to 4), asked)
        assertEquals(1, passed.size)
        assertTrue(worker.jobs.isEmpty())
    }

    @Test
    fun `when both microphones hear it, one yes is enough`() {
        checks = mapOf(0 to 0.9f)
        val worker = Later()
        val jury = jury(worker)
        jury.open(Mic.PHONE, "phone", sound(1), 2)
        jury.open(Mic.EARPHONE, "earphone", sound(2), 2)
        worker.run()
        assertEquals(listOf("phone" to listOf("earphone")), passed)
        assertTrue(dropped.isEmpty())
        assertTrue(worker.jobs.isEmpty())
        jury.hear(Mic.EARPHONE) { sound(3) }
        assertTrue(worker.jobs.isEmpty())
    }

    @Test
    fun `one microphone can say no while the other says yes`() {
        val worker = Later()
        val jury = jury(worker)
        jury.open(Mic.PHONE, "phone", sound(1), 0)
        jury.open(Mic.EARPHONE, "earphone", sound(2), 1)
        worker.run()
        assertEquals(1, dropped.size)
        worker.run()
        checks = mapOf(1 to 0.9f)
        jury.hear(Mic.EARPHONE) { sound(3) }
        worker.run()
        assertEquals(listOf("earphone" to emptyList<String>()), passed)
    }

    @Test
    fun `what was cleared meanwhile changes nothing`() {
        checks = mapOf(0 to 0.9f)
        val worker = Later()
        val jury = jury(worker)
        jury.open(Mic.PHONE, "one", sound(1), 2)
        jury.clear()
        worker.run()
        assertTrue(passed.isEmpty() && dropped.isEmpty())
        jury.open(Mic.PHONE, "two", sound(5), 2)
        worker.run()
        assertEquals("two", passed.single().first)
    }
}
