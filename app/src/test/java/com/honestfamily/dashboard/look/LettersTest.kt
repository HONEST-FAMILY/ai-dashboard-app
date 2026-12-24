package com.honestfamily.dashboard.look

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LettersTest {
    private val bank = "[Web발신]\n[하나은행] 12/24 14:03\n입금 1,250,000원\n(주)가온테크\n잔액 9,870,000원"

    private fun letter(
        ref: String,
        text: String,
        at: Long = 1_766_550_000_000,
        phone: String = "01012345678",
        out: Boolean = false,
        pictures: Int = 0,
        hidden: Boolean = false,
    ) = Letter(ref, ref.substringBefore(':').replace("im", "chat"), out, at, phone, text, List(pictures) { Picture("part:$it", "image/jpeg", 10) }, hidden = hidden)

    private fun refs(vararg letters: Letter) = Letters.merge(letters.toList()).map { it.ref }

    @Test
    fun `newest first`() {
        assertEquals(listOf("sms:3", "sms:2", "sms:1"), refs(letter("sms:1", "하나", 1_000), letter("sms:3", "셋", 90_000), letter("sms:2", "둘", 50_000)))
    }

    @Test
    fun `the same letter kept in two places is given once`() {
        assertEquals(listOf("sms:1"), refs(letter("im:7", bank, 1_766_550_004_000), letter("sms:1", bank)))
        assertEquals(listOf("mms:1"), refs(letter("im:7", bank, 1_766_550_009_900), letter("mms:1", bank)))
        assertEquals(listOf("mms:1"), refs(letter("sms:7", bank), letter("mms:1", bank)))
        assertEquals(listOf("sms:1"), refs(letter("sms:1", "안녕하세요  대표님"), letter("im:2", "안녕하세요 대표님\n")))
        assertEquals(listOf("sms:1"), refs(letter("sms:1", bank), letter("notice:1", bank, 1_766_550_200_000)))
    }

    @Test
    fun `letters that only look alike are all given`() {
        assertEquals(2, refs(letter("sms:1", "네"), letter("sms:2", "네", 1_766_550_003_000)).size)
        assertEquals(2, refs(letter("sms:1", "네"), letter("im:2", "네", 1_766_550_011_000)).size)
        assertEquals(2, refs(letter("sms:1", "네"), letter("im:2", "네", phone = "01099998888")).size)
        assertEquals(2, refs(letter("sms:1", "네"), letter("im:2", "네", out = true)).size)
        assertEquals(2, refs(letter("sms:1", "입금 10,000원"), letter("im:2", "입금 100,000원")).size)
        assertEquals(2, refs(letter("mms:1", "", pictures = 1), letter("im:2", "")).size)
    }

    @Test
    fun `the same photo in two places is given once`() {
        assertEquals(listOf("mms:1"), refs(letter("mms:1", "", pictures = 1), letter("im:2", "", pictures = 1)))
    }

    @Test
    fun `a letter the phone hides is told even when a name or a word is asked`() {
        val now = 1_766_550_000_000
        val shown = listOf(letter("notice:1", "", now, "", hidden = true), letter("notice:2", "보이는 알림", now))
        fun veiled(more: String) = Letters.veiled(shown, Ask.of(JSONObject("""{"id":"a1","what":"messages"$more}"""))).map { it.ref }
        assertEquals(listOf("notice:1"), veiled(""","who":{"names":["홈택스"]},"words":["인증번호"]"""))
        assertEquals(listOf("notice:1"), veiled(""","who":{"names":["홈택스"]},"way":"in","limit":1"""))
        assertEquals(listOf("notice:1"), veiled(""","words":["인증번호"],"from":${now - 60_000},"to":${now + 60_000}"""))
        assertEquals(emptyList<String>(), veiled(""","words":["인증번호"],"to":${now - 60_000}"""))
        assertEquals(emptyList<String>(), veiled(""","who":{"names":["홈택스"]},"way":"out""""))
        assertEquals(emptyList<String>(), veiled(""))
    }

    private fun owed(replied: Long, vararg letters: Letter) = Letters.owed(letters.toList(), replied).map { it.ref }

    @Test
    fun `only what came after the last answer is waiting`() {
        val asked = letter("sms:1", "견적 언제쯤 될까요?", 1_000_000)
        val again = letter("mms:2", "급해서 다시 여쭤요", 2_000_000)
        assertEquals(listOf("sms:1"), owed(0, asked))
        assertEquals(emptyList<String>(), owed(1_500_000, asked))
        assertEquals(listOf("mms:2", "sms:1"), owed(0, asked, again))
        assertEquals(listOf("mms:2"), owed(1_500_000, asked, again))
        assertEquals(emptyList<String>(), owed(0, letter("sms:3", "제가 보낸 글", 3_000_000, out = true), letter("notice:4", "", 3_000_000, hidden = true)))
        assertEquals(listOf("sms:1"), owed(0, asked, letter("im:9", "견적 언제쯤 될까요?", 1_004_000)))
        val many = (1..12).map { letter("sms:$it", "$it 번째", it * 60_000L) }
        assertEquals((12 downTo 3).map { "sms:$it" }, owed(0, *many.toTypedArray()))
        val long = "가나다라마바사 ".repeat(400)
        assertEquals(long, Letters.owed(listOf(letter("mms:5", long, 5_000_000)), 0).single().text)
    }

    @Test
    fun `what was sent to many people is not waiting for an answer`() {
        for (text in listOf(bank, "[Web발신]\n(광고) 연말 특가", "(광고) 연말 특가\n무료거부 080-123-4567", "[WEB발신] 배송 완료", "\u200b[Web 발신]\n안내", "[웹발신]\n안내")) {
            assertEquals(text, emptyList<String>(), owed(0, letter("sms:1", text)))
        }
        assertEquals(emptyList<String>(), owed(0, letter("mms:1", "송년 행사 안내\n[Web발신]\n(광고) 초대합니다")))
        assertEquals(listOf("sms:1"), owed(0, letter("sms:1", "이런 문자가 왔는데 뭐예요?\n[Web발신]\n(광고) 특가")))
        assertEquals(listOf("sms:1"), owed(0, letter("sms:1", "배너에 (광고) 표시 넣어 주세요")))
    }

    @Test
    fun `a call that came after the last letter is told`() {
        val rows = listOf(letter("sms:2", "통화 되세요?", 2_000_000), letter("sms:1", "안녕하세요", 1_000_000), letter("sms:3", "자료 보냈어요", 1_500_000, "01099998888"))
        fun call(phone: String, at: Long, sec: Long) = Call(at, phone, null, Ask.OUT, at, sec)
        assertEquals(mapOf("01012345678" to 3_000_000L), Letters.called(rows, listOf(call("01012345678", 1_200_000, 40), call("01012345678", 3_000_000, 2), call("01099998888", 1_400_000, 90))))
        assertEquals(emptyMap<String, Long>(), Letters.called(rows, listOf(call("01012345678", 1_200_000, 40))))
        assertEquals(emptyMap<String, Long>(), Letters.called(rows, listOf(call("01012345678", 3_000_000, 1), call("01099998888", 1_600_000, 0), call("0215881234", 3_000_000, 60))))
    }

    @Test
    fun `a letter tells the company of the person it came from`() {
        val one = letter("sms:1", "시안 확인 부탁드려요")
        assertEquals("가온테크 과장", Answers.letter(one, "정민수", "가온테크 과장", null, null).getString("org"))
        assertTrue(Answers.letter(one, null, null, null, null).let { it.has("org") && it.isNull("org") })
    }

    private val minute = 60_000L
    private val asked = 1_766_550_000_000

    private fun beside(matched: List<Letter>, vararg around: Letter) = Letters.beside(matched, around.toList()).map { it.ref }

    @Test
    fun `a photo sent just before the letter comes along`() {
        val label = letter("mms:2", "라벨은 이걸로 해 주세요", asked)
        val photo = letter("mms:1", "", asked - minute, pictures = 1)
        val more = letter("im:3", "하나 더 있어요", asked + 3 * minute)
        assertEquals(listOf("mms:1", "im:3"), beside(listOf(label), label, photo, more))
    }

    @Test
    fun `only what the same person sent the same way comes along`() {
        val label = letter("sms:1", "라벨은 이걸로 해 주세요", asked)
        val other = letter("sms:2", "저는 다른 사람이에요", asked + minute, phone = "01099998888")
        val mine = letter("sms:3", "네 볼게요", asked + minute, out = true)
        val hidden = letter("notice:4", "", asked + minute, hidden = true)
        assertEquals(emptyList<String>(), beside(listOf(label), other, mine, hidden))
        assertEquals(listOf("sms:3"), beside(listOf(letter("sms:5", "라벨 보냈어요", asked, out = true)), mine, label))
    }

    @Test
    fun `eleven minutes away is another story`() {
        val label = letter("sms:1", "라벨은 이걸로 해 주세요", asked)
        val around = listOf(-11L, -10L, 10L, 11L).map { letter("sms:${it + 100}", "$it", asked + it * minute) }
        assertEquals(setOf("sms:90", "sms:110"), beside(listOf(label), *around.toTypedArray()).toSet())
    }

    @Test
    fun `a letter between two that were found is given once`() {
        val first = letter("sms:1", "라벨 하나", asked)
        val second = letter("sms:2", "라벨 둘", asked + 4 * minute)
        val between = letter("mms:3", "", asked + 2 * minute, pictures = 1)
        val copy = letter("im:4", "라벨 하나", asked + 1_000)
        assertEquals(listOf("mms:3"), beside(listOf(first, second), first, second, between, copy))
    }

    @Test
    fun `no more than six for one letter and twenty in all come along`() {
        val many = (1..9).map { letter("sms:$it", "$it", asked + it * minute) }
        assertEquals((1..6).map { "sms:$it" }, beside(listOf(letter("sms:0", "라벨", asked)), *many.toTypedArray()))
        val found = (0..4).map { letter("sms:${it}00", "라벨 $it", asked + it * 60 * minute) }
        val around = found.flatMap { one -> (1..6).map { letter("${one.ref}$it", "$it", one.at + it * minute) } }
        assertEquals(20, beside(found, *around.toTypedArray()).size)
    }

    @Test
    fun `two of the same letter at the edge of a ten second slot are found`() {
        for (shift in listOf(-9_999L, -5_000L, -1L, 0L, 1L, 5_000L, 9_999L)) {
            for (start in listOf(1_766_550_000_000, 1_766_550_009_999, 1_766_550_005_000)) {
                assertEquals("$shift $start", 1, refs(letter("sms:1", bank, start), letter("im:2", bank, start + shift)).size)
            }
        }
        assertEquals(2, refs(letter("sms:1", bank), letter("im:2", bank, 1_766_550_010_001)).size)
    }

    @Test
    fun `a notice cut short by the phone is the same letter`() {
        val long = "가나다라마바사 ".repeat(400)
        assertEquals(listOf("mms:1"), refs(letter("mms:1", long), letter("notice:1", long.take(1_024), 1_766_550_020_000)))
        assertEquals(2, refs(letter("sms:1", "내일 오전 회의"), letter("notice:1", "내일")).size)
    }

    @Test
    fun `a hidden notice is never taken for another letter`() {
        assertEquals(2, refs(letter("sms:1", "인증번호 1234"), letter("notice:1", "", hidden = true)).size)
    }

    @Test
    fun `a hidden notice belongs to a letter with a code that came at the same time`() {
        val at = 1_766_550_000_000
        assertTrue(Letters.code(letter("sms:1", "[Web발신] 인증번호 [482913]"), at + 3_000))
        assertTrue(Letters.code(letter("sms:1", "Your Google verification code is G-482 913"), at - 3_000))
        assertFalse(Letters.code(letter("sms:1", "[Web발신]\n삼성8840승인 한*윤\n12,000원 일시불\n12/23 12:41 국밥집"), at))
        assertFalse(Letters.code(letter("sms:1", "[Web발신]\n[KB]12/23 14:05\n123456**789\n가온테크\n입금\n132,000"), at))
        assertFalse(Letters.code(letter("sms:1", "[Web발신] 인증번호 [482913]"), at + 61_000))
        assertFalse(Letters.code(letter("sms:1", "내일 3시에 봬요"), at))
        assertFalse(Letters.code(letter("sms:1", "인증번호 482913", out = true), at))
    }

    @Test
    fun `the subject comes first and is not said twice`() {
        assertEquals("[광고] 연말 세일\n전 품목 30%", Letters.text("[광고] 연말 세일", listOf("전 품목 30%")))
        assertEquals("연말 세일 안내입니다\n전 품목 30%", Letters.text("연말 세일 안내", listOf("연말 세일 안내입니다\n전 품목 30%")))
        assertEquals("연말 세일 안내입니다", Letters.text("연말 세일…", listOf("연말 세일 안내입니다")))
        assertEquals("본문만", Letters.text("", listOf("본문만")))
        assertEquals("본문만", Letters.text("No subject", listOf("본문만")))
        assertEquals("제목만", Letters.text("제목만", emptyList()))
        assertEquals("", Letters.text("", emptyList()))
    }

    @Test
    fun `parts are put together in order without losing a line`() {
        assertEquals("첫째\n둘째\n셋째", Letters.text("", listOf("첫째", "둘째\n", "셋째")))
        assertEquals("  앞 빈칸 \n\n뒤 빈 줄\n", Letters.text("", listOf("  앞 빈칸 \n\n뒤 빈 줄\n")))
    }

    @Test
    fun `only a very long letter is cut`() {
        val whole = "가".repeat(Letters.LONGEST)
        assertEquals(whole, Letters.shorten(whole))
        assertEquals(Letters.LONGEST, Letters.shorten(whole + "나").length)
        val faces = "가".repeat(Letters.LONGEST - 1) + "\uD83D\uDE00"
        assertEquals("가".repeat(Letters.LONGEST - 1), Letters.shorten(faces))
    }

    @Test
    fun `a subject written the old way is read as Korean`() {
        val said = "연말 안내"
        assertEquals(said, Letters.subject(String(said.toByteArray(Charsets.UTF_8), Charsets.ISO_8859_1), 106))
        assertEquals(said, Letters.subject(String(said.toByteArray(Charsets.UTF_8), Charsets.ISO_8859_1), 0))
        assertEquals(said, Letters.subject(String(said.toByteArray(charset("EUC-KR")), Charsets.ISO_8859_1), 38))
        assertEquals(said, Letters.subject(said, 106))
        assertEquals("Notice", Letters.subject("Notice", 106))
        assertEquals("", Letters.subject(null, 0))
    }

    @Test
    fun `numbers are written one way`() {
        assertEquals("01012345678", Letters.number("+82 10-1234-5678"))
        assertEquals("01012345678", Letters.number("010-1234-5678"))
        assertEquals("15881234", Letters.number("1588-1234"))
        assertEquals("HANABANK", Letters.number("HANABANK"))
        assertEquals("", Letters.number(null))
        assertEquals("5678", Letters.tail("01012345678"))
        assertEquals("114", Letters.tail("114"))
    }

    @Test
    fun `different numbers are different people`() {
        assertFalse(Letters.same(letter("sms:1", bank), letter("im:1", bank, phone = "01011112222")))
        assertTrue(Letters.same(letter("sms:1", bank), letter("im:1", bank, phone = "")))
    }
}
