package com.honestfamily.dashboard.look

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AskTest {
    private fun ask(text: String): Ask = Ask.of(JSONObject(text))

    @Test
    fun `everything that was asked is read`() {
        val ask = ask(
            """{"id":"a1","what":"messages","who":{"names":["은행"," "],"phones":["010-1234-5678"]},"words":["승인","입금"],"from":1766588400000,"to":1766674799999,"way":"in","limit":7,"album":"camera","ext":[".PDF","hwp"],"ref":"img:9"}""",
        )
        assertEquals("a1", ask.id)
        assertEquals("messages", ask.what)
        assertEquals(listOf("은행"), ask.who?.names)
        assertEquals(listOf("010-1234-5678"), ask.who?.phones)
        assertEquals(listOf("승인", "입금"), ask.words)
        assertEquals(1766588400000L..1766674799999L, ask.period)
        assertEquals(Ask.IN, ask.way)
        assertEquals(7, ask.limit)
        assertEquals("camera", ask.album)
        assertEquals(listOf("pdf", "hwp"), ask.ext)
        assertEquals("img:9", ask.ref)
    }

    @Test
    fun `what is missing means everything`() {
        for (text in listOf("""{"id":"a","what":"calls"}""", """{"id":"a","what":"calls","who":null,"words":null,"from":null,"to":null,"way":null,"limit":null,"album":null,"ext":null,"ref":null}""")) {
            val ask = ask(text)
            assertNull(ask.who)
            assertTrue(ask.words.isEmpty())
            assertEquals(0L..Long.MAX_VALUE, ask.period)
            assertEquals(Ask.ANY, ask.way)
            assertEquals(20, ask.limit)
            assertEquals(Ask.ANY, ask.album)
            assertTrue(ask.ext.isEmpty())
            assertEquals("", ask.ref)
        }
    }

    @Test
    fun `an empty person is nobody`() {
        assertNull(ask("""{"who":{"names":[],"phones":[]}}""").who)
        assertNull(ask("""{"who":{"names":[""]}}""").who)
        assertNull(ask("""{"who":{}}""").who)
        assertEquals(listOf("01012345678"), ask("""{"who":{"phones":["01012345678"]}}""").who?.phones)
    }

    @Test
    fun `a period in the wrong order is turned around and limits are kept sane`() {
        val ask = ask("""{"from":200,"to":100,"limit":5000}""")
        assertEquals(100L..200L, ask.period)
        assertEquals(200, ask.limit)
        assertEquals(20, ask("""{"limit":0}""").limit)
        assertEquals(20, ask("""{"limit":-3}""").limit)
        assertEquals(1, ask("""{"limit":1}""").limit)
        assertEquals(0L..Long.MAX_VALUE, ask("""{"from":-5,"to":0}""").period)
    }

    @Test
    fun `both ends of the period count`() {
        val ask = ask("""{"from":100,"to":200}""")
        assertTrue(100L in ask.period)
        assertTrue(200L in ask.period)
        assertFalse(99L in ask.period)
        assertFalse(201L in ask.period)
    }

    @Test
    fun `words are found whatever the spacing and the case`() {
        val words = Needles(listOf("하나 은행", "KakaoPay"))
        assertTrue(words.inside("[Web발신]\n하나은행 12/24 입금"))
        assertTrue(words.inside("하 나\n은 행"))
        assertTrue(words.inside("kakaopay 결제"))
        assertFalse(words.inside("한아은행"))
        assertFalse(words.inside(""))
        assertFalse(words.inside(null))
    }

    @Test
    fun `no words let everything through`() {
        assertTrue(Needles(emptyList()).inside("아무 글"))
        assertTrue(Needles(emptyList()).inside(null))
        assertTrue(Needles(listOf(" ")).empty)
        assertTrue(Needles(emptyList()).likes().isEmpty())
    }

    @Test
    fun `the pattern for the phone never says no to a letter that has the word`() {
        assertEquals(listOf("%은%행%"), Needles(listOf("은행")).likes())
        assertEquals(listOf("%5%0%"), Needles(listOf("50%")).likes())
        assertEquals(listOf("%a%b%"), Needles(listOf("a_b")).likes())
        assertEquals(listOf("%"), Needles(listOf("%")).likes().map { it.replace("%%", "%") })
        assertTrue(Needles(listOf("50%")).inside("오늘만 50% 할인"))
        assertFalse(Needles(listOf("50%")).inside("50명 모집"))
    }

    @Test
    fun `a name without a contact is looked for in the letter`() {
        fun packed(name: String) = Who(listOf(name), emptyList()).inText().packed
        assertEquals(listOf("은행"), packed("은행"))
        assertEquals(listOf("하나은행", "하나은행"), packed("하나은행") + packed("하나 은행"))
        assertEquals(listOf("김휘균"), packed("김휘균 대리님"))
        assertTrue(Who(listOf("씨"), emptyList()).inText().packed.size <= 1)
        assertTrue(Who(emptyList(), listOf("0212345678")).inText().empty)
    }
}
