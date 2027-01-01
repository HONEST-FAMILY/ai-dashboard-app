package com.honestfamily.finder.ear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.random.Random

class CallEarTest {
    private val room = Random(7)

    @Before
    fun `this computer can run the models`() = assumeTrue(
        try {
            Onnx.environment
            true
        } catch (e: Throwable) {
            false
        }
    )

    private fun sound(name: String): ShortArray {
        val bytes = File("src/test/java/com/honestfamily/finder/ear/$name.pcm").readBytes()
        return ShortArray(bytes.size / 2).also { ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(it) }
    }

    private fun quiet(seconds: Double): ShortArray = ShortArray((seconds * CallEar.RATE).toInt())

    private fun hear(ear: CallEar, pcm: ShortArray, block: Int): List<Heard> {
        val noisy = ShortArray(pcm.size) { (pcm[it] + room.nextInt(-6, 7)).toShort() }
        return noisy.toList().chunked(block).mapIndexedNotNull { i, piece -> ear.accept(piece.toShortArray(), piece.size, (i + 1L) * block / 16) }
    }

    private fun ear() = CallEar { File("src/main/assets", it).readBytes() }

    @Test
    fun `a call in a quiet room rings once, whatever the block size`() = ear().use { ear ->
        for (block in listOf(1_280, 2_560, 777)) {
            ear.reset()
            val heard = hear(ear, quiet(2.0) + sound("call") + quiet(1.5), block)
            assertEquals("block $block", 1, heard.size)
            assertEquals(Kind.CLEAR, heard[0].kind)
        }
    }

    @Test
    fun `asking where it was bought does not ring`() = ear().use { assertEquals(0, hear(it, quiet(2.0) + sound("other") + quiet(1.5), 2_560).size) }

    @Test
    fun `a silent room does not ring`() = ear().use { assertEquals(0, hear(it, quiet(10.0), 2_560).size) }

    @Test
    fun `it still hears after a pause in the microphone`() = ear().use { ear ->
        assertEquals(0, hear(ear, quiet(1.0) + sound("call").copyOf(9_000), 1_280).size)
        ear.reset()
        assertNotNull(hear(ear, quiet(2.0) + sound("call") + quiet(1.5), 1_280).firstOrNull())
        assertNull(hear(ear, quiet(2.0), 1_280).firstOrNull())
    }
}
