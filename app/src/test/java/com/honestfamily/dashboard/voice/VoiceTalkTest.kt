package com.honestfamily.dashboard.voice

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceTalkTest {
    private class FakeHost(
        private val heard: MutableList<Boolean>,
        private val answers: MutableList<Answer>,
        private val startAnswer: VoiceOrder? = null,
    ) : TalkHost {
        val log = mutableListOf<String>()
        private var count = 0
        override var stopped = false
        override var dropped = false

        override fun listen(waitMs: Long, pauseMs: Long, keep: Boolean): Recording? {
            log.add("listen $waitMs${if (keep) " keep" else ""}")
            return if (heard.removeFirst()) Recording("c${++count}", 2_000) else null
        }

        override fun play(clip: String) {
            log.add(clip)
        }

        override fun playWhile(clip: String, work: () -> Answer): Answer {
            log.add(clip)
            return work()
        }

        override fun read(order: VoiceOrder) {
            log.add("read ${order.say}")
        }

        override fun send(recording: Recording, trigger: String): Answer {
            log.add("send ${recording.clientId} $trigger")
            return answers.removeFirst()
        }

        override fun follow(order: VoiceOrder, recording: Recording): Answer {
            log.add("follow ${order.id}")
            return answers.removeFirst()
        }

        override fun start(order: VoiceOrder): VoiceOrder? {
            log.add("start ${order.id}")
            return startAnswer
        }

        override fun later(recording: Recording) {
            log.add("later ${recording.clientId}")
        }

        override fun drop(recording: Recording) {
            log.add("drop ${recording.clientId}")
        }

        override fun forget(recording: Recording, order: VoiceOrder?) {
            log.add("forget ${recording.clientId} ${order?.id}")
        }

        override fun show(order: VoiceOrder) {
            log.add("show ${order.status}")
        }
    }

    private fun order(status: String, clip: String?, say: String? = null, listen: Long = 0, issue: Long? = 7): VoiceOrder =
        VoiceOrder.parse(
            JSONObject().put("id", 3).put("client_id", "c1").put("status", status).put("clip", clip ?: JSONObject.NULL)
                .put("say", say ?: JSONObject.NULL).put("listen_ms", listen)
                .put("issue", issue?.let { JSONObject().put("id", it).put("url", "u") } ?: JSONObject.NULL)
        )!!

    private val made = order("created", "created", "프로젝트는 우리회사, 제목은 배송.", 5_000)

    @Test
    fun `order is made, read back and started when nothing is added`() {
        val host = FakeHost(mutableListOf(true, false), mutableListOf(Answer(made)))
        VoiceTalk(host).run("wake")
        assertEquals(
            listOf("ready", "listen 8000 keep", "working", "send c1 wake", "drop c1", "show created", "created", "read 프로젝트는 우리회사, 제목은 배송.", "listen 5000", "start 3"),
            host.log
        )
    }

    @Test
    fun `nothing said closes politely`() {
        val host = FakeHost(mutableListOf(false), mutableListOf())
        VoiceTalk(host).run("wake")
        assertEquals(listOf("ready", "listen 8000 keep", "nothing"), host.log)
    }

    @Test
    fun `not understood is asked once more with a new recording`() {
        val empty = order("empty", "again", issue = null)
        val host = FakeHost(mutableListOf(true, true), mutableListOf(Answer(empty), Answer(empty)))
        VoiceTalk(host).run("wake")
        assertEquals(
            listOf("ready", "listen 8000 keep", "working", "send c1 wake", "drop c1", "again", "listen 8000 keep", "working", "send c2 wake", "drop c2", "nothing"),
            host.log
        )
    }

    @Test
    fun `without internet the recording is kept for later`() {
        val host = FakeHost(mutableListOf(true), mutableListOf(Answer(null, true)))
        VoiceTalk(host).run("button")
        assertEquals(listOf("ready", "listen 8000 keep", "working", "send c1 button", "later c1", "saved_offline"), host.log)
    }

    @Test
    fun `when the server refuses the recording is kept too`() {
        val host = FakeHost(mutableListOf(true), mutableListOf(Answer(null, false)))
        VoiceTalk(host).run("wake")
        assertEquals(listOf("later c1", "failed"), host.log.takeLast(2))
    }

    @Test
    fun `giving up while it is being sent leaves nothing behind`() {
        val host = FakeHost(mutableListOf(true), mutableListOf(Answer(made)))
        host.dropped = true
        VoiceTalk(host).run("wake")
        assertEquals(listOf("ready", "listen 8000 keep", "working", "send c1 wake", "forget c1 3"), host.log)
    }

    @Test
    fun `cancel right after it was made`() {
        val host = FakeHost(mutableListOf(true, true), mutableListOf(Answer(made), Answer(order("cancelled", "cancelled", issue = null))))
        VoiceTalk(host).run("wake")
        assertEquals(listOf("working", "follow 3", "drop c2", "show cancelled", "cancelled"), host.log.takeLast(5))
    }

    @Test
    fun `adding words keeps listening`() {
        val added = order("created", "added", null, 5_000)
        val host = FakeHost(mutableListOf(true, true, false), mutableListOf(Answer(made), Answer(added)))
        VoiceTalk(host).run("wake")
        assertEquals(listOf("follow 3", "drop c2", "show created", "added", "listen 5000", "start 3"), host.log.takeLast(6))
    }

    @Test
    fun `saying that is all ends without a word`() {
        val host = FakeHost(mutableListOf(true, true), mutableListOf(Answer(made), Answer(order("ended", null))))
        VoiceTalk(host).run("wake")
        assertEquals(listOf("follow 3", "drop c2", "show ended"), host.log.takeLast(3))
    }

    @Test
    fun `unknown project without an answer is told where it went`() {
        val asked = order("need_project", "which_project", null, 8_000)
        val placed = order("created", null, "어느 프로젝트인지 몰라서 어니스트패밀리에 넣었어요.", 0)
        val host = FakeHost(mutableListOf(true, false), mutableListOf(Answer(asked)), placed)
        VoiceTalk(host).run("wake")
        assertEquals(
            listOf("which_project", "listen 8000", "start 3", "show created", "read 어느 프로젝트인지 몰라서 어니스트패밀리에 넣었어요."),
            host.log.takeLast(5)
        )
    }

    @Test
    fun `when the addition cannot be sent the first order stays`() {
        val host = FakeHost(mutableListOf(true, true), mutableListOf(Answer(made), Answer(null, true)))
        VoiceTalk(host).run("wake")
        assertEquals(listOf("follow 3", "drop c2", "more_failed", "start 3"), host.log.takeLast(4))
    }
}
