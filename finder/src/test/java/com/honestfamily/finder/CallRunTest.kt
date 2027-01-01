package com.honestfamily.finder

import android.provider.CallLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallRunTest {
    private val start = 1_000_000_000L

    private fun CallRun.rang(at: Long, logged: List<Logged> = emptyList()) = rang(at, SON, logged)

    private fun CallRun.call(at: Long) = rang(at).ended()

    private fun missed(at: Long) = Logged(SON, at, CallLog.Calls.MISSED_TYPE)

    private fun refused(at: Long) = Logged(SON, at, CallLog.Calls.REJECTED_TYPE)

    @Test
    fun `one call is not enough and the second one is`() {
        val one = CallRun().rang(start)
        assertFalse(one.enough)
        assertTrue(one.ended().rang(start + 40_000).enough)
    }

    @Test
    fun `one call announced twice is still one call`() {
        val once = CallRun().rang(start).rang(start + 50).rang(start + 900)
        assertEquals(1, once.times.size)
        assertFalse(once.enough)
    }

    @Test
    fun `news of one short call that comes late is not a second call`() {
        val once = CallRun().rang(start).ended().rang(start + 1_500)
        assertEquals(1, once.times.size)
        assertEquals(start, once.last)
        assertTrue(once.ended().rang(start + 7_000).enough)
    }

    @Test
    fun `an answered call starts the count over even when its ringing is told late`() {
        val answered = CallRun().call(start).rang(start + 30_000).answered(start + 30_500)
        assertEquals(0, answered.times.size)
        assertEquals(0, answered.rang(start + 31_000).times.size)
        assertFalse(answered.rang(start + 60_000).enough)
    }

    @Test
    fun `calls far apart do not add up`() {
        assertFalse(CallRun().call(start).rang(start + CallRun.WINDOW_MS).enough)
        assertTrue(CallRun().call(start).rang(start + CallRun.WINDOW_MS - 1).enough)
        assertFalse(CallRun().call(start).call(start + 400_000).rang(start + 800_000).enough)
    }

    @Test
    fun `after the phone is found the count starts over but the same call is not counted again`() {
        val found = CallRun().call(start).rang(start + 30_000).forget(start + 31_000)
        assertFalse(found.enough)
        val again = found.ended().rang(start + 60_000)
        assertFalse(again.enough)
        assertTrue(again.ended().rang(start + 90_000).enough)
    }

    @Test
    fun `a call whose end was missed does not block the next ones`() {
        assertTrue(CallRun().rang(start).rang(start + 130_000).enough)
    }

    @Test
    fun `a clock set back does not break the count`() {
        val back = CallRun().call(start).rang(start - 3_600_000)
        assertEquals(1, back.times.size)
        assertTrue(back.ended().rang(start - 3_590_000).enough)
    }

    @Test
    fun `the count survives being written down`() {
        val kept = CallRun().call(start).rang(start + 30_000)
        val read = CallRun.of(kept.text())
        assertEquals(kept.times, read.times)
        assertEquals(kept.open, read.open)
        assertEquals(kept.last, read.last)
        assertEquals(start + 40_000, CallRun.of(kept.forget(start + 40_000).text()).since)
        listOf(null, "", "nonsense", "open", "open x").forEach {
            assertEquals("$it", 0, CallRun.of(it).times.size)
            assertFalse("$it", CallRun.of(it).open)
        }
    }

    @Test
    fun `a first call the app slept through is taken from the call list`() {
        assertTrue(CallRun().rang(start + 30_000, listOf(missed(start))).enough)
        assertFalse(CallRun().rang(start + 30_000).enough)
        assertFalse(CallRun().rang(start + CallRun.WINDOW_MS, listOf(missed(start))).enough)
    }

    @Test
    fun `the same call in the list and in the count is one call`() {
        val second = CallRun().call(start + 40).rang(start + 30_000, listOf(missed(start)))
        assertEquals(2, second.times.size)
    }

    @Test
    fun `a refused call means the phone is in the hand`() {
        val one = CallRun().call(start + 40)
        assertFalse(one.rang(start + 30_000, listOf(refused(start))).enough)
        assertFalse(one.rang(start + 30_000, listOf(missed(start - 60_000), refused(start))).enough)
        assertTrue(one.rang(start + 30_000, listOf(refused(start - 60_000), missed(start))).enough)
    }

    @Test
    fun `calls from before the phone was found stay out even if the list still has them`() {
        val found = CallRun().call(start).rang(start + 30_000).forget(start + 31_000).ended()
        val again = found.rang(start + 60_000, listOf(missed(start), missed(start + 30_000)))
        assertFalse(again.enough)
        assertTrue(again.ended().rang(start + 90_000, listOf(missed(start), missed(start + 30_000), missed(start + 60_000))).enough)
    }

    @Test
    fun `one call each from two people is not two calls`() {
        val one = CallRun().call(start)
        val other = one.rang(start + 20_000, DAUGHTER)
        assertFalse(other.enough)
        assertTrue(other.ended().rang(start + 40_000, DAUGHTER).enough)
        assertTrue(other.ended().rang(start + 40_000, listOf(missed(start))).enough)
    }

    @Test
    fun `another person calling while the last call is still open is a new call`() {
        assertEquals(start + 5_000, CallRun().rang(start).rang(start + 5_000, DAUGHTER).last)
    }

    @Test
    fun `text messages in the call list say nothing and talks do`() {
        assertFalse(Logged(SON, start, CallLog.Calls.INCOMING_TYPE, 0).telling)
        assertTrue(Logged(SON, start, CallLog.Calls.INCOMING_TYPE, 12).telling)
        assertTrue(missed(start).telling)
        assertTrue(refused(start).telling)
        val talked = Logged(SON, start + 10_000, CallLog.Calls.INCOMING_TYPE, 12)
        assertFalse(CallRun().call(start).rang(start + 60_000, listOf(missed(start), talked)).enough)
    }

    private companion object {
        const val SON = "01000001234"
        const val DAUGHTER = "01000005678"
    }
}
