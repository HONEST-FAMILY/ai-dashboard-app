package com.honestfamily.finder

import org.junit.Assert.assertEquals
import org.junit.Test

class WordsTest {
    private fun seen(text: String) = Words.whole(text).replace('\u2060', '+')

    @Test
    fun onlySpacesMayBreak() {
        assertEquals("깨+어 있+게 해 주+세+요", seen("깨어 있게 해 주세요"))
        assertEquals("둘 다 \'+허+용+\'+을 눌+러", seen("둘 다 \'허용\'을 눌러"))
    }

    @Test
    fun numbersAndPicturesStayAsTheyAre() {
        assertEquals("010-0000-1234", seen("010-0000-1234"))
        assertEquals("아+들+\uD83D\uDE42", seen("아들\uD83D\uDE42"))
        assertEquals("", seen(""))
    }
}
