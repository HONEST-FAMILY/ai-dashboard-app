package com.honestfamily.dashboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateTest {
    private val watch = AppUpdate.Version(101, "2.1")

    @Test
    fun `reads the published version`() {
        val newest = AppUpdate.parse("""{"phone": {"code": 24, "name": "4.1"}, "watch": {"code": 101, "name": "2.1"}}""")!!
        assertEquals(AppUpdate.Version(24, "4.1"), newest.phone)
        assertEquals(watch, newest.watch)
    }

    @Test
    fun `the watch may be missing`() {
        val newest = AppUpdate.parse("""{"phone": {"code": 24, "name": "4.1"}}""")!!
        assertEquals(24, newest.phone.code)
        assertNull(newest.watch)
        assertNull(AppUpdate.parse("""{"phone": {"code": 24, "name": "4.1"}, "watch": null}""")!!.watch)
    }

    @Test
    fun `a wrong answer is no version`() {
        assertNull(AppUpdate.parse("<html>Not Found</html>"))
        assertNull(AppUpdate.parse("{}"))
        assertNull(AppUpdate.parse("""{"watch": {"code": 101, "name": "2.1"}}"""))
    }

    @Test
    fun `tells only what is newer than the installed one`() {
        assertTrue(AppUpdate.due(watch, 100, 0))
        assertFalse(AppUpdate.due(watch, 101, 0))
        assertFalse(AppUpdate.due(watch, 102, 0))
    }

    @Test
    fun `tells each version once`() {
        assertFalse(AppUpdate.due(watch, 100, 101))
        assertTrue(AppUpdate.due(AppUpdate.Version(102, "2.2"), 100, 101))
        assertTrue(AppUpdate.due(AppUpdate.Version(102, "2.2"), 101, 101))
    }
}
