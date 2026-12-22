package com.honestfamily.dashboard.voice

class Recording(val clientId: String, val spokenMs: Long, val cut: Boolean = false)

class Answer(val order: VoiceOrder?, val offline: Boolean = false, val unreadable: Boolean = false)

interface TalkHost {
    val stopped: Boolean
    val dropped: Boolean
    val called: Boolean
    fun listen(waitMs: Long, pauseMs: Long, keep: Boolean): Recording?
    fun play(clip: String)
    fun playWhile(clip: String, work: () -> Answer): Answer
    fun read(order: VoiceOrder)
    fun send(recording: Recording, trigger: String): Answer
    fun follow(order: VoiceOrder, recording: Recording): Answer
    fun start(order: VoiceOrder): VoiceOrder?
    fun later(recording: Recording)
    fun drop(recording: Recording)
    fun forget(recording: Recording)
    fun show(order: VoiceOrder)
    fun unheard(order: VoiceOrder, cut: Boolean)
}

class VoiceTalk(private val host: TalkHost) {

    fun run(trigger: String) {
        host.play(READY)
        for (turn in 0..1) {
            if (host.stopped) return
            val recording = host.listen(FIRST_WAIT_MS, ORDER_PAUSE_MS, true)
            if (recording == null) {
                if (!host.stopped) host.play(NOTHING)
                return
            }
            val answer = host.playWhile(WORKING) { host.send(recording, trigger) }
            val order = answer.order
            if (host.dropped) {
                host.forget(recording)
                return
            }
            when {
                answer.unreadable || order?.status == EMPTY -> {
                    host.drop(recording)
                    host.play(if (turn == 0) AGAIN else NOTHING)
                }
                order == null -> {
                    host.later(recording)
                    host.play(if (answer.offline) SAVED_OFFLINE else FAILED)
                    return
                }
                else -> {
                    host.drop(recording)
                    host.show(order)
                    follow(order, recording.cut)
                    return
                }
            }
        }
    }

    private fun follow(first: VoiceOrder, cut: Boolean) {
        var order = first
        var missed = false
        for (turn in 0 until MAX_TURNS) {
            order.clip?.let { host.play(it) }
            if (order.say != null) host.read(order)
            if (order.listenMs <= 0 && !host.called) return
            val more = if (host.stopped) null else host.listen(order.listenMs, SHORT_PAUSE_MS, false)
            if (host.called) {
                more?.let { host.drop(it) }
                host.unheard(order, cut)
                return
            }
            if (more == null) {
                if (!missed) finish(order)
                return
            }
            val before = order
            val answer = host.playWhile(WORKING) { host.follow(before, more) }
            host.drop(more)
            val next = answer.order
            if (next != null) {
                missed = false
                order = next
                host.show(order)
                if (order.status == ENDED && order.clip == null && order.say == null) return
            } else if (host.called) {
                host.unheard(order, cut)
                return
            } else if (answer.offline || missed) {
                host.play(MORE_FAILED)
                return
            } else {
                missed = true
                order = before.copy(clip = AGAIN, say = null, listenMs = FIRST_WAIT_MS)
            }
        }
        host.start(order)
    }

    private fun finish(order: VoiceOrder) {
        val after = host.start(order)
        if (order.status != NEED_PROJECT || after == null) return
        host.show(after)
        after.clip?.let { host.play(it) }
        if (after.say != null) host.read(after)
    }

    companion object {
        const val READY = "ready"
        const val AGAIN = "again"
        const val WORKING = "working"
        const val FAILED = "failed"
        const val SAVED_OFFLINE = "saved_offline"
        const val MORE_FAILED = "more_failed"
        const val NOTHING = "nothing"
        private const val EMPTY = "empty"
        private const val ENDED = "ended"
        private const val NEED_PROJECT = "need_project"
        private const val FIRST_WAIT_MS = 8_000L
        private const val ORDER_PAUSE_MS = 2_300L
        private const val SHORT_PAUSE_MS = 1_500L
        private const val MAX_TURNS = 5
    }
}
