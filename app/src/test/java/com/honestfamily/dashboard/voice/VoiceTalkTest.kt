package com.honestfamily.dashboard.voice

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
    ) : TalkHost {
        val log = mutableListOf<String>()
        private val heard = heard.toMutableList()
        private val answers = answers.toMutableList()
        private var count = 0
        private var listened = 0
        override var stopped = false
        override var dropped = false
        override var called = false
        override var doubtful = false

        override fun listen(how: Listening, waitMs: Long): Recording? {
            log.add("listen ${how.name.lowercase()} $waitMs")
            if (++listened == callAt) {
                called = true
                stopped = true
            }
            if (listened == againAt) {
                stopped = true
                return null
            }
            return if (heard.removeFirst()) Recording("c${++count}", 2_000, cut) else null
        }

        override fun play(clip: String) {
            if (!stopped) log.add(clip)
        }

        override fun vanish() {
            log.add("vanish")
        }

        override fun send(recording: Recording): Answer {
            log.add("send ${recording.clientId}")
            return answers.removeFirst()
        }

        override fun reply(change: VoiceChange, recording: Recording): Answer {
            log.add("reply ${change.id} ${recording.clientId}")
            return answers.removeFirst()
        }

        override fun show(turn: VoiceTurn) {
            log.add("show ${turn.kind}")
        }

        override fun speak(turn: VoiceTurn): Boolean {
            if (!stopped) log.add("speak ${turn.clip ?: turn.say}")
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

        override fun refuse(why: String, kept: Boolean) {
            log.add("refuse $why${if (kept) " kept" else ""}")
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
    ): Answer = Answer(
        VoiceTurn(
            id = 1, clientId = "c", status = status, kind = kind, heard = "말", clip = clip, say = say, private = false,
            items = emptyList(), more = 0,
            change = change?.let { VoiceChange(9, it, "move", "옮길까요?", "옮기기", "그대로 두기", "f3", emptyList(), false) },
            order = order, listenMs = listen, replyTo = if (listen == 0L) null else if (change == "asked") "change" else "turn",
            createdAt = null,
        )
    )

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
        val host = FakeHost(listOf(true), listOf(Answer(null, limit = "한도")))
        val talk = VoiceTalk(host)
        talk.run()
        assertEquals(listOf("send c1", "keep c1", "refuse 한도 kept"), host.log.takeLast(3))
        assertEquals("limit", talk.result)
    }

    @Test
    fun `the limit in the middle of a talk`() {
        assertEquals(
            listOf("send c2", "keep c2", "refuse 한도 kept"),
            run(FakeHost(listOf(true, true), listOf(answer, Answer(null, limit = "한도")))).takeLast(3)
        )
        assertEquals(
            listOf("reply 9 c2", "drop c2", "refuse 한도"),
            run(FakeHost(listOf(true, true), listOf(question, Answer(null, limit = "한도")))).takeLast(3)
        )
        assertEquals(
            listOf("send c2", "drop c2", "refuse 한도", "leave 3"),
            run(FakeHost(listOf(true, true), listOf(made, Answer(null, limit = "한도")))).takeLast(4)
        )
    }

    @Test
    fun `an order the server already started is not started again`() {
        val ended = turn("order", order = order("ended"))
        val log = run(FakeHost(listOf(true, true), listOf(made, ended)))
        assertEquals("show order", log.last { !it.startsWith("speak") })
        assertFalse(log.contains("start 3"))
    }

    @Test
    fun `an unheard reply leaves it as it is`() {
        val log = run(FakeHost(listOf(true, true), listOf(question, turn("empty"))))
        assertEquals(listOf("reply 9 c2", "drop c2", "kept"), log.takeLast(3))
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
}
