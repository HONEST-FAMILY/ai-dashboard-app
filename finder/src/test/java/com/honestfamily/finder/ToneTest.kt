package com.honestfamily.finder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

class ToneTest {
    private val wav = File("src/main/res/raw/here.wav").readBytes()
    private val head = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)

    @Test
    fun `the file is what the player expects`() {
        assertEquals("data", String(wav, 36, 4))
        assertEquals(1, head.getShort(22).toInt())
        assertEquals(Tone.RATE, head.getInt(24))
        assertEquals(16, head.getShort(34).toInt())
        assertEquals(wav.size - 44, head.getInt(40))
        assertEquals((wav.size - 44) / 2, Tone.samples(wav).size)
    }

    @Test
    fun `it is loud from start to end and repeats without a click`() {
        val samples = Tone.samples(wav)
        assertTrue(loudness(samples) > -8.0)
        assertTrue(samples.maxOf { abs(it.toInt()) } <= 32_500)
        assertTrue(abs(samples.first() - samples.last()) < 1_500)
    }

    private fun loudness(samples: ShortArray): Double = 20 * log10(sqrt(samples.sumOf { it.toDouble() * it } / samples.size) / 32_768)
}
