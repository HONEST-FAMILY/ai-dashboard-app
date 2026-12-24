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
    fun `times close together are read as one span`() {
        val ask = Ask.around(listOf(5_000L, 1_000L, 1_800L), 500L)
        assertEquals(listOf(500L..2_300L, 4_500L..5_500L), ask.spans)
        assertEquals(500L..5_500L, ask.period)
        assertEquals(listOf(true, true, false, true, false), listOf(500L, 2_300L, 3_000L, 5_500L, 5_501L).map { ask.holds(it) })
        assertTrue(Ask.between(0, 10).holds(10))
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
        assertEquals(listOf("%a%b%", "%에%이%비%"), Needles(listOf("a_b")).likes())
        assertEquals(listOf("%"), Needles(listOf("%")).likes().map { it.replace("%%", "%") })
        assertTrue(Needles(listOf("50%")).inside("오늘만 50% 할인"))
        assertFalse(Needles(listOf("50%")).inside("50명 모집"))
    }

    @Test
    fun `a name without a contact is looked for in the letter`() {
        fun packed(name: String) = Who(listOf(name), emptyList()).inText().packed
        assertEquals(listOf("은행", "뱅크", "농협", "신협", "금고"), packed("은행"))
        assertEquals(listOf("하나은행", "하나은행"), packed("하나은행") + packed("하나 은행"))
        assertEquals(listOf("김휘균"), packed("김휘균 대리님"))
        assertTrue(Who(listOf("씨"), emptyList()).inText().packed.size <= 1)
        assertTrue(Who(emptyList(), listOf("0212345678")).inText().empty)
    }

    @Test
    fun `a surname with a title is looked for the way it is said`() {
        fun packed(name: String) = Who(listOf(name), emptyList()).inText().packed
        assertEquals(listOf("이대리"), packed("이 대리"))
        assertEquals(listOf("오과장"), packed("오 과장"))
        assertEquals(listOf("김대리"), packed("김 대리님"))
        assertEquals(listOf("가온테크이대리", "가온테크", "이대리"), packed("가온테크 이 대리"))
        assertEquals(listOf("세무사"), packed("세무사님"))
        assertTrue(Who(listOf("세무사님"), emptyList()).inText(vague = false).empty)
        assertFalse(Who(listOf("이 대리"), emptyList()).inText(vague = false).empty)
    }

    @Test
    fun `places are looked for in people and in letters`() {
        fun place(name: String) = Who(listOf(name), emptyList()).place
        listOf("은행", "국민은행", "국민 은행", "택배", "택배 기사님", "카드", "카드사", "병원", "하나치과").forEach { assertTrue(it, place(it)) }
        listOf("김휘균", "이 대리", "엄마", "가온테크").forEach { assertFalse(it, place(it)) }
        fun packed(name: String) = Who(listOf(name), emptyList()).inText().packed
        assertEquals(listOf("카드"), packed("카드사"))
        assertEquals(listOf("택배", "대한통운"), packed("택배회사"))
        assertEquals(listOf("택배", "대한통운"), packed("택배 기사님"))
        assertEquals(listOf("신한카드"), packed("신한 카드"))
    }

    @Test
    fun `notices that never say bank or card or parcel are found too`() {
        fun from(name: String, phone: String, text: String) = Who(listOf(name), emptyList()).inText().from(text, phone)
        val kb = "[Web발신]\n[KB]12/23 14:05\n123456**789\n가온테크\n입금\n132,000\n잔액22,446,480"
        assertTrue(from("은행", "15889901", kb))
        assertTrue(from("국민은행", "15889901", kb))
        assertTrue(from("국민 은행", "15889901", kb))
        assertTrue(from("KB국민은행", "15889901", kb))
        assertTrue(from("케이비은행", "15889901", kb))
        assertTrue(from("NH농협은행", "15882100", "[Web발신]\n농협 입금50,000원\n12/23 11:20 잔액1,250,000원"))
        assertFalse(from("신한은행", "15889901", kb))
        assertFalse(from("카드", "15889901", kb))
        assertFalse(from("은행", "01012345678", "내일까지 입금 부탁드려요"))
        assertFalse(from("은행", "18330150", "(광고) 특별 한도\n지금 신청하면 당일 입금"))
        assertTrue(from("은행", "18330150", "(광고)[한빛은행] 예금 안내"))
        val card = "[Web발신]\n삼성8840승인 한*윤\n12,000원 일시불\n12/23 12:41 국밥집\n누적520,100원"
        assertTrue(from("카드", "15888701", card))
        assertTrue(from("카드사", "15888701", card))
        assertTrue(from("삼성카드", "15888701", card))
        assertFalse(from("현대카드", "15888701", card))
        assertTrue(from("택배", "15881256", "[Web발신]\n[CJ대한통운]\n오늘 배송 완료했습니다.\n운송장번호: 5712-1029-4410"))
        assertTrue(from("병원", "0205550120", "[Web발신]\n[하나치과의원] 내일 3시 예약입니다"))
        assertFalse(from("가온테크", "15889901", "[Web발신]\n인증번호 482913"))
        assertTrue(Needles(emptyList()).from(null, ""))
    }

    @Test
    fun `letters and the way they are read are one word`() {
        val paid = "[Web발신]\n[KB]12/24 09:41\n123456**789\n(주)케이티\n출금\n88,000\n잔액22,314,480"
        assertTrue(Needles(listOf("KT")).inside(paid))
        assertTrue(Needles(listOf("케이티")).inside("[KT] 12월 요금 안내"))
        assertTrue(Needles(listOf("(주)케이티")).inside("㈜KT 청구서"))
        assertTrue(Who(listOf("KT"), emptyList()).inText().from(paid, "15889901"))
        listOf("KT" to "케이티", "LG" to "엘지", "SK" to "에스케이", "NH" to "엔에이치", "KB" to "케이비", "BC" to "비씨", "CJ" to "씨제이", "GS" to "지에스", "IBK" to "아이비케이").forEach { (letters, read) ->
            assertTrue(letters, Needles(listOf(letters)).inside("주식회사 $read 입금"))
            assertTrue(read, Needles(listOf(read)).inside("[$letters] 안내"))
        }
        listOf("에스케이텔레콤" to "SK텔레콤", "LG유플러스" to "(주)엘지유플러스", "비씨카드" to "BC카드", "GS25" to "지에스25").forEach { (said, text) ->
            assertTrue(said, Needles(listOf(said)).inside(text))
            assertTrue(text, Needles(listOf(text)).inside(said))
        }
        listOf("이유", "지오", "유지", "이씨", "오이", "아이", "김휘균").forEach { assertEquals(listOf(it), Needles(listOf(it)).packed) }
        assertEquals(listOf("주식회사"), Needles(listOf("주식회사")).packed)
    }

    @Test
    fun `a word that only says the name again does not narrow the letters`() {
        assertTrue(ask("""{"who":{"names":["은행"]},"words":["은행"]}""").words.isEmpty())
        assertTrue(ask("""{"who":{"names":["국민 은행"]},"words":["은행"]}""").words.isEmpty())
        assertEquals(listOf("은행", "입금"), ask("""{"who":{"names":["은행"]},"words":["은행","입금"]}""").words)
        assertEquals(listOf("은행"), ask("""{"words":["은행"]}""").words)
        assertEquals(listOf("견적"), ask("""{"who":{"phones":["01012345678"]},"words":["견적"]}""").words)
    }
}
