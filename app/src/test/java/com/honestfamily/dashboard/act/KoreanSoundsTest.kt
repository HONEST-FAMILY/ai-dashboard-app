package com.honestfamily.dashboard.act

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KoreanSoundsTest {
    private val letters = "_ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅈㅉㅊㅋㅌㅍㅎㅏㅑㅓㅕㅗㅛㅜㅠㅡㅣㅔㅖㅘㅚㅝㅟㅢgndlmbN"

    private fun said(word: String) = KoreanSounds.of(word).joinToString("") { letters[it].toString() }

    @Test
    fun `words are written the way they are spoken`() {
        val spoken = mapOf(
            "다음" to "ㄷㅏㅡm", "곡" to "ㄱㅗg", "곡으로" to "ㄱㅗㄱㅡㄹㅗ", "멈춰" to "ㅁㅓmㅊㅝ", "작게" to "ㅈㅏgㄲㅔ", "볼륨" to "ㅂㅗlㄹㅠm",
            "높여줘" to "ㄴㅗㅍㅕㅈㅝ", "낮춰줘" to "ㄴㅏdㅊㅝㅈㅝ", "앞에" to "ㅏㅍㅔ", "같이" to "ㄱㅏㅊㅣ", "그렇게" to "ㄱㅡㄹㅓㅋㅔ", "국물" to "ㄱㅜNㅁㅜl",
            "음악" to "ㅡㅁㅏg", "뭐야" to "ㅁㅝㅑ", "신라" to "ㅅㅣlㄹㅏ", "값이" to "ㄱㅏbㅆㅣ", "않는다" to "ㅏnㄴㅡnㄷㅏ", "입학" to "ㅣㅍㅏg", "해줘" to "ㅎㅔㅈㅝ", "됐어" to "ㄷㅚㅆㅓ", "작게 해" to "ㅈㅏgㄲㅔㅎㅔ", "꺼 줘" to "ㄲㅓㅈㅝ",
        )
        assertEquals(spoken, spoken.keys.associateWith { said(it) })
    }

    @Test
    fun `letters that are not Korean cannot be matched`() {
        assertTrue(KoreanSounds.sayable("다음 곡"))
        assertFalse(KoreanSounds.sayable("DJ 노래"))
        assertFalse(KoreanSounds.sayable("3번 곡"))
        assertFalse(KoreanSounds.sayable(" "))
        assertEquals(letters.length, KoreanSounds.COUNT)
    }
}
