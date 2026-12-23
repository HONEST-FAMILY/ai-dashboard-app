package com.honestfamily.dashboard.voice

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

class ProfileBookTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file: File get() = File(folder.root, "own/voice-profile.json")

    private fun voice(seed: Int) = VoicePrint.unit(FloatArray(VoicePrint.SIZE) { ((it * 37 + seed) % 101 - 50) / 7f })!!

    @Test
    fun `it stays after a restart until it is erased`() {
        ProfileBook(file).save(Profile(voice(3)))
        assertArrayEquals(voice(3), ProfileBook(file).read()!!.voice, 0f)
        assertNull(ProfileBook(file).read()!!.call)
        ProfileBook(file).erase()
        assertNull(ProfileBook(file).read())
        assertFalse(file.exists())
    }

    @Test
    fun `learning again replaces it`() {
        ProfileBook(file).save(Profile(voice(3)))
        ProfileBook(file).save(Profile(voice(8), voice(9)))
        val kept = ProfileBook(file).read()!!
        assertArrayEquals(voice(8), kept.voice, 0f)
        assertArrayEquals(voice(9), kept.call, 0f)
        assertEquals(listOf("voice-profile.json"), file.parentFile!!.list()!!.toList())
    }

    @Test
    fun `numbers of another model are thrown away`() {
        ProfileBook(file, "older").save(Profile(voice(3)))
        assertNull(ProfileBook(file).read())
        assertFalse(file.exists())
    }

    @Test
    fun `a broken file counts as not learned`() {
        listOf("", "{", """{"model":"${ProfileBook.MODEL}","values":[1,2]}""", """{"model":"${ProfileBook.MODEL}","values":[${List(192) { 0 }.joinToString()}]}""").forEach {
            file.parentFile!!.mkdirs()
            file.writeText(it)
            assertNull(ProfileBook(file).read())
            assertFalse(file.exists())
        }
    }

    @Test
    fun `the model name belongs to the model in the app`() {
        val model = File("src/main/assets/voice/print/voiceprint.onnx").readBytes()
        val mark = MessageDigest.getInstance("SHA-256").digest(model).joinToString("") { "%02x".format(it) }
        assertEquals("voiceprint-1-${mark.take(8)}", ProfileBook.MODEL)
    }
}
