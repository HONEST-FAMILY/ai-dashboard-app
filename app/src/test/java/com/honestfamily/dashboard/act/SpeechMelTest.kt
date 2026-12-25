package com.honestfamily.dashboard.act

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechMelTest {
    private val sound = ShortArray(9_137) { (it.toLong() * it / 50 % 4001 - 2000).toInt().toShort() }
    private val bands = intArrayOf(0, 7, 23, 41, 60, 79)

    private fun row(mel: FloatArray, frame: Int) = FloatArray(bands.size) { mel[frame * SpeechMel.BANDS + bands[it]] }

    @Test
    fun `it gives the numbers the model learned from`() {
        val mel = SpeechMel().of(sound)
        assertEquals(57 * SpeechMel.BANDS, mel.size)
        assertArrayEquals(floatArrayOf(-4.95f, -14.1028f, -15.9424f, -15.9424f, -15.9424f, -15.8605f), row(mel, 0), 0.002f)
        assertArrayEquals(floatArrayOf(-10.7941f, -9.4956f, -2.4799f, -1.3175f, 0.1829f, 0.9697f), row(mel, 13), 0.002f)
        assertArrayEquals(floatArrayOf(-10.5531f, -7.2503f, 0.581f, -3.5874f, -0.3332f, 2.0411f), row(mel, 28), 0.002f)
        assertArrayEquals(floatArrayOf(-10.5798f, -7.2177f, -5.6289f, -1.4926f, -0.3215f, 2.5193f), row(mel, 55), 0.002f)
        assertArrayEquals(floatArrayOf(-9.3902f, -7.3114f, -5.7225f, -4.3506f, -1.3439f, 3.4438f), row(mel, 56), 0.002f)
    }

    @Test
    fun `a quiet voice and a loud voice look the same`() {
        val quiet = ShortArray(sound.size) { (sound[it] * 8).toShort() }
        assertArrayEquals(SpeechMel().of(sound), SpeechMel().of(quiet), 0.02f)
    }

    @Test
    fun `silence and very short sounds do not break it`() {
        assertEquals(100 * SpeechMel.BANDS, SpeechMel().of(ShortArray(16_000)).size)
        assertEquals(SpeechMel.BANDS, SpeechMel().of(ShortArray(100)).size)
    }
}
