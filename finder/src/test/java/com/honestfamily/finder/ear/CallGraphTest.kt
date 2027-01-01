package com.honestfamily.finder.ear

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallGraphTest {
    @Test
    fun `an ending follows the last letter of its word`() {
        assertEquals(listOf("폰", "폰이", "전화기", "전화기가"), CallGraph.words(JSONArray("""[["폰", "전화기"], ["", "이", "가"]]""")))
        assertTrue(KoreanSounds.fits("핸드폰", "은"))
        assertFalse(KoreanSounds.fits("핸드폰", "는"))
    }

    @Test
    fun `every word in the book can be said`() {
        for (name in listOf("phrases", "others")) {
            val all = Said.book.getJSONArray(name)
            for (i in 0 until all.length()) {
                val parts = all.getJSONObject(i).getJSONArray("parts")
                for (k in 0 until parts.length()) CallGraph.words(parts.getJSONArray(k)).filter { it.isNotEmpty() }.forEach { assertTrue(it, KoreanSounds.sayable(it)) }
            }
        }
    }

    @Test
    fun `words that begin alike share their first sounds`() {
        val one = CallGraph(JSONArray("""[{"id": "a", "parts": [[["어디 있어"]]]}]"""))
        val two = CallGraph(JSONArray("""[{"id": "a", "parts": [[["어디 있어", "어디 있니"]]]}]"""))
        assertTrue(two.size < 2 * one.size)
        assertEquals(2, two.last.size)
    }
}
