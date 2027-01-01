package com.honestfamily.finder

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GivenTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val letter = """[{"name":"아들","number":"01000001234"},{"name":"010-0000-5678","number":"01000005678"}]"""

    private fun bytes(size: Int, fill: ByteBuffer.() -> Unit): ByteArray =
        ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN).apply(fill).array()

    private fun note(mark: Int, body: ByteArray) = bytes(12 + body.size) { putLong(4L + body.size).putInt(mark).put(body) }

    private fun apk(vararg notes: ByteArray, magic: String = "APK Sig Block 42"): File {
        val front = ByteArray(5_000) { it.toByte() }
        val inside = notes.fold(ByteArray(0)) { all, one -> all + one }
        val size = inside.size + 24L
        val block = bytes(inside.size + 32) { putLong(size).put(inside).putLong(size).put(magic.toByteArray()) }
        val list = ByteArray(300) { 7 }
        val end = bytes(22) { putInt(0x06054b50).putInt(0).putInt(0).putInt(list.size).putInt(front.size + block.size).putShort(0) }
        return folder.newFile().apply { writeBytes(front + block + list + end) }
    }

    @Test
    fun `the family put into the file comes out as it went in`() {
        val apk = apk(note(0x7109871a, ByteArray(1_500) { 1 }), note(Given.MARK, letter.toByteArray()), note(0x42726577, ByteArray(900)))
        assertEquals(letter, Given.letter(apk))
        assertEquals(listOf("아들" to "01000001234", "010-0000-5678" to "01000005678"), Family.read(Given.letter(apk)).map { it.name to it.number })
    }

    @Test
    fun `a file nobody put a family into has none`() {
        assertNull(Given.letter(apk(note(0x7109871a, ByteArray(1_500)), note(0x42726577, ByteArray(900)))))
        assertNull(Given.letter(apk(note(Given.MARK, letter.toByteArray()), magic = "APK Sig Block 41")))
        assertEquals(0, Family.read(null).size)
    }
}
