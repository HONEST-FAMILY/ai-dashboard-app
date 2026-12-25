package com.honestfamily.dashboard.voice

import com.honestfamily.dashboard.act.Act
import com.honestfamily.dashboard.act.Doing
import com.honestfamily.dashboard.act.Step
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceTalkTest {
    private class FakeHost(
        heard: List<Boolean>,
        answers: List<Answer>,
        private val startAnswer: VoiceOrder? = null,
        private val callAt: Int = 0,
        private val againAt: Int = 0,
        private val cut: Boolean = false,
        private val tells: Boolean = true,
        private val presses: Map<String, VoiceTurn?> = emptyMap(),
        private val joins: Boolean = false,
        private val moveAt: Int = 0,
        private val callsAt: Set<Int> = emptySet(),
        private val stopAt: Int = 0,
        private val passes: Long = 1_000,
    ) : TalkHost {
        val log = mutableListOf<String>()
        private val heard = heard.toMutableList()
        private val answers = answers.toMutableList()
        private var count = 0
        private var listened = 0
        private var clock = 0L
        private var pressing: String? = null
        private val left = presses.keys.toMutableList()
        override var stopped = false
            get() = field || pressing != null
        override var dropped = false
        override var called = false
        override var doubtful = false
        override val pressed: Boolean get() = pressing != null

        private fun during(what: String): Boolean {
            if (left.firstOrNull() != what) return false
            pressing = left.removeAt(0)
            return true
        }

        override fun push(): VoiceTurn? {
            log.add("push")
            return presses[pressing].also { pressing = null }
        }

        override fun now(): Long = clock

        override fun joined(): Boolean {
            log.add(if (joins) "joined" else return false)
            return true
        }

        override fun moved() {
            log.add("moved")
        }

        override fun act(turn: VoiceTurn) {
            log.add("act " + turn.doing!!.steps.joinToString(" ") { it.tries.first().name })
        }

        override fun cook(on: Boolean) {
            log.add(if (on) "cook" else "cook over")
        }

        override fun listen(how: Listening, waitMs: Long): Recording? {
            clock += passes
            log.add("listen ${how.name.lowercase()} $waitMs")
            if (during("listen ${how.name.lowercase()}")) return null
            if (++listened == callAt) {
                called = true
                stopped = true
            }
            if (listened == againAt || listened == stopAt) {
                stopped = true
                return null
            }
            if (!heard.removeFirst()) return null
            return Recording("c${++count}", 2_000, cut, moved = listened == moveAt, called = listened in callsAt)
        }

        override fun play(clip: String) {
            if (!stopped) log.add(clip)
            during(clip)
        }

        override fun vanish() {
            log.add("vanish")
        }

        override fun send(recording: Recording): Answer {
            log.add("send ${recording.clientId}")
            return if (during("send ${recording.clientId}")) Answer(null) else answers.removeFirst()
        }

        override fun reply(change: VoiceChange, recording: Recording): Answer {
            log.add("reply ${change.id} ${recording.clientId}")
            return if (during("reply")) Answer(null) else answers.removeFirst()
        }

        override fun show(turn: VoiceTurn) {
            log.add("show ${turn.kind}")
        }

        override fun speak(turn: VoiceTurn): Boolean {
            if (!stopped) (turn.clip ?: turn.say)?.let { log.add("speak $it") }
            if (turn.question != null) during("question")
            return tells && !stopped
        }

        override fun start(order: VoiceOrder): VoiceOrder? {
            log.add("start ${order.id}")
            return startAnswer
        }

        override fun tell(order: VoiceOrder) {
            log.add("tell ${order.say}")
        }

        override fun leave(order: VoiceOrder, cut: Boolean) {
            log.add("leave ${order.id}${if (cut) " cut" else ""}")
        }

        override fun unsent(change: VoiceChange) {
            log.add("unsent ${change.id}")
        }

        override fun refuse(why: Limit, kept: Boolean) {
            log.add("refuse ${listOfNotNull(why.words, why.clip).joinToString(" ")}${if (kept) " kept" else ""}")
        }

        override fun keep(recording: Recording) {
            log.add("keep ${recording.clientId}")
        }

        override fun follow(recording: Recording) {
            log.add("follow ${recording.clientId}")
        }

        override fun drop(recording: Recording) {
            log.add("drop ${recording.clientId}")
        }

        override fun forget(recording: Recording) {
            log.add("forget ${recording.clientId}")
        }
    }

    private fun order(status: String, say: String? = null): VoiceOrder = VoiceOrder.parse(
        JSONObject().put("id", 3).put("client_id", "c1").put("status", status).put("say", say ?: JSONObject.NULL)
            .put("issue", JSONObject().put("id", 7).put("url", "u"))
    )!!

    private fun turn(
        kind: String,
        say: String? = null,
        clip: String? = null,
        listen: Long = 0,
        change: String? = null,
        order: VoiceOrder? = null,
        status: String = "done",
        doing: Doing? = null,
    ): Answer = Answer(
        VoiceTurn(
            id = 1, clientId = "c", status = status, kind = kind, heard = "말", clip = clip, say = say, private = false,
            items = emptyList(), more = 0,
            change = change?.let { VoiceChange(9, it, "move", "옮길까요?", "옮기기", "그대로 두기", "f3", emptyList(), false) },
            order = order, listenMs = listen, replyTo = if (listen == 0L) null else if (change == "asked") "change" else "turn",
            createdAt = null, doing = doing,
        )
    )

    private fun doing(vararg names: String): Doing = Doing("k", false, 120_000, null, names.map { Step(listOf(Act(it, JSONObject()))) })

    private val answer = turn("answer", "2개예요.", listen = 6_000)
    private val question = turn("change", "옮길까요?", listen = 8_000, change = "asked")
    private val made = turn("order", clip = "created", listen = 5_000, order = order("created"))

    private fun run(host: FakeHost, woken: Boolean = false): List<String> {
        VoiceTalk(host, woken).run()
        return host.log
    }

    @Test
    fun `a question waved away in other words is kept and ends the talk`() {
        val host = FakeHost(listOf(true, true), listOf(question, turn("declined", clip = "kept")))
        assertEquals(
            listOf("ready", "listen first 8000", "send c1", "drop c1", "show change", "speak 옮길까요?", "listen reply 8000", "reply 9 c2", "drop c2", "show declined", "speak kept"),
            run(host)
        )
    }

    @Test
    fun `an issue made together with a question starts when the talk ends`() {
        val both = turn("change", "옮길까요?", listen = 8_000, change = "asked", order = order("created"))
        val done = FakeHost(listOf(true, true, false), listOf(both, turn("changed", "옮겼어요.", listen = 5_000, change = "done")), order("ended"))
        assertEquals("start 3", run(done).last())
        val silent = FakeHost(listOf(true, false), listOf(both), order("ended"))
        assertEquals(listOf("kept", "start 3"), run(silent).takeLast(2))
        val cancelled = FakeHost(listOf(true, true), listOf(both, turn("cancelled", clip = "cancelled", order = order("cancelled"))))
        assertTrue(run(cancelled).none { it.startsWith("start") || it.startsWith("leave") })
    }

    @Test
    fun `a question is answered and silence ends the talk`() {
        assertEquals(
            listOf("ready", "listen first 8000", "send c1", "drop c1", "show answer", "speak 2개예요.", "listen more 6000"),
            run(FakeHost(listOf(true, false), listOf(answer)))
        )
    }

    @Test
    fun `it goes on without the call word`() {
        val log = run(FakeHost(listOf(true, true, true, false), listOf(answer, answer, answer)))
        assertEquals(3, log.count { it.startsWith("send") })
        assertEquals(1, log.count { it == "ready" })
        assertEquals("listen more 6000", log.last())
    }

    @Test
    fun `a change is made only through a reply to the question`() {
        val log = run(FakeHost(listOf(true, true, false), listOf(question, turn("changed", "옮겼어요.", listen = 5_000, change = "done"))))
        assertEquals(
            listOf("speak 옮길까요?", "listen reply 8000", "reply 9 c2", "drop c2", "show changed", "speak 옮겼어요.", "listen more 5000"),
            log.takeLast(7)
        )
        assertFalse(log.contains("send c2"))
    }

    @Test
    fun `silence after the question leaves everything as it is`() {
        val log = run(FakeHost(listOf(true, false), listOf(question)))
        assertEquals(listOf("speak 옮길까요?", "listen reply 8000", "kept"), log.takeLast(3))
        assertFalse(log.any { it.startsWith("reply") })
    }

    @Test
    fun `no reply is taken when the question was not heard to the end`() {
        val log = run(FakeHost(listOf(true), listOf(question), tells = false))
        assertEquals("speak 옮길까요?", log.last())
    }

    @Test
    fun `vague words are asked once more and then left`() {
        val unsure = turn("unsure", "다시 말씀해 주세요.", listen = 8_000, change = "asked")
        val left = turn("unsure", clip = "kept", change = "declined")
        val log = run(FakeHost(listOf(true, true, true), listOf(question, unsure, left)))
        assertEquals(
            listOf("reply 9 c2", "drop c2", "show unsure", "speak 다시 말씀해 주세요.", "listen reply 8000", "reply 9 c3", "drop c3", "show unsure", "speak kept"),
            log.takeLast(9)
        )
    }

    @Test
    fun `a reply that cannot be sent changes nothing`() {
        val log = run(FakeHost(listOf(true, true), listOf(question, Answer(null, offline = true))))
        assertEquals(listOf("reply 9 c2", "drop c2", "not_sent", "unsent 9"), log.takeLast(4))
        assertFalse(log.contains("keep c2"))
    }

    @Test
    fun `a reply the server could not read leaves the buttons`() {
        val log = run(FakeHost(listOf(true, true), listOf(question, Answer(null))))
        assertEquals(listOf("reply 9 c2", "drop c2", "not_sent"), log.takeLast(3))
    }

    @Test
    fun `while the company limit is reached the words are kept and the reason is told`() {
        val host = FakeHost(listOf(true), listOf(Answer(null, limit = Limit("한도"))))
        val talk = VoiceTalk(host)
        talk.run()
        assertEquals(listOf("send c1", "keep c1", "refuse 한도 kept"), host.log.takeLast(3))
        assertEquals("limit", talk.result)
    }

    @Test
    fun `the limit in the middle of a talk`() {
        assertEquals(
            listOf("send c2", "keep c2", "refuse 한도 kept"),
            run(FakeHost(listOf(true, true), listOf(answer, Answer(null, limit = Limit("한도"))))).takeLast(3)
        )
        assertEquals(
            listOf("reply 9 c2", "drop c2", "refuse 한도"),
            run(FakeHost(listOf(true, true), listOf(question, Answer(null, limit = Limit("한도"))))).takeLast(3)
        )
        assertEquals(
            listOf("send c2", "drop c2", "refuse 한도", "leave 3"),
            run(FakeHost(listOf(true, true), listOf(made, Answer(null, limit = Limit("한도"))))).takeLast(4)
        )
    }

    @Test
    fun `an empty balance has its own words and a waiting question is not answered again later`() {
        val empty = Answer(null, limit = Limit("잔액이 없어요.", Limit.CREDIT))
        assertEquals(listOf("send c1", "keep c1", "refuse 잔액이 없어요. no_credit kept"), run(FakeHost(listOf(true), listOf(empty))).takeLast(3))
        val full = Answer(null, limit = Limit("한도가 찼어요.", Limit.CAP))
        assertEquals(
            listOf("reply 9 c2", "drop c2", "refuse 한도가 찼어요. over_cap"),
            run(FakeHost(listOf(true, true), listOf(question, full))).takeLast(3)
        )
    }

    @Test
    fun `looking that ends without an answer is told once`() {
        val host = FakeHost(listOf(true), listOf(turn("", clip = "failed", status = "failed")))
        val talk = VoiceTalk(host)
        talk.run()
        assertEquals(listOf("send c1", "drop c1", "show ", "speak failed"), host.log.takeLast(4))
        assertEquals("failed", talk.result)
        val gone = FakeHost(listOf(true), listOf(Answer(null)))
        assertEquals(listOf("send c1", "keep c1", "saved"), run(gone).takeLast(3))
    }

    @Test
    fun `looking that takes too long is followed after the talk`() {
        val host = FakeHost(listOf(true), listOf(Answer(null, late = true)))
        assertEquals(listOf("send c1", "looking", "follow c1"), run(host).takeLast(3))
    }

    @Test
    fun `an order the server already started is not started again`() {
        val ended = turn("order", order = order("ended"))
        val log = run(FakeHost(listOf(true, true), listOf(made, ended)))
        assertEquals("show order", log.last { !it.startsWith("speak") })
        assertFalse(log.contains("start 3"))
    }

    @Test
    fun `an unheard reply that the server ends is ended without a word`() {
        val log = run(FakeHost(listOf(true, true), listOf(question, turn("empty"))))
        assertEquals(listOf("listen reply 8000", "reply 9 c2", "drop c2"), log.takeLast(3))
    }

    @Test
    fun `someone else speaks while permission is waited for, it goes on listening without a word`() {
        val aside = turn("ignored", listen = 8_000, change = "asked")
        val log = run(FakeHost(listOf(true, true, true, false), listOf(question, aside, turn("changed", "옮겼어요.", listen = 5_000, change = "done"))))
        assertEquals(
            listOf(
                "listen reply 8000", "reply 9 c2", "drop c2",
                "listen reply 8000", "reply 9 c3", "drop c3", "show changed", "speak 옮겼어요.", "listen more 5000",
            ),
            log.takeLast(9)
        )
    }

    @Test
    fun `silence after someone else spoke leaves everything as it is`() {
        val aside = turn("ignored", listen = 8_000, change = "asked")
        val log = run(FakeHost(listOf(true, true, false), listOf(question, aside)))
        assertEquals(listOf("drop c2", "listen reply 8000", "kept"), log.takeLast(3))
    }

    @Test
    fun `after a spoken no it goes on listening`() {
        val no = turn("declined", clip = "kept", listen = 5_000)
        val log = run(FakeHost(listOf(true, true, true, false), listOf(question, no, answer)))
        assertEquals(
            listOf("reply 9 c2", "drop c2", "show declined", "speak kept", "listen more 5000", "send c3", "drop c3", "show answer", "speak 2개예요.", "listen more 6000"),
            log.takeLast(10)
        )
    }

    @Test
    fun `asked to wait, it says so and listens longer`() {
        val hold = turn("ignored", "네, 기다릴게요.", listen = 20_000)
        val log = run(FakeHost(listOf(true, true, true, false), listOf(answer, hold, answer)))
        assertEquals(
            listOf("send c2", "drop c2", "speak 네, 기다릴게요.", "listen more 20000", "send c3", "drop c3", "show answer", "speak 2개예요.", "listen more 6000"),
            log.takeLast(9)
        )
        val asked = turn("ignored", "네, 기다릴게요.", listen = 20_000, change = "asked")
        val waiting = run(FakeHost(listOf(true, true, true), listOf(question, asked, turn("declined", clip = "kept"))))
        assertEquals(listOf("speak 네, 기다릴게요.", "listen reply 20000", "reply 9 c3"), waiting.subList(9, 12))
    }

    @Test
    fun `thanked, it says one word and ends`() {
        val thanks = turn("ignored", "네, 대표님.")
        assertEquals(
            listOf("send c2", "drop c2", "speak 네, 대표님."),
            run(FakeHost(listOf(true, true), listOf(answer, thanks))).takeLast(3)
        )
        assertEquals(
            listOf("send c2", "drop c2", "speak 네, 대표님.", "start 3"),
            run(FakeHost(listOf(true, true), listOf(made, thanks))).takeLast(4)
        )
    }

    @Test
    fun `the first words after a call are never answered when they are not for us`() {
        val host = FakeHost(listOf(true), listOf(turn("ignored", "네, 기다릴게요.", listen = 20_000)))
        assertEquals(listOf("ready", "listen called 5000", "send c1", "drop c1", "vanish"), run(host, true))
        val pressed = FakeHost(listOf(true, false), listOf(turn("ignored", "네, 기다릴게요.", listen = 20_000)))
        assertEquals(listOf("send c1", "drop c1", "speak 네, 기다릴게요.", "listen more 20000"), run(pressed).takeLast(4))
    }

    private val begun = turn("ignored", listen = 8_000)

    @Test
    fun `when only a beginning was heard after a call it waits on without a word`() {
        val host = FakeHost(listOf(true, true, false), listOf(begun, answer))
        val talk = VoiceTalk(host, true)
        talk.run()
        assertEquals(
            listOf(
                "ready", "listen called 5000", "send c1", "drop c1",
                "listen called 8000", "send c2", "drop c2", "show answer", "speak 2개예요.", "listen more 6000",
            ),
            host.log
        )
        assertFalse(talk.quiet)
        assertEquals("answer", talk.result)
    }

    @Test
    fun `nothing for us after a beginning ends without a word`() {
        listOf(emptyList(), listOf(turn("ignored")), listOf(turn("empty", clip = "again"))).forEach { next ->
            val host = FakeHost(listOf(true, next.isNotEmpty()), listOf(begun) + next)
            val talk = VoiceTalk(host, true)
            talk.run()
            val heard = if (next.isEmpty()) emptyList() else listOf("send c2", "drop c2")
            assertEquals(listOf("listen called 8000") + heard + "vanish", host.log.drop(4))
            assertTrue(talk.quiet)
        }
    }

    @Test
    fun `asked to wait after a beginning, it says so`() {
        val hold = turn("ignored", "네, 기다릴게요.", listen = 20_000)
        val log = run(FakeHost(listOf(true, true, true, false), listOf(begun, hold, answer)), true)
        assertEquals(
            listOf("listen called 8000", "send c2", "drop c2", "speak 네, 기다릴게요.", "listen more 20000", "send c3"),
            log.subList(4, 10)
        )
    }

    @Test
    fun `words for someone else after the button are waited out without a word`() {
        val aside = turn("ignored", listen = 5_000)
        assertEquals(
            listOf("ready", "listen first 8000", "send c1", "drop c1", "listen first 5000", "send c2", "drop c2", "show answer", "speak 2개예요.", "listen more 6000"),
            run(FakeHost(listOf(true, true, false), listOf(aside, answer)))
        )
        assertEquals(listOf("listen first 5000", "nothing"), run(FakeHost(listOf(true, false), listOf(aside))).takeLast(2))
    }

    @Test
    fun `only beginnings stop by themselves`() {
        val host = FakeHost(List(40) { true }, List(40) { begun })
        val talk = VoiceTalk(host, true)
        talk.run()
        assertEquals(12, host.log.count { it.startsWith("send") })
        assertEquals("vanish", host.log.last())
        assertTrue(talk.quiet)
    }

    private val changed = turn("changed", "옮겼어요.", listen = 5_000, change = "done").turn!!

    @Test
    fun `the button is taken at once and the talk goes on`() {
        val after = listOf("push", "show changed", "speak 옮겼어요.", "listen more 5000", "send c", "drop c", "show answer", "speak 2개예요.", "listen more 6000")
        fun plain(log: List<String>) = log.map { it.replace(Regex(" c\\d$"), " c") }
        val spoken = FakeHost(listOf(true, true, false), listOf(question, answer), presses = mapOf("question" to changed))
        assertEquals(listOf("speak 옮길까요?") + after, plain(run(spoken).takeLast(10)))
        val listening = FakeHost(listOf(true, true, false), listOf(question, answer), presses = mapOf("listen reply" to changed))
        assertEquals(after, plain(run(listening).takeLast(9)))
        val thinking = FakeHost(listOf(true, true, true, false), listOf(question, answer), presses = mapOf("reply" to changed))
        assertEquals(listOf("reply 9 c", "drop c") + after, plain(run(thinking).takeLast(11)))
        val closing = FakeHost(listOf(true, false, true, false), listOf(question, answer), presses = mapOf("kept" to changed))
        assertEquals(listOf("listen reply 8000", "kept") + after, plain(run(closing).takeLast(11)))
    }

    private val back = turn("change", "되돌릴까요?", listen = 8_000, change = "asked").turn!!

    @Test
    fun `taking back by the button asks and listens for permission`() {
        val moved = turn("changed", "옮겼어요.", listen = 5_000, change = "done")
        val host = FakeHost(listOf(true, true, true), listOf(moved, turn("declined", clip = "kept")), presses = mapOf("listen more" to back))
        assertEquals(
            listOf("listen more 5000", "push", "show change", "speak 되돌릴까요?", "listen reply 8000", "reply 9 c2", "drop c2", "show declined", "speak kept"),
            run(host).takeLast(9)
        )
    }

    @Test
    fun `after another answer the open question is asked again and the next words answer it`() {
        val again = turn("answer", "내일은 하나예요. 옮길까요?", listen = 8_000, change = "asked")
        val log = run(FakeHost(listOf(true, true, true, false), listOf(question, again, turn("changed", "옮겼어요.", listen = 5_000, change = "done"))))
        assertEquals(
            listOf(
                "listen reply 8000", "reply 9 c2", "drop c2", "show answer", "speak 내일은 하나예요. 옮길까요?",
                "listen reply 8000", "reply 9 c3", "drop c3", "show changed", "speak 옮겼어요.", "listen more 5000",
            ),
            log.takeLast(11)
        )
        val silent = run(FakeHost(listOf(true, true, false), listOf(question, again)))
        assertEquals(listOf("listen reply 8000", "kept"), silent.takeLast(2))
    }

    @Test
    fun `a money answer shown on the screen goes on with normal listening`() {
        val money = turn("answer", "12만 원이에요.", listen = 6_000)
        val log = run(FakeHost(listOf(true, true, false), listOf(money, answer), tells = false))
        assertEquals(listOf("listen more 6000", "send c2", "drop c2", "show answer", "speak 2개예요.", "listen more 6000"), log.takeLast(6))
    }

    @Test
    fun `words to send by hand stay on the card when they are waved off`() {
        val draft = "자료는 금요일까지 보내 드릴게요."
        val first = Answer(turn("answer", "오후에 보내세요. $draft", listen = 6_000).turn!!.copy(draft = draft))
        val heard = Answer(turn("ignored", "네, 알겠어요.").turn!!.copy(draft = draft))
        val log = run(FakeHost(listOf(true, true), listOf(first, heard)))
        assertEquals(listOf("show answer", "speak 오후에 보내세요. $draft", "listen more 6000", "send c2", "drop c2", "speak 네, 알겠어요."), log.takeLast(6))
    }

    @Test
    fun `the cancel button takes the issue back and the talk goes on`() {
        val gone = turn("cancelled", clip = "cancelled", listen = 5_000, order = order("cancelled")).turn!!
        val listening = FakeHost(listOf(true, true, false), listOf(made, answer), presses = mapOf("listen more" to gone))
        assertEquals(
            listOf("listen more 5000", "push", "show cancelled", "speak cancelled", "listen more 5000", "send c2", "drop c2", "show answer", "speak 2개예요.", "listen more 6000"),
            run(listening).takeLast(10)
        )
        val quiet = FakeHost(listOf(true, false), listOf(made), presses = mapOf("listen more" to gone))
        assertEquals(listOf("speak cancelled", "listen more 5000"), run(quiet).takeLast(2))
        val lost = FakeHost(listOf(true), listOf(made), presses = mapOf("listen more" to null))
        assertEquals("push", run(lost).last { !it.startsWith("start") })
    }

    @Test
    fun `the cancel button under a question takes the issue back and waits for the answer`() {
        val both = turn("change", "옮길까요?", listen = 8_000, change = "asked", order = order("created"))
        val gone = both.turn!!.withdrawn(order("cancelled").copy(clip = "cancelled"), 5_000)
        val log = run(FakeHost(listOf(true, true), listOf(both, turn("changed", "옮겼어요.")), presses = mapOf("listen reply" to gone)))
        val at = log.indexOf("push")
        assertEquals(listOf("push", "show change", "speak cancelled", "listen reply 8000", "reply 9 c2"), log.subList(at, at + 5))
        assertTrue(log.none { it.startsWith("start") })
    }

    @Test
    fun `an issue that already began stays, says why and the talk goes on`() {
        val kept = turn("order", "벌써 시작한 이슈라 그대로 뒀어요.", listen = 5_000, order = order("ended")).turn!!
        val log = run(FakeHost(listOf(true, false), listOf(made), presses = mapOf("listen more" to kept)))
        assertEquals(listOf("push", "show order", "speak 벌써 시작한 이슈라 그대로 뒀어요.", "listen more 5000"), log.takeLast(4))
    }

    @Test
    fun `words on their way when the button is pressed are answered later`() {
        val moved = turn("changed", "옮겼어요.", listen = 5_000, change = "done")
        val host = FakeHost(listOf(true, true, false), listOf(moved), presses = mapOf("send c2" to back))
        assertEquals(
            listOf("send c2", "follow c2", "push", "show change", "speak 되돌릴까요?", "listen reply 8000", "kept"),
            run(host).takeLast(7)
        )
    }

    @Test
    fun `a button that could not be sent ends the talk`() {
        val log = run(FakeHost(listOf(true), listOf(question), presses = mapOf("listen reply" to null)))
        assertEquals(listOf("listen reply 8000", "push"), log.takeLast(2))
    }

    @Test
    fun `an issue allowed by the button starts when the talk ends`() {
        val allowed = turn("order", clip = "created", listen = 5_000, order = order("created")).turn!!
        val log = run(FakeHost(listOf(true, false), listOf(question), presses = mapOf("question" to allowed)))
        assertEquals(listOf("push", "show order", "speak created", "listen more 5000", "start 3"), log.takeLast(5))
    }

    @Test
    fun `a slow answer comes later as a notice`() {
        val host = FakeHost(listOf(true), listOf(Answer(null, late = true)))
        val talk = VoiceTalk(host)
        talk.run()
        assertEquals(listOf("send c1", "looking", "follow c1"), host.log.takeLast(3))
        assertEquals("late", talk.result)
    }

    @Test
    fun `an order is made and started when nothing is added`() {
        assertEquals(
            listOf("ready", "listen first 8000", "send c1", "drop c1", "show order", "speak created", "listen more 5000", "start 3"),
            run(FakeHost(listOf(true, false), listOf(made)))
        )
    }

    @Test
    fun `cancel right after it was made`() {
        val log = run(FakeHost(listOf(true, true), listOf(made, turn("cancelled", clip = "cancelled", order = order("cancelled")))))
        assertEquals(listOf("send c2", "drop c2", "show cancelled", "speak cancelled"), log.takeLast(4))
        assertFalse(log.contains("start 3"))
    }

    @Test
    fun `cancelled without the order in the answer does not start either`() {
        assertFalse(run(FakeHost(listOf(true, true), listOf(made, turn("cancelled", clip = "cancelled")))).contains("start 3"))
    }

    @Test
    fun `adding words keeps listening and then starts`() {
        val added = turn("order", clip = "added", listen = 5_000, order = order("created"))
        val log = run(FakeHost(listOf(true, true, false), listOf(made, added)))
        assertEquals(listOf("send c2", "drop c2", "show order", "speak added", "listen more 5000", "start 3"), log.takeLast(6))
    }

    @Test
    fun `talking about something else after an order still starts it`() {
        val log = run(FakeHost(listOf(true, true, false), listOf(made, answer)))
        assertEquals("start 3", log.last())
    }

    @Test
    fun `noise after an order is not a cancel`() {
        val log = run(FakeHost(listOf(true, true), listOf(made, turn("ignored"))))
        assertEquals(listOf("send c2", "drop c2", "start 3"), log.takeLast(3))
    }

    @Test
    fun `when the words after an order cannot be sent it waits instead of starting`() {
        val log = run(FakeHost(listOf(true, true), listOf(made, Answer(null, offline = true))))
        assertEquals(listOf("send c2", "drop c2", "more_failed", "leave 3"), log.takeLast(4))
    }

    @Test
    fun `slow words after an order wait instead of starting`() {
        val log = run(FakeHost(listOf(true, true), listOf(made, Answer(null, late = true))))
        assertEquals(listOf("send c2", "looking", "follow c2", "leave 3"), log.takeLast(4))
    }

    @Test
    fun `an unknown project without an answer is told where it went`() {
        val asked = turn("order", clip = "which_project", listen = 8_000, order = order("need_project"))
        val placed = order("created", "어디인지 몰라서 어니스트패밀리에 넣었어요.")
        val log = run(FakeHost(listOf(true, false), listOf(asked), placed))
        assertEquals(listOf("speak which_project", "listen more 8000", "start 3", "tell 어디인지 몰라서 어니스트패밀리에 넣었어요."), log.takeLast(4))
    }

    @Test
    fun `an issue left without a project is told and not started`() {
        val asked = turn("order", clip = "which_project", listen = 8_000, order = order("need_project"))
        val log = run(FakeHost(listOf(true, false), listOf(asked), order("ended", "이슈만 적어 두고 시작은 안 했어요.")))
        assertEquals(listOf("listen more 8000", "start 3", "tell 이슈만 적어 두고 시작은 안 했어요."), log.takeLast(3))
    }

    @Test
    fun `cancelled by voice it goes on listening`() {
        val gone = turn("cancelled", "'로그인 고치기' 이슈를 취소했어요.", listen = 5_000, order = order("cancelled"))
        val log = run(FakeHost(listOf(true, true, false), listOf(made, gone)))
        assertEquals(listOf("show cancelled", "speak '로그인 고치기' 이슈를 취소했어요.", "listen more 5000"), log.takeLast(3))
    }

    @Test
    fun `nothing said closes politely`() {
        assertEquals(listOf("ready", "listen first 8000", "nothing"), run(FakeHost(listOf(false), emptyList())))
    }

    @Test
    fun `not understood is asked once more with a new recording`() {
        listOf(turn("empty"), turn("ignored"), Answer(null, unreadable = true)).forEach {
            assertEquals(
                listOf("ready", "listen first 8000", "send c1", "drop c1", "again", "listen first 8000", "send c2", "drop c2", "nothing"),
                run(FakeHost(listOf(true, true), listOf(it, it)))
            )
        }
    }

    @Test
    fun `called by a sound and nothing said, it ends without a word`() {
        val host = FakeHost(listOf(false), emptyList())
        val talk = VoiceTalk(host, true)
        talk.run()
        assertEquals(listOf("ready", "listen called 5000", "vanish"), host.log)
        assertTrue(talk.quiet)
        assertEquals("nothing", talk.result)
    }

    @Test
    fun `called by a sound and no words for us, it ends without a word`() {
        listOf(turn("empty"), turn("ignored")).forEach {
            val host = FakeHost(listOf(true), listOf(it))
            val talk = VoiceTalk(host, true)
            talk.run()
            assertEquals(listOf("ready", "listen called 5000", "send c1", "drop c1", "vanish"), host.log)
            assertTrue(talk.quiet)
            assertEquals("misheard", talk.result)
        }
    }

    @Test
    fun `words the server could not read are asked once more after a call`() {
        val unread = Answer(null, unreadable = true)
        assertEquals(
            listOf("ready", "listen called 5000", "send c1", "drop c1", "again", "listen called 5000", "send c2", "drop c2", "vanish"),
            run(FakeHost(listOf(true, true), listOf(unread, unread)), true)
        )
        assertEquals(
            listOf("again", "listen called 5000", "vanish"),
            run(FakeHost(listOf(true, false), listOf(unread)), true).takeLast(3)
        )
    }

    @Test
    fun `after a doubtful call unreadable words end it at once`() {
        val host = FakeHost(listOf(true), listOf(Answer(null, unreadable = true))).apply { doubtful = true }
        assertEquals(listOf("ready", "listen called 5000", "send c1", "drop c1", "vanish"), run(host, true))
    }

    @Test
    fun `after a call the talk itself is the same`() {
        val host = FakeHost(listOf(true, true, false), listOf(question, turn("changed", "옮겼어요.", listen = 5_000, change = "done")))
        val talk = VoiceTalk(host, true)
        talk.run()
        assertEquals(
            listOf("ready", "listen called 5000", "send c1", "drop c1", "show change", "speak 옮길까요?", "listen reply 8000", "reply 9 c2"),
            host.log.take(8)
        )
        assertEquals("listen more 5000", host.log.last())
        assertFalse(talk.quiet)
    }

    @Test
    fun `called again while the first words are recorded, nothing is counted as quiet`() {
        val host = FakeHost(listOf(true), emptyList(), againAt = 1)
        val talk = VoiceTalk(host, true)
        talk.run()
        assertEquals(listOf("ready", "listen called 5000"), host.log)
        assertFalse(talk.quiet)
    }

    @Test
    fun `without internet the first words are kept for later`() {
        assertEquals(listOf("send c1", "keep c1", "saved_offline"), run(FakeHost(listOf(true), listOf(Answer(null, offline = true)))).takeLast(3))
        assertEquals(listOf("send c1", "keep c1", "saved"), run(FakeHost(listOf(true), listOf(Answer(null)))).takeLast(3))
    }

    @Test
    fun `an answer that failed on the server is said and not started`() {
        val log = run(FakeHost(listOf(true), listOf(turn("unknown", clip = "failed", status = "failed"))))
        assertEquals(listOf("show unknown", "speak failed"), log.takeLast(2))
    }

    @Test
    fun `giving up while it is being sent leaves nothing behind`() {
        val host = FakeHost(listOf(true), listOf(made)).apply { dropped = true }
        assertEquals(listOf("ready", "listen first 8000", "send c1", "forget c1"), run(host))
    }

    @Test
    fun `a phone call in the middle of an order registers it without starting`() {
        val host = FakeHost(listOf(true), listOf(made), callAt = 1, cut = true)
        assertEquals(listOf("ready", "listen first 8000", "send c1", "drop c1", "show order", "leave 3 cut"), run(host))
    }

    @Test
    fun `a phone call after the order leaves the choice in the notice`() {
        val host = FakeHost(listOf(true, true), listOf(made), callAt = 2)
        assertEquals(listOf("speak created", "listen more 5000", "drop c2", "leave 3"), run(host).takeLast(4))
    }

    @Test
    fun `a phone call after the question does not count as an answer`() {
        val host = FakeHost(listOf(true, true), listOf(question), callAt = 2)
        val log = run(host)
        assertFalse(log.any { it.startsWith("reply") })
        assertTrue(log.last() == "drop c2")
    }

    @Test
    fun `an endless talk stops by itself`() {
        val log = run(FakeHost(List(40) { true }, List(40) { answer }))
        assertEquals(13, log.count { it.startsWith("send") })
    }

    @Test
    fun `called again while the first words are recorded, the old talk just ends`() {
        assertEquals(listOf("ready", "listen first 8000"), run(FakeHost(listOf(true), emptyList(), againAt = 1)))
    }

    @Test
    fun `called again instead of a permission answer, nothing is sent or done`() {
        assertEquals(
            listOf("ready", "listen first 8000", "send c1", "drop c1", "show change", "speak 옮길까요?", "listen reply 8000"),
            run(FakeHost(listOf(true, true), listOf(question), againAt = 2))
        )
    }

    @Test
    fun `called again after an order, the order starts as usual`() {
        val log = run(FakeHost(listOf(true, true), listOf(made), againAt = 2))
        assertEquals(listOf("listen more 5000", "start 3"), log.takeLast(2))
    }

    @Test
    fun `words said in one breath with the call are taken without asking for them`() {
        val host = FakeHost(listOf(true, false), listOf(answer), joins = true)
        assertEquals(
            listOf("joined", "listen called 1500", "send c1", "drop c1", "show answer", "speak 2개예요.", "listen more 6000"),
            run(host, true)
        )
        assertEquals("ready", run(FakeHost(listOf(true, false), listOf(answer), joins = true)).first())
    }

    @Test
    fun `when it was only noise that followed the call it asks for the words after all`() {
        listOf(turn("empty"), turn("ignored", "네, 기다릴게요."), Answer(null, unreadable = true)).forEach {
            assertEquals(
                listOf("joined", "listen called 1500", "send c1", "drop c1", "ready", "listen called 5000", "send c2", "drop c2", "show answer"),
                run(FakeHost(listOf(true, true, false), listOf(it, answer), joins = true), true).take(9)
            )
            assertEquals(
                listOf("ready", "listen called 5000", "vanish"),
                run(FakeHost(listOf(true, false), listOf(it), joins = true), true).takeLast(3)
            )
        }
        val silent = FakeHost(listOf(false, false), emptyList(), joins = true)
        assertEquals(listOf("joined", "listen called 1500", "ready", "listen called 5000", "vanish"), run(silent, true))
        val doubtful = FakeHost(listOf(true), listOf(turn("empty")), joins = true).apply { doubtful = true }
        assertEquals(listOf("joined", "listen called 1500", "send c1", "drop c1", "vanish"), run(doubtful, true))
    }

    @Test
    fun `stopped while the joined words are recorded it says nothing more`() {
        assertEquals(listOf("joined", "listen called 1500"), run(FakeHost(listOf(true), emptyList(), joins = true, stopAt = 1), true))
    }

    @Test
    fun `a beginning in one breath with the call is waited on as always`() {
        val host = FakeHost(listOf(true, true, false), listOf(begun, answer), joins = true)
        assertEquals(listOf("joined", "listen called 1500", "send c1", "drop c1", "listen called 8000", "send c2"), run(host, true).take(6))
    }

    @Test
    fun `what the phone did by itself is not sent and ends the talk`() {
        val host = FakeHost(listOf(true), emptyList(), joins = true, moveAt = 1)
        val talk = VoiceTalk(host, true)
        talk.run()
        assertEquals(listOf("joined", "listen called 1500", "moved"), host.log)
        assertEquals("move", talk.result)
        assertFalse(talk.quiet)
    }

    @Test
    fun `what the server asked for is done after the words and before listening on`() {
        val next = turn("act", "틀게요.", listen = 5_000, doing = doing("open"))
        assertEquals(
            listOf("show act", "speak 틀게요.", "act open", "listen more 5000"),
            run(FakeHost(listOf(true, false), listOf(next))).takeLast(4)
        )
        assertEquals(listOf("show act", "act key"), run(FakeHost(listOf(true), listOf(turn("act", doing = doing("key"))))).takeLast(2))
        val both = turn("order", clip = "created", order = order("created"), doing = doing("timer"))
        assertEquals(listOf("speak created", "act timer", "start 3"), run(FakeHost(listOf(true), listOf(both))).takeLast(3))
    }

    private val recipe = turn("answer", "양파를 써세요.", doing = doing("recipe"))
    private val step = turn("answer", "물을 부으세요.", doing = doing("recipe"))
    private val cooked = turn("answer", "맛있게 드세요.", doing = doing("recipe_end"))

    @Test
    fun `while a recipe is read it listens without the call word`() {
        assertEquals(
            listOf(
                "speak 양파를 써세요.", "act recipe", "cook", "listen cooking 180000", "send c2", "drop c2",
                "show answer", "speak 물을 부으세요.", "act recipe", "listen cooking 180000", "cook over",
            ),
            run(FakeHost(listOf(true, true, false), listOf(recipe, step))).takeLast(11)
        )
    }

    @Test
    fun `a recipe may be longer than a usual talk`() {
        val host = FakeHost(List(40) { true } + false, List(40) { step })
        val log = run(host)
        assertEquals(40, log.count { it.startsWith("send") })
        assertEquals(1, log.count { it == "cook" })
        assertEquals("cook over", log.last())
    }

    @Test
    fun `the last step ends the listening`() {
        assertEquals(
            listOf("listen cooking 180000", "send c2", "drop c2", "show answer", "speak 맛있게 드세요.", "act recipe_end", "cook over"),
            run(FakeHost(listOf(true, true), listOf(recipe, cooked))).takeLast(7)
        )
        val more = turn("answer", "맛있게 드세요.", listen = 6_000, doing = doing("recipe_end"))
        assertEquals(listOf("cook over", "listen more 6000"), run(FakeHost(listOf(true, true, false), listOf(recipe, more))).takeLast(2))
    }

    @Test
    fun `kitchen noise is passed over without a word and does not make it listen longer`() {
        val noise = listOf(turn("empty"), turn("ignored", "네, 기다릴게요."), Answer(null, unreadable = true))
        val log = run(FakeHost(List(4) { true } + false, listOf(recipe) + noise))
        assertEquals(
            listOf(
                "listen cooking 180000", "send c2", "drop c2", "listen cooking 179000", "send c3", "drop c3",
                "listen cooking 178000", "send c4", "drop c4", "listen cooking 177000", "cook over",
            ),
            log.takeLast(11)
        )
        val long = run(FakeHost(List(40) { true }, listOf(recipe) + List(39) { turn("empty") }, passes = 60_000))
        assertEquals(listOf("listen cooking 180000", "listen cooking 120000", "listen cooking 60000"), long.filter { it.startsWith("listen cooking") })
        assertEquals("cook over", long.last())
    }

    @Test
    fun `only the call word while cooking is answered with ready`() {
        val log = run(FakeHost(listOf(true, true, false), listOf(recipe, turn("empty")), callsAt = setOf(2)))
        assertEquals(listOf("send c2", "drop c2", "ready", "listen cooking 179000", "cook over"), log.takeLast(5))
    }

    @Test
    fun `an answer to another question goes on with the recipe`() {
        val log = run(FakeHost(listOf(true, true, false), listOf(recipe, answer)))
        assertEquals(listOf("show answer", "speak 2개예요.", "listen cooking 180000", "cook over"), log.takeLast(4))
    }

    @Test
    fun `a question in the middle of a recipe is asked as always`() {
        val log = run(FakeHost(listOf(true, true, true, false), listOf(recipe, question, turn("changed", "옮겼어요.", listen = 5_000, change = "done"))))
        assertEquals(
            listOf("speak 옮길까요?", "listen reply 8000", "reply 9 c3", "drop c3", "show changed", "speak 옮겼어요.", "listen cooking 180000", "cook over"),
            log.takeLast(8)
        )
        val silent = run(FakeHost(listOf(true, true, false, false), listOf(recipe, question)))
        assertEquals(listOf("listen reply 8000", "kept", "listen cooking 180000", "cook over"), silent.takeLast(4))
    }

    @Test
    fun `without internet a recipe says so and keeps nothing for later`() {
        val log = run(FakeHost(listOf(true, true, true, false), listOf(recipe, Answer(null, offline = true), step)))
        assertEquals(listOf("send c2", "drop c2", "not_sent", "listen cooking 179000", "send c3", "drop c3", "show answer"), log.subList(9, 16))
        assertTrue(log.none { it.startsWith("keep") })
    }

    @Test
    fun `a slow answer while cooking comes later and the listening goes on`() {
        val log = run(FakeHost(listOf(true, true, false), listOf(recipe, Answer(null, late = true))))
        assertEquals(listOf("send c2", "looking", "follow c2", "listen cooking 179000", "cook over"), log.takeLast(5))
    }

    @Test
    fun `the limit while cooking ends it`() {
        val log = run(FakeHost(listOf(true, true), listOf(recipe, Answer(null, limit = Limit("한도")))))
        assertEquals(listOf("send c2", "drop c2", "refuse 한도", "cook over"), log.takeLast(4))
    }

    @Test
    fun `stopped while cooking it is over at once`() {
        assertEquals(listOf("listen cooking 180000", "cook over"), run(FakeHost(listOf(true, true), listOf(recipe), stopAt = 2)).takeLast(2))
        val phoned = run(FakeHost(listOf(true, true), listOf(recipe), callAt = 2))
        assertEquals(listOf("listen cooking 180000", "drop c2", "cook over"), phoned.takeLast(3))
    }

    @Test
    fun `a button pressed while cooking is taken and the recipe goes on`() {
        val log = run(FakeHost(listOf(true, false), listOf(recipe), presses = mapOf("listen cooking" to changed)))
        assertEquals(listOf("listen cooking 180000", "push", "show changed", "speak 옮겼어요.", "listen cooking 180000", "cook over"), log.takeLast(6))
    }
}
