package com.honestfamily.dashboard.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LogBookTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file: File get() = File(folder.root, "log/listening.jsonl")

    @Test
    fun `rows survive a restart and go out in order`() {
        LogBook(file).apply {
            add("a", 1, "start", mapOf("by" to "app"))
            add("b", 2, "mic", mapOf("to" to "phone", "why" to null))
        }
        val rows = LogBook(file).oldest(10)
        assertEquals(listOf("a", "b"), rows.map { it.getString("key") })
        assertEquals("app", rows[0].getJSONObject("detail").getString("by"))
        assertFalse(rows[1].getJSONObject("detail").has("why"))
    }

    @Test
    fun `sent rows are dropped and new ones stay`() {
        val book = LogBook(file)
        (1..5).forEach { book.add("k$it", it.toLong(), "alive", emptyMap()) }
        val sent = book.oldest(3).map { it.getString("key") }.toSet()
        book.add("k6", 6, "wake", emptyMap())
        book.drop(sent)
        assertEquals(listOf("k4", "k5", "k6"), book.oldest(10).map { it.getString("key") })
    }

    @Test
    fun `only the newest rows are kept`() {
        val book = LogBook(file, 20)
        (1..500).forEach { book.add("k$it", it.toLong(), "alive", emptyMap()) }
        assertTrue(book.size() in 20..120)
        assertEquals("k500", book.oldest(1_000).last().getString("key"))
        assertTrue(LogBook(file, 20).size() <= 120)
    }

    @Test
    fun `only short plain values are written`() {
        val book = LogBook(file)
        book.add("a", 1, "an event name that is too long", mapOf("text" to "가".repeat(500), "list" to listOf(1, 2), "ok" to true, "n" to 3))
        val row = book.oldest(1).single()
        assertEquals(20, row.getString("event").length)
        assertEquals(60, row.getJSONObject("detail").getString("text").length)
        assertFalse(row.getJSONObject("detail").has("list"))
        assertTrue(row.getJSONObject("detail").getBoolean("ok"))
    }

    @Test
    fun `a torn last line does not lose the rest`() {
        LogBook(file).add("a", 1, "start", emptyMap())
        file.appendText("{\"key\":\"b\",\"at\":")
        assertEquals(1, LogBook(file).oldest(10).size)
    }
}
