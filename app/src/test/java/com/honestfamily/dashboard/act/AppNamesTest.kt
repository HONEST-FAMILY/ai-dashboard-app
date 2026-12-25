package com.honestfamily.dashboard.act

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppNamesTest {
    private val home = listOf(
        "com.google.android.youtube" to "YouTube",
        "com.google.android.apps.youtube.music" to "YouTube Music",
        "com.netflix.mediaclient" to "Netflix",
        "com.ktmusic.geniemusic" to "지니뮤직",
        "com.spotify.music" to "Spotify",
        "com.kakao.talk" to "카카오톡",
        "com.sec.android.gallery3d" to "갤러리",
        "com.sec.android.app.clockpackage" to "시계",
        "com.kbstar.kbbank" to "KB스타뱅킹",
        "com.shinhan.sbanking" to "신한 슈퍼SOL",
        "com.nhn.android.nmap" to "네이버 지도",
        "com.google.android.apps.maps" to "지도",
        "com.samsung.android.messaging" to "메시지",
        "com.sec.android.app.popupcalculator" to "계산기",
        "com.korail.talk" to "코레일톡",
    )

    private fun pick(vararg names: String) = AppNames.pick(names.toList(), home)

    @Test
    fun `spaces, case and Korean spelling do not matter`() {
        assertEquals("com.google.android.youtube", pick("유튜브"))
        assertEquals("com.google.android.youtube", pick("you tube"))
        assertEquals("com.google.android.apps.youtube.music", pick("유튜브 뮤직"))
        assertEquals("com.google.android.apps.youtube.music", pick("YT Music"))
        assertEquals("com.netflix.mediaclient", pick("넷플릭스 앱"))
        assertEquals("com.ktmusic.geniemusic", pick("지니"))
        assertEquals("com.ktmusic.geniemusic", pick("Genie Music"))
        assertEquals("com.spotify.music", pick("스포티파이"))
        assertEquals("com.kakao.talk", pick("카톡"))
        assertEquals("com.kakao.talk", pick("KakaoTalk"))
        assertEquals("com.sec.android.gallery3d", pick("삼성 갤러리"))
        assertEquals("com.google.android.apps.maps", pick("구글 지도"))
        assertEquals("com.nhn.android.nmap", pick("네이버지도"))
        assertEquals("com.samsung.android.messaging", pick("문자"))
        assertEquals("com.sec.android.app.music", AppNames.pick(listOf("뮤직"), home + ("com.sec.android.app.music" to "Samsung Music")))
    }

    @Test
    fun `the first name that is on the home screen wins`() {
        assertEquals("com.spotify.music", pick("멜론", "스포티파이", "넷플릭스"))
        assertEquals("com.korail.talk", pick("코레일", "코레일톡"))
    }

    @Test
    fun `part of a name is enough only when one app has it`() {
        assertEquals("com.kbstar.kbbank", pick("스타뱅킹"))
        assertEquals("com.shinhan.sbanking", pick("신한"))
        assertNull(AppNames.pick(listOf("은행"), listOf("a" to "하나은행", "b" to "우리은행")))
        assertNull(pick("톡"))
        assertNull(pick("KB"))
    }

    @Test
    fun `an app that is not here is not guessed`() {
        assertNull(pick("멜론"))
        assertNull(pick("카카오톡 채널 관리자"))
        assertNull(pick("유튜브 키즈"))
        assertNull(pick(""))
        assertNull(AppNames.pick(emptyList(), home))
        assertNull(AppNames.pick(listOf("유튜브"), emptyList()))
    }
}
