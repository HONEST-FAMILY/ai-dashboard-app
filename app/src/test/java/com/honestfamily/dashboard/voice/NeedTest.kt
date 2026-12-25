package com.honestfamily.dashboard.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class NeedTest {
    private fun of(vararg names: String, done: (String) -> Boolean = { false }) = Need.of(names.toList(), done)

    @Test
    fun `each thing to press has its own button`() {
        assertEquals(
            listOf(Need("messages", listOf("messages")), Need("recordings", listOf("recordings")), Need("voice")),
            of("messages", "recordings", "voice")
        )
        assertEquals(listOf(Need("credit")), of("credit", "credit", "later"))
        assertEquals(emptyList<Need>(), of())
    }

    @Test
    fun `what is already allowed is not asked again`() {
        assertEquals(listOf(Need("photos", listOf("photos"))), of("messages", "photos", "voice") { it != "photos" })
        assertEquals(emptyList<Need>(), of("calls") { true })
    }

    @Test
    fun `switches for doing things are apart from what may be read`() {
        assertEquals(listOf(Need("overlay"), Need("titles"), Need("alarms")), of("overlay", "titles", "alarms"))
        assertEquals(listOf(Need("calls", listOf("calls")), Need(Need.DIAL)), of("calls", Need.act("calls")))
        assertEquals(listOf(Need(Need.DIAL)), of("calls", Need.DIAL) { it == "calls" })
        assertEquals("overlay", Need.act("overlay"))
        assertEquals(Need("overlay"), Need.together(of("overlay", "titles")))
    }

    @Test
    fun `more than three are asked together`() {
        assertEquals(
            listOf(Need(Need.PHONE, listOf("contacts", "messages", "calls")), Need("voice")),
            of("contacts", "messages", "voice", "calls")
        )
        assertEquals(3, of("contacts", "messages", "calls", "voice", "credit", "cap").size)
    }

    @Test
    fun `a notification has room for one`() {
        assertEquals(Need("calls", listOf("calls")), Need.together(of("calls")))
        assertEquals(Need(Need.PHONE, listOf("calls", "recordings")), Need.together(of("calls", "recordings")))
        assertEquals(Need("calls", listOf("calls")), Need.together(of("calls", "voice")))
        assertEquals(Need("credit"), Need.together(of("credit", "calls")))
    }
}
