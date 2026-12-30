package com.honestfamily.dashboard.wear.workout

import org.junit.Assert.assertEquals
import org.junit.Test

class LinkTest {
    @Test
    fun tellsWhetherThePhoneOrTheInternetIsMissing() {
        assertEquals("폰과 끊김" to "폰 블루투스나 와이파이", Link(offline = true, apart = true).run { why to need })
        assertEquals("인터넷 없음" to "폰 데이터나 와이파이", Link(offline = true).run { why to need })
    }
}
