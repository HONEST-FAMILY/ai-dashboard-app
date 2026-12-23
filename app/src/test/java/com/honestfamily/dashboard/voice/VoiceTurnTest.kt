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
