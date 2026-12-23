package com.honestfamily.dashboard.voice

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceTurnTest {
    private fun turn(text: String) = VoiceTurn.parse(JSONObject(text))

    @Test
    fun `an answer with a list`() {
        val turn = turn(
            """{"id":31,"client_id":"c","talk_id":"t","status":"done","kind":"answer","heard":"오늘 일정 뭐야","clip":null,
            "say":"오늘은 2개예요.","private":false,"items":[
            {"ref":"s1","type":"schedule","title":"치과 예약","sub":"오후 3시","state":"남음","tone":"open","url":"https://d/schedule"},
            {"ref":"s2","type":"schedule","title":"장보기","sub":null,"state":null,"tone":null},{"title":" "}],
            "more":3,"change":null,"order":null,"listen_ms":6000,"reply_to":"turn","created_at":"2026-12-24 09:12:03"}"""
        )!!
        assertEquals(listOf("치과 예약", "장보기"), turn.items.map { it.title })
        assertNull(turn.items[1].url)
        assertEquals("muted", turn.items[1].tone)
        assertEquals(3, turn.more)
        assertNull(turn.clip)
        assertNull(turn.question)
        assertFalse(turn.misheard)
        assertEquals(6_000L, turn.listenMs)
    }

    @Test
    fun `a question before a change`() {
        val turn = turn(
            """{"id":32,"client_id":"c","status":"done","kind":"change","say":"옮길까요?","listen_ms":8000,"reply_to":"change",
            "change":{"id":9,"status":"asked","kind":"move","ask":"옮길까요?","yes":"옮기기","no":"그대로 두기","code":"f3",
            "rows":[{"title":"치과 예약","before":"24일","after":"26일"}],"undoable":false}}"""
        )!!
        val question = turn.question!!
        assertEquals("옮기기", question.yes)
        assertEquals("f3", question.code)
        assertEquals(ChangeRow("치과 예약", "24일", "26일"), question.rows.single())
        val done = turn("""{"id":33,"status":"done","kind":"changed","change":{"id":9,"status":"done","undoable":true}}""")!!
        assertNull(done.question)
        assertTrue(done.change!!.undoable)
    }

    @Test
    fun `what was done or why not is told even without a sentence`() {
        val late = turn(
            """{"id":35,"status":"done","kind":"declined","clip":"kept","say":null,
            "change":{"id":9,"status":"done","done":"26일로 옮겼어요.","undoable":true}}"""
        )!!
        assertEquals("26일로 옮겼어요.", late.words)
        val failed = turn("""{"id":36,"status":"done","kind":"unsure","change":{"id":9,"status":"failed","error":"그 사이 바뀌었어요."}}""")!!
        assertEquals("그 사이 바뀌었어요.", failed.words)
        assertEquals("그대로 뒀어요", turn("""{"id":37,"status":"done","kind":"declined"}""")!!.words)
        assertNull(turn("""{"id":38,"status":"done","kind":"order"}""")!!.words)
    }

    @Test
    fun `how long a question stays open`() {
        val early = turn("""{"id":1,"status":"done","kind":"change","change":{"id":9,"status":"asked","at":"2026-12-24 09:12:10","expires_at":"2026-12-24 10:12:10"}}""")!!
        assertEquals(60 * 60_000L, early.question!!.openMs)
        val plain = turn("""{"id":1,"status":"done","kind":"change","change":{"id":9,"status":"asked"}}""")!!
        assertEquals(VoiceChange.OPEN_MS, plain.question!!.openMs)
    }

    @Test
    fun `an issue made by voice is inside`() {
        val turn = turn(
            """{"id":34,"client_id":"c","status":"done","kind":"order","clip":"created",
            "order":{"id":3,"client_id":"c","status":"created","title":"배송","issue":{"id":7,"url":"u"}}}"""
        )!!
        assertTrue(turn.order!!.made)
        assertEquals("created", turn.clip)
    }

    @Test
    fun `a cancel that came too late keeps the issue and says why`() {
        val turn = turn(
            """{"id":39,"status":"done","kind":"order","clip":"created","say":"제목은 로그인 고치기.",
            "order":{"id":7,"status":"created","clip":"created","say":"제목은 로그인 고치기.","title":"로그인 고치기","issue":{"id":4,"url":"https://d/issues/4"}}}"""
        )!!
        assertNull(turn.told)
        val late = VoiceOrder.parse(JSONObject("""{"id":7,"status":"ended","clip":null,"say":"벌써 시작한 이슈라 그대로 뒀어요.","title":"로그인 고치기","issue":{"id":4}}"""))!!
        assertFalse(late.cancelled)
        val kept = turn.after(late)
        assertEquals("벌써 시작한 이슈라 그대로 뒀어요.", kept.told)
        assertEquals("ended", kept.order!!.status)
        val gone = VoiceOrder.parse(JSONObject("""{"id":7,"status":"cancelled","clip":"cancelled","say":null,"title":"로그인 고치기"}"""))!!
        assertTrue(gone.cancelled)
        assertNull(turn.after(gone).told)
        val other = VoiceOrder.parse(JSONObject("""{"id":8,"status":"cancelled"}"""))!!
        assertEquals(turn, turn.after(other))
    }

    @Test
    fun `a question asked together with an issue is not told as the issue`() {
        val both = turn(
            """{"id":40,"status":"done","kind":"change","clip":null,"say":"옮길까요?","change":{"id":9,"status":"asked"},
            "order":{"id":7,"status":"created","title":"로그인 고치기","issue":{"id":4}}}"""
        )!!
        assertNull(both.told)
    }

    @Test
    fun `an answer that asks the open question again keeps its own words and list`() {
        val again = turn(
            """{"id":41,"status":"done","kind":"answer","trigger":"reply","say":"내일은 하나예요. 아까 그 일정을 옮길까요?","listen_ms":8000,"reply_to":"change",
            "items":[{"ref":"s3","type":"schedule","title":"도서관에 책 돌려주기"}],
            "change":{"id":9,"status":"asked","ask":"옮길까요?","yes":"옮기기","no":"안 하기","rows":[{"title":"치과 예약","before":"24일","after":"26일"}]}}"""
        )!!
        assertTrue(again.aside)
        assertEquals("내일은 하나예요. 아까 그 일정을 옮길까요?", again.words)
        assertEquals("도서관에 책 돌려주기", again.items.single().title)
        assertEquals("옮기기", again.question!!.yes)
        assertFalse(turn("""{"id":42,"status":"done","kind":"change","change":{"id":9,"status":"asked"}}""")!!.aside)
        assertFalse(turn("""{"id":43,"status":"done","kind":"unsure","change":{"id":9,"status":"asked"}}""")!!.aside)
        assertFalse(turn("""{"id":44,"status":"done","kind":"answer","change":{"id":9,"status":"done"}}""")!!.aside)
    }

    @Test
    fun `kinds of lines the app does not know are shown by their words`() {
        val turn = turn(
            """{"id":45,"status":"done","kind":"answer","trigger":"press","say":"세 줄이에요.","new_field":{"a":1},"items":[
            {"ref":"k7","type":"contract","title":"홈페이지 계약"},{"ref":"b3","type":"build","title":"우리회사 홈페이지","state":"시안"},
            {"type":"leave","title":"연차","sub":"12월 28일 하루","state":"승인됨","tone":"new_tone"}]}"""
        )!!
        assertEquals(listOf("홈페이지 계약", "우리회사 홈페이지", "연차"), turn.items.map { it.title })
        assertEquals("", turn.items.last().ref)
        assertNull(turn.items.last().url)
        assertEquals("승인됨", turn.items.last().state)
    }

    @Test
    fun `an unknown project can be asked in its own words`() {
        val asked = turn(
            """{"id":46,"status":"done","kind":"order","clip":null,"say":"이슈로 적어 뒀는데 '가나다'는 프로젝트 목록에 없어요. 어느 프로젝트에 넣을까요?","listen_ms":8000,
            "reply_to":"turn","order":{"id":7,"status":"need_project","clip":null,"say":"이슈로 적어 뒀는데 '가나다'는 프로젝트 목록에 없어요. 어느 프로젝트에 넣을까요?","issue":{"id":4}}}"""
        )!!
        assertTrue(asked.told!!.startsWith("이슈로 적어 뒀는데"))
        assertNull(asked.clip)
        assertEquals(8_000L, asked.listenMs)
    }

    @Test
    fun `an issue taken back by the button is told in the words of the issue`() {
        val made = turn(
            """{"id":47,"status":"done","kind":"order","clip":"created","say":"제목은 로그인 고치기.","listen_ms":5000,
            "order":{"id":7,"status":"created","clip":"created","say":"제목은 로그인 고치기.","title":"로그인 고치기","issue":{"id":4}}}"""
        )!!
        assertFalse(made.ofOrder)
        val gone = made.withdrawn(order("""{"id":7,"status":"cancelled","clip":"cancelled","say":null,"title":"로그인 고치기","issue":{"id":4}}"""), 5_000)
        assertEquals(listOf("cancelled", "cancelled", null, 5_000L, "turn"), listOf(gone.kind, gone.clip, gone.say, gone.listenMs, gone.replyTo))
        val late = made.withdrawn(order("""{"id":7,"status":"ended","clip":null,"say":"벌써 시작한 이슈라 그대로 뒀어요.","issue":{"id":4}}"""), 0)
        assertEquals(listOf("order", null, "벌써 시작한 이슈라 그대로 뒀어요.", 0L), listOf(late.kind, late.clip, late.say, late.listenMs))
        assertTrue(late.ofOrder)
    }

    @Test
    fun `a question right after something was put in keeps what was done`() {
        val both = turn(
            """{"id":48,"status":"done","kind":"change","say":"내일 오후 3시 치과 예약을 일정에 넣었어요. '장보기'를 옮길까요? '응, 그렇게 해 줘' 하고 말씀해 주세요.",
            "listen_ms":8000,"reply_to":"change","items":[{"ref":"s9","type":"schedule","title":"치과 예약"}],
            "change":{"id":9,"status":"asked","ask":"'장보기'를 옮길까요?","rows":[{"title":"장보기"}]}}"""
        )!!
        assertEquals("내일 오후 3시 치과 예약을 일정에 넣었어요.", both.lead)
        assertEquals("치과 예약", both.items.single().title)
        val plain = turn("""{"id":49,"status":"done","kind":"change","say":"'장보기'를 옮길까요?","change":{"id":9,"status":"asked","ask":"'장보기'를 옮길까요?"}}""")!!
        assertNull(plain.lead)
        val money = turn("""{"id":50,"status":"done","kind":"change","say":"금액은 화면에 있어요. 기록할까요?","change":{"id":9,"status":"asked","ask":"3만 원을 기록할까요?"}}""")!!
        assertNull(money.lead)
        val again = turn("""{"id":51,"status":"done","kind":"answer","say":"하나예요. 옮길까요?","change":{"id":9,"status":"asked","ask":"옮길까요?"}}""")!!
        assertNull(again.lead)
    }

    @Test
    fun `an issue taken back under a question leaves the question open`() {
        val both = turn(
            """{"id":52,"status":"done","kind":"change","clip":null,"say":"옮길까요?","listen_ms":8000,"reply_to":"change","change":{"id":9,"status":"asked","ask":"옮길까요?"},
            "order":{"id":7,"status":"created","title":"로그인 고치기","issue":{"id":4}}}"""
        )!!
        val gone = both.withdrawn(order("""{"id":7,"status":"cancelled","clip":"cancelled","say":null,"title":"로그인 고치기","issue":{"id":4}}"""), 5_000)
        assertEquals(listOf("change", "cancelled", null, 8_000L, "change"), listOf(gone.kind, gone.clip, gone.say, gone.listenMs, gone.replyTo))
        assertEquals(9L, gone.question!!.id)
        assertTrue(gone.order!!.cancelled && gone.ofOrder)
        assertEquals(0L, both.withdrawn(gone.order!!, 0).listenMs)
    }

    @Test
    fun `a private answer may have a part that everyone can hear`() {
        val turn = turn("""{"id":53,"status":"done","kind":"answer","private":true,"say":"들어올 돈은 두 건, 12만 원이에요.","aloud":"들어올 돈은 두 건이에요."}""")!!
        assertEquals("들어올 돈은 두 건이에요.", turn.aloud)
        assertNull(turn("""{"id":54,"status":"done","kind":"answer","private":true,"say":"12만 원이에요.","aloud":null}""")!!.aloud)
    }

    private fun order(text: String) = VoiceOrder.parse(JSONObject(text))!!

    private val noon = 1_798_081_200_000L

    @Test
    fun `an issue can be cancelled for ten minutes`() {
        val fresh = order("""{"id":7,"status":"created","created_at":"2026-12-24 12:00:00","issue":{"id":4}}""")
        assertEquals(10 * 60_000L, fresh.cancelMs(noon))
        assertEquals(10 * 60_000L, fresh.cancelMs(noon - 5_000))
        assertEquals(60_000L, fresh.cancelMs(noon + 9 * 60_000L))
        assertEquals(0L, fresh.cancelMs(noon + 10 * 60_000L))
        assertEquals(60_000L, fresh.copy(status = "ended").cancelMs(noon + 9 * 60_000L))
        assertEquals(0L, fresh.copy(refused = true).cancelMs(noon))
        assertEquals(0L, fresh.copy(status = "cancelled").cancelMs(noon))
        assertEquals(0L, fresh.copy(issueId = null).cancelMs(noon))
        assertEquals(10 * 60_000L, fresh.copy(createdAt = null).cancelMs(noon))
    }

    @Test
    fun `when an issue begins is shown only if it is not now`() {
        val later = order("""{"id":7,"status":"created","starts_at":"2026-12-28 09:00:00","issue":{"id":4}}""")
        assertEquals("12월 28일 월요일 오전 9:00에 시작", later.begins(noon))
        assertNull(order("""{"id":7,"status":"created","starts_at":"2026-12-24 12:01:15"}""").begins(noon))
        assertNull(order("""{"id":7,"status":"created","starts_at":null}""").begins(noon))
    }

    @Test
    fun `an issue only written down says why`() {
        val parked = order("""{"id":7,"status":"ended","parked":true,"clip":null,"say":"이슈만 적어 두고 시작은 안 했어요.","issue":{"id":4}}""")
        assertTrue(parked.parked)
        assertFalse(order("""{"id":7,"status":"created"}""").parked)
    }

    @Test
    fun `thinking, failed and unheard`() {
        assertTrue(turn("""{"id":1,"status":"thinking"}""")!!.thinking)
        assertTrue(turn("""{"id":1,"status":"failed","kind":"unknown"}""")!!.failed)
        assertTrue(turn("""{"id":1,"status":"done","kind":"ignored"}""")!!.misheard)
        assertNull(turn("""{"message":"no"}"""))
        assertNull(VoiceTurn.parse(null))
        assertNotNull(turn("""{"id":1,"status":"done"}"""))
    }
}
