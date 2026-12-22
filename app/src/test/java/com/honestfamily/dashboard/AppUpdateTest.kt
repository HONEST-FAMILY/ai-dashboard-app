package com.honestfamily.dashboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppUpdateTest {
    @Test
    fun `reads the published version`() {
        val version = AppUpdate.parse("""{"phone": {"code": 24, "name": "4.1"}, "watch": {"code": 101, "name": "2.1"}}""")!!
        assertEquals(24, version.code)
        assertEquals("4.1", version.name)
    }

    @Test
    fun `a wrong answer is no version`() {
        assertNull(AppUpdate.parse("<html>Not Found</html>"))
        assertNull(AppUpdate.parse("{}"))
    }
}
