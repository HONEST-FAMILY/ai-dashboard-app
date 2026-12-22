package com.honestfamily.dashboard.voice

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class SoundTest {
    private fun wav(samples: ShortArray, rate: Int, extra: Boolean): ByteArray {
        val list = if (extra) 8 + 6 else 0
        val out = ByteBuffer.allocate(44 + list + samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        out.put("RIFF".toByteArray()).putInt(36 + list + samples.size * 2).put("WAVE".toByteArray())
        out.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
        if (extra) out.put("LIST".toByteArray()).putInt(6).put(ByteArray(6))
        out.put("data".toByteArray()).putInt(samples.size * 2)
        samples.forEach { out.putShort(it) }
        return out.array()
    }

    @Test
    fun `reads plain and annotated files`() {
        val samples = shortArrayOf(0, 1, -1, 32_767, -32_768)
        listOf(false, true).forEach {
            val sound = Sound.wav(wav(samples, 24_000, it))!!
            assertEquals(24_000, sound.rate)
            assertArrayEquals(samples, sound.samples)
        }
    }

    @Test
    fun `anything else is refused`() {
        assertNull(Sound.wav(ByteArray(10)))
        assertNull(Sound.wav("<html>no speech</html>".padEnd(80).toByteArray()))
    }

    @Test
    fun `every reply the talk uses is in the app`() {
        val folder = listOf("src/main/assets/voice/replies", "app/src/main/assets/voice/replies").map { File(it) }.first { it.isDirectory }
        listOf("ready", "again", "working", "created", "added", "failed", "more_failed", "saved_offline", "cancelled", "which_project", "nothing").forEach {
            val sound = Sound.wav(File(folder, "$it.wav").readBytes())!!
            assertEquals(24_000, sound.rate)
            assertEquals(true, sound.ms in 700..7_000)
        }
    }
}
