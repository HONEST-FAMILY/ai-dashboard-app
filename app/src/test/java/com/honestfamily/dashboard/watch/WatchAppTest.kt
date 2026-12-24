package com.honestfamily.dashboard.watch

import com.honestfamily.dashboard.AppUpdate.Version
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchAppTest {
    private val told = mapOf("wrist" to Version(101, "2.1"), "drawer" to Version(103, "2.3"))

    @Test
    fun `no watch is no version`() {
        assertNull(WatchApp.pick(emptyList(), told) { true })
    }

    @Test
    fun `a watch says its own version`() {
        assertEquals(Version(101, "2.1"), WatchApp.pick(listOf("wrist"), told) { false })
        assertEquals(Version(101, "2.1"), WatchApp.pick(listOf("drawer", "wrist"), told) { false })
        assertEquals(Version(103, "2.3"), WatchApp.pick(listOf("other", "drawer"), told) { true })
    }

    @Test
    fun `a silent watch has the version before it could tell`() {
        assertEquals(WatchApp.SILENT, WatchApp.pick(listOf("other"), told) { true })
        assertEquals(100, WatchApp.SILENT.code)
    }

    @Test
    fun `a silent watch without our app is no version`() {
        assertNull(WatchApp.pick(listOf("other"), told) { false })
    }

    @Test
    fun `reads whether the workout has begun`() {
        assertTrue(WatchApp.trains("""{"success": true, "data": {"setup_needed": false, "program": {}}}"""))
        assertFalse(WatchApp.trains("""{"success": true, "data": {"setup_needed": true}}"""))
        assertFalse(WatchApp.trains("""{"success": true, "data": {}}"""))
        assertFalse(WatchApp.trains(null))
    }
}
