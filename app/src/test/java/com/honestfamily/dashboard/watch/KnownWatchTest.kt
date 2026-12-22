package com.honestfamily.dashboard.watch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KnownWatchTest {
    @Test
    fun comesBackAsItWasWritten() {
        val watch = KnownWatch("adb-R5-abcdef", "대표 워치", "192.168.0.12", 40799, 101, 1_798_000_000_000)
        assertEquals(watch, KnownWatch.parse(watch.json()))
    }

    @Test
    fun brokenNotesAreIgnored() {
        for (text in listOf(null, "", "{", "[]", "{\"name\":\"워치\"}")) assertNull(KnownWatch.parse(text))
    }
}
