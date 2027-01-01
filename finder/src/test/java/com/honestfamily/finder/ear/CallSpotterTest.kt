package com.honestfamily.finder.ear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallSpotterTest {
    private val spotter = CallSpotter(Said.phrases, Said.rules)
    private val rivals = CallSpotter(Said.others, Said.rules)

    private fun score(text: String): Float = spotter.best(Said.chances(text))?.score ?: CallLattice.NEVER

    private fun rival(text: String): Float = rivals.best(Said.chances(text))?.score ?: CallLattice.NEVER

    @Test
    fun `the usual calls score far above other talk`() {
        val calls = listOf("내 폰 어디 있어", "핸드폰 어디 갔지", "휴대폰 어디다 뒀지", "내 전화기 어딨어", "핸드폰 찾아줘", "폰아 어디야").minOf { score(it) }
        val talk = listOf("어디 있어", "그 사람 어디 있어", "전화 왔어", "내 안경 어디 있어", "밥 먹고 가").maxOf { score(it) }
        assertTrue("$calls over $talk", calls > talk + 6)
    }

    @Test
    fun `where it was bought or called from is the better match for the other list`() {
        for (text in listOf("핸드폰 어디서 샀어", "전화 어디서 왔어", "전화 어디야", "폰 어디 거야", "쿠폰 어디 있어")) assertTrue(text, rival(text) > score(text))
        for (text in listOf("핸드폰 어디 있어", "전화기 어디 갔지")) assertTrue(text, score(text) > rival(text))
    }

    @Test
    fun `the find says where the call began and ended`() {
        val quiet = 40
        val chances = Said.chances("핸드폰 어디 있어", quiet)
        val find = spotter.best(chances)
        assertNotNull(find)
        assertEquals(quiet, find!!.from)
        assertEquals(KoreanSounds.of("핸드폰 어디 있어").size, find.spots.size)
        assertTrue(find.to < chances.size / KoreanSounds.COUNT - quiet)
    }

    @Test
    fun `the scout hears a call that is cut into two pieces`() {
        val chances = Said.chances("내 핸드폰 어디 있어")
        val steps = chances.size / KoreanSounds.COUNT
        val whole = CallScout(Said.phrases, Said.rules).hear(chances, 100, 0, steps)!!
        val scout = CallScout(Said.phrases, Said.rules)
        scout.hear(chances, 100, 0, steps / 2)
        val second = scout.hear(chances, 100, steps / 2, steps)!!
        assertEquals(whole.score, second.score, 0.001f)
        assertEquals(whole.from, second.from)
        assertEquals(whole.to, second.to)
    }

    @Test
    fun `a gap between two pieces starts over`() {
        val chances = Said.chances("내 핸드폰 어디 있어")
        val steps = chances.size / KoreanSounds.COUNT
        val scout = CallScout(Said.phrases, Said.rules)
        val whole = CallScout(Said.phrases, Said.rules).hear(chances, 100, 0, steps)!!
        scout.hear(chances, 100, 0, steps / 2)
        val late = scout.hear(chances, 200, steps / 2, steps)!!
        assertTrue(late.score < whole.score - 6)
    }
}
