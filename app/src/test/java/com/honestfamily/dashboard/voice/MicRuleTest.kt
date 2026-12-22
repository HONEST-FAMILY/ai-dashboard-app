package com.honestfamily.dashboard.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MicRuleTest {
    private val now = 10_000_000L
    private val long = now - 3_600_000L
    private val pocket = Surroundings(
        inCall = false,
        earphone = true,
        screenOn = false,
        otherRecording = false,
        mediaAt = long,
        workoutAt = long,
        earphoneFailedAt = long,
    )

    @Test
    fun `phone in the pocket and earphones in - listens with the earphones`() {
        assertEquals(Mic.EARPHONE, MicRule.forWaiting(pocket, now))
        assertNull(MicRule.checkAgainIn(pocket, now))
    }

    @Test
    fun `no earphones or screen on - listens with the phone`() {
        assertEquals(Mic.PHONE, MicRule.forWaiting(pocket.copy(earphone = false), now))
        assertEquals(Mic.PHONE, MicRule.forWaiting(pocket.copy(screenOn = true), now))
        assertEquals(Mic.PHONE, MicRule.forWaiting(pocket.copy(otherRecording = true), now))
    }

    @Test
    fun `while music or a workout timer plays the earphones stay free`() {
        val music = pocket.copy(mediaAt = now - 1_000)
        assertEquals(Mic.PHONE, MicRule.forWaiting(music, now))
        assertEquals(7_000L, MicRule.checkAgainIn(music, now))
        assertEquals(Mic.PHONE, MicRule.forWaiting(pocket.copy(workoutAt = now - 60_000), now))
        assertEquals(Mic.EARPHONE, MicRule.forWaiting(pocket.copy(workoutAt = now - 700_000), now))
    }

    @Test
    fun `an order in the middle of music uses the earphones`() {
        assertEquals(Mic.EARPHONE, MicRule.forTalking(pocket.copy(mediaAt = now), now))
        assertEquals(Mic.PHONE, MicRule.forTalking(pocket.copy(screenOn = true), now))
    }

    @Test
    fun `a call always comes first`() {
        assertEquals(Mic.OFF, MicRule.forWaiting(pocket.copy(inCall = true), now))
        assertEquals(Mic.OFF, MicRule.forTalking(pocket.copy(inCall = true), now))
    }

    @Test
    fun `after a failed connection it tries again later`() {
        val failed = pocket.copy(earphoneFailedAt = now - 10_000)
        assertEquals(Mic.PHONE, MicRule.forWaiting(failed, now))
        assertEquals(MicRule.RETRY_MS - 10_000, MicRule.checkAgainIn(failed, now))
    }

    @Test
    fun `cars are not earphones`() {
        assertTrue(MicRule.isEarphone("Galaxy Buds3 Pro (A1B2)"))
        assertTrue(MicRule.isEarphone("형준의 버즈"))
        assertFalse(MicRule.isEarphone("GENESIS GV80"))
        assertFalse(MicRule.isEarphone("Hyundai"))
    }
}
