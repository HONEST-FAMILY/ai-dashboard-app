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
    fun `what the phone has to do is inside`() {
        val turn = turn(
            """{"id":40,"status":"done","kind":"act","say":null,"clip":null,"voice":false,"listen_ms":0,
            "do":{"key":"k9","when":"unlocked","for_s":60,"sound":"done","acts":[{"tries":[{"act":"open","url":"https://a"},{"act":"launch","app":"b"}]},{"tries":[]}]}}"""
        )!!
        val doing = turn.doing!!
        assertEquals("k9", doing.key)
        assertTrue(doing.unlocked)
        assertEquals(60_000L, doing.forMs)
        assertEquals("done", doing.sound)
        assertEquals(listOf("open", "launch"), doing.steps.single().tries.map { it.name })
        assertTrue(turn.wordless)
        assertFalse(turn.voice)
        val plain = turn("""{"id":41,"status":"done","kind":"answer","say":"네","voice":true,"do":null}""")!!
        assertNull(plain.doing)
        assertFalse(plain.wordless)
        assertTrue(plain.voice)
        assertFalse(turn("""{"id":42,"status":"done","kind":"order","clip":"created"}""")!!.wordless)
    }

    @Test
    fun `a short label stands on the card only when nothing is said`() {
        val turn = turn(
            """{"id":43,"status":"done","kind":"answer","say":null,"clip":null,"note":"유튜브 여는 중","items":[],"voice":false,
            "do":{"key":"k","when":"now","sound":"done","acts":[{"tries":[{"act":"launch","app":"b"}]}]}}"""
        )!!
        assertEquals("유튜브 여는 중", turn.note)
        assertNull(turn.words)
        assertNull(turn.voiced)
        assertTrue(turn.wordless)
        assertEquals("네, 걸게요.", turn("""{"id":44,"status":"done","kind":"answer","say":"네, 걸게요.","note":"엄마 전화"}""")!!.words)
        assertNull(turn("""{"id":45,"status":"done","kind":"answer","say":"네","note":null}""")!!.note)
    }

    @Test
    fun `why the phone could not do it`() {
        val turn = turn("""{"id":46,"status":"done","kind":"answer","say":"네, 걸게요.","spoken":"네, 걸게요","note":"엄마 전화","needs":["contacts"]}""")!!
        val told = Told.parse(JSONObject("""{"say":"앱 설정에서 전화 걸기를 허락해 주세요.","needs":["calls","overlay"]}"""))
        val done = turn.done(told)
        assertEquals("앱 설정에서 전화 걸기를 허락해 주세요.", done.words)
        assertEquals("앱 설정에서 전화 걸기를 허락해 주세요.", done.voiced)
        assertEquals(listOf("contacts", Need.DIAL, "overlay"), done.needs)
        assertEquals("네, 걸게요.", turn.done(Told(null, listOf("titles"))).words)
        for (nothing in listOf(null, JSONObject(), JSONObject("""{"say":null,"needs":[]}"""), JSONObject("""{"say":" ","needs":null}"""))) {
            assertNull(Told.parse(nothing).say)
            assertEquals(emptyList<String>(), Told.parse(nothing).needs)
        }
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

    @Test
    fun `words to send by hand stand apart from what is said about them`() {
        val draft = "안녕하세요, 자료는 금요일까지 보내 드릴게요. 늦어서 죄송해요."
        fun words(say: String?) = turn(JSONObject().put("id", 55).put("status", "done").put("kind", "answer").put("say", say ?: JSONObject.NULL).put("draft", draft).toString())!!.words
        assertEquals("오전은 바쁘시니 오후에 보내세요.", words("오전은 바쁘시니 오후에 보내세요. $draft"))
        assertEquals("이렇게 보내 보세요", words("이렇게 보내 보세요: “안녕하세요 자료는 금요일까지 보내 드릴게요, 늦어서 죄송해요”"))
        assertEquals("이렇게 보내 보세요", words(draft))
        assertEquals("이렇게 보내 보세요", words("‘$draft’라고 보내세요"))
        assertEquals("이렇게 보내 보세요", words(null))
        assertEquals("오후에 보내세요.", words("오후에 보내세요. ${draft.take(20)}…"))
        assertEquals("두 가지로 써 봤어요.", words("두 가지로 써 봤어요."))
        val plain = turn("""{"id":56,"status":"done","kind":"answer","say":"오늘은 2개예요.","draft":null}""")!!
        assertEquals("오늘은 2개예요.", plain.words)
        assertNull(plain.draft)
    }

    @Test
    fun `words to send by hand stay on the card after they are waved off`() {
        val off = turn("""{"id":57,"status":"done","kind":"declined","clip":"kept","say":null,"draft":"자료는 금요일까지 보내 드릴게요."}""")!!
        assertEquals(listOf("그대로 뒀어요", "자료는 금요일까지 보내 드릴게요.", 18), listOf(off.words, off.draft, off.letters))
        val heard = turn("""{"id":58,"status":"done","kind":"ignored","say":"네, 알겠어요.","draft":"자료는 금요일까지 보내 드릴게요."}""")!!
        assertTrue(heard.misheard)
        assertEquals("네, 알겠어요.", heard.words)
        val long = turn("""{"id":59,"status":"done","kind":"answer","say":"오후에 보내세요. 자료는 금요일까지 보내 드릴게요.","draft":"자료는 금요일까지 보내 드릴게요."}""")!!
        assertEquals(28, long.letters)
    }

    @Test
    fun `a line that only adds something has no arrow`() {
        assertEquals("→ 26일", ChangeRow("치과 예약", "24일", "26일").next)
        assertEquals("덧붙일 말: 주차가 안 돼요", ChangeRow("치과 예약", null, "덧붙일 말: 주차가 안 돼요").next)
        assertNull(ChangeRow("치과 예약", "24일", null).next)
    }

    @Test
    fun `an issue taken back by the button can be put back`() {
        val made = turn("""{"id":60,"status":"done","kind":"order","clip":"created","listen_ms":5000,"order":{"id":7,"status":"created","title":"로그인 고치기","issue":{"id":4}}}""")!!
        val back = """"change":{"id":12,"status":"done","kind":"cancel","done":"'로그인 고치기' 이슈를 취소했어요.","undoable":true}"""
        val gone = order("""{"id":7,"status":"cancelled","clip":"cancelled","say":null,"title":"로그인 고치기","issue":null,$back}""")
        assertEquals(12L, gone.back!!.id)
        assertEquals(12L, made.after(gone).change!!.id)
        assertEquals(listOf<Any?>("cancelled", 12L, 5_000L), made.withdrawn(gone, 5_000).let { listOf(it.kind, it.change!!.id, it.listenMs) })
        val asked = made.copy(change = VoiceChange.parse(JSONObject("""{"id":9,"status":"asked","ask":"옮길까요?"}""")))
        assertEquals(9L, asked.after(gone).question!!.id)
        assertNull(made.after(order("""{"id":7,"status":"cancelled","change":null}""")).change)
        assertNull(order("""{"id":7,"status":"cancelled","change":{"id":12,"status":"done","kind":"cancel","undoable":false}}""").back)
        assertNull(order("""{"id":7,"status":"ended","issue":{"id":4},$back}""").back)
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

    @Test
    fun `the server asks to look in the phone`() {
        val turn = turn(
            """{"id":51,"client_id":"c","status":"look","kind":null,"heard":"어제 은행에서 온 문자 뭐야?",
            "look":{"key":"h2k","asks":[{"id":"a1","what":"messages","who":{"names":["은행"],"phones":[]},"words":["은행"],"limit":20}]}}"""
        )!!
        assertTrue(turn.looking)
        assertTrue(turn.pending)
        assertFalse(turn.thinking)
        assertFalse(turn.addressed)
        assertFalse(turn.misheard)
        assertEquals("h2k", turn.look!!.getString("key"))
        assertTrue(turn("""{"id":1,"status":"thinking"}""")!!.pending)
        assertFalse(turn("""{"id":1,"status":"done","kind":"answer"}""")!!.pending)
    }

    @Test
    fun `an answer about the phone is covered like money`() {
        val own = turn("""{"id":1,"status":"done","kind":"answer","say":"문자가 왔어요.","personal":true}""")!!
        assertTrue(own.personal)
        assertTrue(own.covered)
        assertFalse(own.private)
        assertTrue(turn("""{"id":1,"status":"done","private":true}""")!!.covered)
        val plain = turn("""{"id":1,"status":"done","kind":"answer"}""")!!
        assertFalse(plain.covered)
        assertEquals(emptyList<String>(), plain.needs)
        assertEquals(emptyList<TurnFile>(), plain.send)
        assertNull(plain.look)
    }

    @Test
    fun `what has to be pressed and what is sent after it`() {
        val turn = turn(
            """{"id":1,"status":"done","kind":"order","needs":["recordings","voice",""],"send":[
            {"ref":"rec:456","key":"k1","to":"/voice/orders/12/files","what":"recording"},
            {"ref":"img:9","key":"k2","to":"https://elsewhere/files","what":"photo"},{"ref":"img:10","to":"/voice/orders/12/files"}]}"""
        )!!
        assertEquals(listOf("recordings", "voice"), turn.needs)
        assertEquals(listOf(TurnFile("rec:456", "k1", "/voice/orders/12/files", "recording")), turn.send)
    }

    @Test
    fun `a letter is shown whole and only a part of it is read aloud`() {
        val turn = turn(
            """{"id":1,"status":"done","kind":"answer","personal":true,"spoken":"도서관에서 온 문자예요. 책이 도착했다고 해요.",
            "say":"도서관에서 온 문자예요.\n\n[Web발신]\n김하늘님, 책이 도착했어요.\n\n찾으러 오세요."}"""
        )!!
        assertEquals("도서관에서 온 문자예요. 책이 도착했다고 해요.", turn.voiced)
        assertEquals("도서관에서 온 문자예요.", turn.head)
        assertEquals("[Web발신]\n김하늘님, 책이 도착했어요.\n\n찾으러 오세요.", turn.body)
        val plain = turn("""{"id":1,"status":"done","kind":"answer","say":"두 개예요.\n장보기와 치과예요."}""")!!
        assertEquals(plain.say, plain.voiced)
        assertEquals(plain.say, plain.head)
        assertNull(plain.body)
        val order = VoiceOrder.parse(JSONObject("""{"id":7,"status":"created","say":"이슈로 등록했어요."}"""))!!
        assertEquals("이슈로 등록했어요.", turn.copy(order = order).after(order).voiced)
    }

    @Test
    fun `why the AI cannot answer`() {
        fun limit(text: String) = Limit.of(JSONObject(text))
        val credit = limit("""{"message":"AI 잔액이 없어요.","reason":"limit","limit":"credit","url":"https://pay.example/1"}""")!!
        assertEquals(Limit("AI 잔액이 없어요.", "credit", "https://pay.example/1"), credit)
        assertEquals("no_credit", credit.clip)
        val cap = limit("""{"message":"한도가 찼어요.","reason":"limit","limit":"cap"}""")!!
        assertEquals("https://aistudio.google.com/spend", cap.url)
        assertEquals("over_cap", cap.clip)
        val old = limit("""{"message":"회사 AI 사용 한도가 차서 지금은 답할 수 없어요.","reason":"limit"}""")!!
        assertNull(old.kind)
        assertNull(old.url)
        assertNull(old.clip)
        assertNull(limit("""{"reason":"limit","limit":"rate"}""")!!.kind)
        assertTrue(limit("""{"reason":"limit"}""")!!.words.isNotEmpty())
        assertNull(limit("""{"message":"잠깐 안 돼요."}"""))
        assertEquals("https://aistudio.google.com/billing", Limit.url("credit", "javascript:1"))
    }

    @Test
    fun `news from the server`() {
        val news = VoiceNews.read(
            """{"data":[{"id":"credit-20261225","title":"AI 잔액이 4만 8천 원 남았어요","text":"눌러서 충전하는 곳을 열 수 있어요",
            "url":"https://aistudio.google.com/billing","at":1766670000000},{"id":"x"},{"title":"이름 없음"}]}"""
        )
        assertEquals(listOf("credit-20261225"), news.map { it.id })
        assertEquals("눌러서 충전하는 곳을 열 수 있어요", news.single().text)
        assertEquals(emptyList<VoiceNews>(), VoiceNews.read("""{"data":[]}"""))
    }
}
