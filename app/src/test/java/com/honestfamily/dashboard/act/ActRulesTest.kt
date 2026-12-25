package com.honestfamily.dashboard.act

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActRulesTest {
    @Test
    fun `volume moves by a share of the steps`() {
        assertEquals(9, Loud.aim(7, 0, 15, 15, null))
        assertEquals(5, Loud.aim(7, 0, 15, -15, null))
        assertEquals(8, Loud.aim(7, 0, 15, 1, null))
        assertEquals(6, Loud.aim(7, 0, 15, -1, null))
        assertEquals(15, Loud.aim(14, 0, 15, 30, null))
        assertEquals(0, Loud.aim(1, 0, 15, -30, null))
        assertEquals(98, Loud.aim(75, 0, 150, 15, null))
        assertEquals(7, Loud.aim(7, 0, 15, null, null))
        assertEquals(7, Loud.aim(7, 0, 15, 0, null))
    }

    @Test
    fun `volume goes to a share of the whole`() {
        assertEquals(8, Loud.aim(3, 0, 15, null, 50))
        assertEquals(15, Loud.aim(3, 0, 15, null, 100))
        assertEquals(15, Loud.aim(3, 0, 15, null, 900))
        assertEquals(0, Loud.aim(3, 0, 15, null, 0))
        assertEquals(1, Loud.aim(9, 0, 15, null, 2))
        assertEquals(1, Loud.aim(9, 1, 15, null, 0))
    }

    @Test
    fun `emergency and paid numbers are never dialled`() {
        listOf("112", "119", "1 1 9", "02-112", "031-119", "111", "118", "911", "060-700-1234", "+82-60-700-1234").forEach {
            assertTrue(it, Dial.refused(Dial.number(it)!!))
        }
        listOf("010-1234-1119", "02-112-1190", "031-1190-119", "+82 10-1234-5678", "1588-1234", "114", "070-1190-1190").forEach {
            assertFalse(it, Dial.refused(Dial.number(it)!!))
        }
    }

    @Test
    fun `only a plain number is dialled`() {
        assertEquals("01012345678", Dial.number("010-1234-5678"))
        assertEquals("+821012345678", Dial.number("+82 (10) 1234.5678"))
        listOf("*21*01012345678#", "*#06#", "010-1234-5678,,1", "010-1234-5678;ext=1", "", "12", "엄마", "010+1234", "1234567890123456").forEach { assertNull(it, Dial.number(it)) }
    }

    @Test
    fun `music goes on after next and stays off after stop`() {
        assertEquals("play", Mend.press("next", before = true, sounding = false))
        assertEquals("play", Mend.press("previous", before = true, sounding = false))
        assertEquals("play", Mend.press("play", before = false, sounding = false))
        assertNull(Mend.press("next", before = true, sounding = true))
        assertNull(Mend.press("next", before = false, sounding = false))
        assertEquals("pause", Mend.press("pause", before = true, sounding = true))
        assertEquals("pause", Mend.press("stop", before = true, sounding = true))
        assertNull(Mend.press("pause", before = true, sounding = false))
        assertNull(Mend.press("volume", before = true, sounding = false))
    }

    @Test
    fun `notices are not read when access was given only for song titles`() {
        assertFalse(NoticeUse.mayRead(collecting = false, titlesOnly = true))
        assertTrue(NoticeUse.mayRead(collecting = true, titlesOnly = true))
        assertTrue(NoticeUse.mayRead(collecting = false, titlesOnly = false))
        assertTrue(NoticeUse.mayRead(collecting = true, titlesOnly = false))
    }

    @Test
    fun `an empty place in an order is not read as a word`() {
        val row = JSONObject("""{"app":null,"key":" next ","by":10}""")
        assertEquals("", row.text("app"))
        assertEquals("", row.text("gone"))
        assertEquals("next", row.text("key"))
        assertEquals("10", row.text("by"))
    }
}
