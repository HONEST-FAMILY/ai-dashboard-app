package com.honestfamily.dashboard.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class MicTestTest {
    @Test
    fun `a faulty microphone is told from one that did not open`() {
        assertEquals(MicTest.GOOD, MicTest.of(4_000, 4_200))
        assertEquals(MicTest.GOOD, MicTest.of(1_800, 4_200))
        assertEquals(MicTest.WEAK, MicTest.of(0, 4_200))
        assertEquals(MicTest.WEAK, MicTest.of(600, 4_200))
        assertEquals(MicTest.NOTHING_SAID, MicTest.of(300, 400))
        assertEquals(MicTest.NO_LINK, MicTest.failed(MicWhy.NO_LINK))
        assertEquals(MicTest.NO_LINK, MicTest.failed(MicWhy.REFUSED))
        assertEquals(MicTest.NO_LINK, MicTest.failed(null))
        assertEquals(MicTest.NO_SOUND, MicTest.failed(MicWhy.NO_SOUND))
        assertEquals(MicTest.NO_SOUND, MicTest.failed(MicWhy.WRONG_MIC))
    }
}
