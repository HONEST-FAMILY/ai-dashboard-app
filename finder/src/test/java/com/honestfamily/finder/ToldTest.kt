package com.honestfamily.finder

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToldTest {
    private val told = Told()

    @Test
    fun `the very first call counts at once`() = assertTrue(told.first(SON, 0))

    @Test
    fun `one call announced again and again is one call`() {
        told.first(SON, 1_000)
        listOf(1_050L, 1_900L, 60_000L).forEach { assertFalse("$it", told.first(SON, it)) }
    }

    @Test
    fun `the next call counts again once the last one is over`() {
        told.first(SON, 1_000)
        told.over()
        assertTrue(told.first(SON, 4_000))
    }

    @Test
    fun `another person calling is another call`() {
        told.first(SON, 1_000)
        assertTrue(told.first(DAUGHTER, 2_000))
        assertFalse(told.first(DAUGHTER, 2_100))
    }

    @Test
    fun `a call whose end was never told does not block the next one`() {
        told.first(SON, 1_000)
        assertTrue(told.first(SON, 121_000))
    }

    private companion object {
        const val SON = "01000001234"
        const val DAUGHTER = "01000005678"
    }
}
