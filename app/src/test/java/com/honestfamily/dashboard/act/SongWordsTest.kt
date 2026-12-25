package com.honestfamily.dashboard.act

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SongWordsTest {
    private fun song(title: String?, artist: String?) = SongWords.say(title, artist, false)

    private fun video(title: String?, channel: String?) = SongWords.say(title, channel, true)

    @Test
    fun `a song from a music app`() {
        assertEquals("아이유의 밤편지예요", song("밤편지", "아이유"))
        assertEquals("아이유의 라일락이에요", song("라일락", "아이유"))
        assertEquals("아이유의 밤편지예요", song("밤편지", "아이유(IU)"))
        assertEquals("윤하의 사건의 지평선이에요", song("사건의 지평선 (Event Horizon)", "윤하 - Topic"))
        assertEquals("Queen의 Bohemian Rhapsody예요", song("Bohemian Rhapsody - Remastered 2011", "Queen"))
        assertEquals("BTS의 봄날이에요", song("봄날 (Spring Day)", "BTS"))
        assertEquals("여자아이들의 퀸카예요", song("퀸카 (Queencard)", "(여자)아이들"))
        assertEquals("NewJeans의 Super Shy예요", song("Super Shy", "NewJeans"))
        assertEquals("태연의 To. X예요", song("To. X", "태연"))
    }

    @Test
    fun `what is stuck to a video title is left out`() {
        assertEquals("아이유의 밤편지예요", video("[MV] 아이유(IU) - 밤편지(Through the Night)", "1theK (원더케이)"))
        assertEquals("IU의 LILAC이에요", video("[MV] IU(아이유) _ LILAC(라일락)", "1theK (원더케이)"))
        assertEquals("아이유의 밤편지예요", video("[MV] 아이유(IU) '밤편지(Through the Night)'", "1theK"))
        assertEquals("Taylor Swift의 Anti-Hero예요", video("Taylor Swift - Anti-Hero (Official Music Video)", "TaylorSwiftVEVO"))
        assertEquals("Adele의 Hello예요", video("Adele - Hello (Official Video) [4K]", "Adele"))
        assertEquals("잔나비의 주저하는 연인들을 위해예요", video("잔나비 - 주저하는 연인들을 위해 [가사/Lyrics]", "음악 듣는 방"))
        assertEquals("윤하의 사건의 지평선이에요", video("사건의 지평선", "윤하 - Topic"))
        assertEquals("빠니보틀의 부산 여행 1편이에요", video("[4K] 부산 여행 1편 | 빠니보틀", "빠니보틀"))
    }

    @Test
    fun `the singer is said once and only when known`() {
        assertEquals("밤편지예요", song("밤편지", null))
        assertEquals("밤편지예요", song("밤편지", " "))
        assertEquals("NewJeans예요", song("NewJeans", "NewJeans"))
        assertNull(song(null, "아이유"))
        assertNull(song("", ""))
    }

    @Test
    fun `a title made only of brackets is still read`() {
        assertEquals("비의 깡이에요", song("(깡)", "비"))
        assertTrue(song("[Official Video]", "아이유")!!.startsWith("아이유의 "))
    }

    @Test
    fun `a long title is cut between words`() {
        val said = video("비 오는 날 카페에서 듣기 좋은 잔잔한 피아노 음악 모음 세 시간 연속 듣기 공부할 때 일할 때 잠잘 때 틀어 두는 노래", "카페 음악")!!
        assertTrue(said, said.length < 80 && said.startsWith("카페 음악의 비 오는 날") && !said.contains("틀어 두는 노래"))
    }

    @Test
    fun `the ending follows the last sound`() {
        listOf("밤편지", "Butter", "Dynamite", "Celebrity", "2", "24", "Night", "Heart", "Think").forEach { assertFalse(it, SongWords.closed(it)) }
        listOf("라일락", "봄날", "Spring", "Blueming", "Lilac", "Stop", "Hot", "1", "2023", "Rock", "Palm!").forEach { assertTrue(it, SongWords.closed(it)) }
    }
}
