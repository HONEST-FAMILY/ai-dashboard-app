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
    )

    private fun phone(why: MicWhy? = null) = MicWish(Mic.PHONE, why)

    @Test
    fun `phone in the pocket and earphones in - listens with the earphones`() {
        assertEquals(MicWish(Mic.EARPHONE), MicRule.forWaiting(pocket, now))
        assertNull(MicRule.checkAgainIn(pocket, now))
    }

    @Test
    fun `no earphones or screen on - listens with the phone and says why`() {
        assertEquals(phone(), MicRule.forWaiting(pocket.copy(earphone = false), now))
        assertEquals(phone(MicWhy.SCREEN), MicRule.forWaiting(pocket.copy(screenOn = true), now))
        assertEquals(phone(MicWhy.OTHER_APP), MicRule.forWaiting(pocket.copy(otherRecording = true), now))
    }

    @Test
    fun `while music or a workout timer plays the earphones stay free`() {
        val music = pocket.copy(mediaAt = now - 1_000)
        assertEquals(phone(MicWhy.MEDIA), MicRule.forWaiting(music, now))
        assertEquals(7_000L, MicRule.checkAgainIn(music, now))
        assertEquals(phone(MicWhy.WORKOUT), MicRule.forWaiting(pocket.copy(workoutAt = now - 60_000), now))
        assertEquals(MicWish(Mic.EARPHONE), MicRule.forWaiting(pocket.copy(workoutAt = now - 700_000), now))
    }

    @Test
    fun `a talk in the middle of music uses the earphones`() {
        assertEquals(MicWish(Mic.EARPHONE), MicRule.forTalking(pocket.copy(mediaAt = now)))
        assertEquals(phone(MicWhy.SCREEN), MicRule.forTalking(pocket.copy(screenOn = true)))
    }

    @Test
    fun `a call always comes first`() {
        assertEquals(MicWish(Mic.OFF, MicWhy.CALL), MicRule.forWaiting(pocket.copy(inCall = true), now))
        assertEquals(MicWish(Mic.OFF, MicWhy.CALL), MicRule.forTalking(pocket.copy(inCall = true)))
    }

    @Test
    fun `cars are not earphones`() {
        assertTrue(MicRule.isEarphone("Galaxy Buds3 Pro (A1B2)"))
        assertTrue(MicRule.isEarphone("민수의 버즈"))
        assertFalse(MicRule.isEarphone("GENESIS GV80"))
        assertFalse(MicRule.isEarphone("Hyundai"))
    }

    @Test
    fun `only what sits in the ear counts for secrets`() {
        listOf("Galaxy Buds3 Pro (A1B2)", "민수의 버즈", "AirPods Pro", "WH-1000XM5", "soundcore Liberty 4", "Beats Studio Buds").forEach {
            assertTrue(it, MicRule.onlyMine(it))
        }
        listOf("GENESIS GV80", "Hyundai", "Bose SoundLink Mini", "soundcore 3", "Beats Pill", "Jabra Speak 510", "EarFun UBOOM", "QCY Speaker", "거실 스피커").forEach {
            assertFalse(it, MicRule.onlyMine(it))
        }
        assertTrue(MicRule.isEarphone("Bose QC Headset"))
        assertTrue(MicRule.isEarphone("Jabra Elite 8"))
    }
}
