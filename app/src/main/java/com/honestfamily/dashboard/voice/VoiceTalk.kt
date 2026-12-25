package com.honestfamily.dashboard.voice

import com.honestfamily.dashboard.act.cooked
import com.honestfamily.dashboard.act.quietMs

class Recording(
    val clientId: String,
    val spokenMs: Long,
    val cut: Boolean = false,
    val moved: Boolean = false,
    val called: Boolean = false,
)

class Answer(
    val turn: VoiceTurn?,
    val offline: Boolean = false,
    val unreadable: Boolean = false,
    val late: Boolean = false,
    val limit: Limit? = null,
)

interface TalkHost {
    val stopped: Boolean
    val dropped: Boolean
    val called: Boolean
    val doubtful: Boolean
    val pressed: Boolean
    fun now(): Long
    fun joined(): Boolean
    fun moved()
    fun listen(how: Listening, waitMs: Long): Recording?
    fun play(clip: String)
    fun vanish()
    fun send(recording: Recording): Answer
    fun reply(change: VoiceChange, recording: Recording): Answer
    fun push(): VoiceTurn?
    fun show(turn: VoiceTurn)
    fun speak(turn: VoiceTurn): Boolean
    fun act(turn: VoiceTurn)
    fun cook(on: Boolean)
    fun start(order: VoiceOrder): VoiceOrder?
    fun tell(order: VoiceOrder)
    fun leave(order: VoiceOrder, cut: Boolean)
    fun unsent(change: VoiceChange)
    fun refuse(why: Limit, kept: Boolean)
    fun keep(recording: Recording)
    fun follow(recording: Recording)
    fun drop(recording: Recording)
    fun forget(recording: Recording)
}

class VoiceTalk(private val host: TalkHost, private val woken: Boolean = false) {
    private var order: VoiceOrder? = null
    private var cut = false
    private var sure = true
    private var cookMs = 0L
    private var joined = false

    var result = "nothing"
        private set

    var quiet = false
        private set

    fun run() {
        joined = woken && host.joined()
        if (!joined) host.play(READY)
        val first = open() ?: return
        try {
            goOn(first)
        } finally {
            cook(0)
        }
        close()
    }

    private fun open(): VoiceTurn? {
        val how = if (woken) Listening.CALLED else Listening.FIRST
        val firstWait = if (woken) CALLED_WAIT_MS else FIRST_WAIT_MS
        var waitMs = firstWait
        var asked = false
        var waited = false
        for (time in 0 until MAX_TURNS) {
            if (host.stopped) return null
            val follows = joined.also { joined = false }
            val recording = host.listen(how, if (follows) JOINED_WAIT_MS else waitMs)
            if (recording == null && follows && !host.stopped) {
                host.play(READY)
                continue
            }
            if (recording == null) {
                giveUp()
                return null
            }
            if (recording.moved) {
                result = "move"
                host.moved()
                return null
            }
            val answer = host.send(recording)
            val turn = answer.turn
            if (host.dropped) {
                result = "dropped"
                host.forget(recording)
                return null
            }
            when {
                turn?.begun == true -> {
                    result = "misheard"
                    host.drop(recording)
                    waitMs = turn.listenMs
                    waited = true
                }
                answer.unreadable || (turn?.misheard == true && (turn.say == null || (woken && !waited))) -> {
                    result = "misheard"
                    host.drop(recording)
                    if (follows && !host.stopped && !host.doubtful) {
                        host.play(READY)
                        continue
                    }
                    if (asked || (woken && (turn != null || host.doubtful))) {
                        giveUp()
                        return null
                    }
                    asked = true
                    waitMs = firstWait
                    host.play(AGAIN)
                }
                turn != null -> {
                    host.drop(recording)
                    cut = recording.cut
                    return turn
                }
                answer.late -> {
                    result = "late"
                    host.play(LOOKING)
                    host.follow(recording)
                    return null
                }
                answer.limit != null -> {
                    result = "limit"
                    host.keep(recording)
                    host.refuse(answer.limit, true)
                    return null
                }
                else -> {
                    result = if (answer.offline) "offline" else "refused"
                    host.keep(recording)
                    host.play(if (answer.offline) SAVED_OFFLINE else SAVED)
                    return null
                }
            }
        }
        giveUp()
        return null
    }

    private fun giveUp() {
        if (host.stopped) return
        quiet = woken
        if (woken) host.vanish() else host.play(NOTHING)
    }

    private fun goOn(first: VoiceTurn) {
        var turn = first
        var time = 0
        while (time < MAX_TURNS || cookMs > 0) {
            if (!turn.misheard) {
                take(turn)
                host.show(turn)
            } else if (time == 0) {
                result = "misheard"
            }
            val told = host.speak(turn)
            act(turn)
            turn = further(turn, told) ?: (if (host.pressed) host.push() else null) ?: return
            time++
        }
    }

    private fun act(turn: VoiceTurn) {
        val doing = turn.doing ?: return
        host.act(turn)
        if (doing.cooked) cook(0) else doing.quietMs?.let { cook(it) }
    }

    private fun cook(ms: Long) {
        if (cookMs != ms) host.cook(ms > 0)
        cookMs = ms
    }

    private fun further(turn: VoiceTurn, told: Boolean): VoiceTurn? {
        if (host.stopped) return null
        val asked = turn.question?.takeIf { turn.replyTo == CHANGE }
        val next = if (turn.listenMs <= 0 || (asked == null && cookMs > 0)) null else more(turn, asked, told)
        return next ?: if (cookMs > 0) stir() else null
    }

    private fun more(turn: VoiceTurn, asked: VoiceChange?, told: Boolean): VoiceTurn? {
        if (asked != null && !told) return null
        val more = host.listen(if (asked != null) Listening.REPLY else Listening.MORE, turn.listenMs)
        if (more == null) {
            if (asked != null && !host.stopped) host.play(KEPT)
            return null
        }
        if (host.called) {
            sure = false
            host.drop(more)
            return null
        }
        return next(if (asked != null) host.reply(asked, more) else host.send(more), asked, more)
    }

    private fun stir(): VoiceTurn? {
        val until = host.now() + cookMs
        while (!host.stopped && !host.dropped) {
            val left = until - host.now()
            if (left <= 0) return null
            val more = host.listen(Listening.COOKING, left) ?: return null
            if (host.called) {
                host.drop(more)
                return null
            }
            val answer = host.send(more)
            val turn = answer.turn
            when {
                host.dropped -> host.forget(more)
                host.pressed -> host.drop(more)
                turn != null || answer.unreadable -> {
                    host.drop(more)
                    if (turn?.misheard == false) return turn
                    if (more.called) host.play(READY)
                }
                answer.late -> {
                    host.play(LOOKING)
                    host.follow(more)
                }
                answer.limit != null -> {
                    host.drop(more)
                    host.refuse(answer.limit, false)
                    return null
                }
                else -> {
                    host.drop(more)
                    host.play(NOT_SENT)
                }
            }
        }
        return null
    }

    private fun next(answer: Answer, asked: VoiceChange?, more: Recording): VoiceTurn? {
        val turn = answer.turn
        when {
            host.dropped -> {
                sure = false
                host.forget(more)
                asked?.let { host.unsent(it) }
            }
            turn != null -> {
                host.drop(more)
                return turn
            }
            host.pressed -> if (asked == null) host.follow(more) else host.drop(more)
            answer.late -> {
                sure = false
                host.play(LOOKING)
                host.follow(more)
            }
            answer.limit != null -> {
                result = "limit"
                sure = false
                val keep = asked == null && order == null
                if (keep) host.keep(more) else host.drop(more)
                host.refuse(answer.limit, keep)
            }
            asked != null -> {
                host.drop(more)
                host.play(NOT_SENT)
                if (answer.offline) host.unsent(asked)
            }
            order != null -> {
                sure = false
                host.drop(more)
                host.play(MORE_FAILED)
            }
            answer.unreadable -> host.drop(more)
            else -> {
                host.keep(more)
                host.play(if (answer.offline) SAVED_OFFLINE else SAVED)
            }
        }
        return null
    }

    private fun take(turn: VoiceTurn) {
        result = if (turn.failed) "failed" else turn.kind
        turn.order?.let { order = it.takeIf { made -> made.status in OPEN } }
        if (turn.kind == CANCELLED) order = null
        if (turn.failed) sure = false
    }

    private fun close() {
        val made = order ?: return
        if (host.called || !sure) {
            host.leave(made, cut)
            return
        }
        val after = host.start(made)
        if (made.status == NEED_PROJECT && after != null) host.tell(after)
    }

    companion object {
        const val READY = "ready"
        const val AGAIN = "again"
        const val NOTHING = "nothing"
        const val MOMENT = "moment"
        const val LOOKING = "looking"
        const val KEPT = "kept"
        const val NOT_SENT = "not_sent"
        const val PRIVATE_SCREEN = "private_screen"
        const val WITH_EARPHONES = "with_earphones"
        const val SAVED = "saved"
        const val SAVED_OFFLINE = "saved_offline"
        const val MORE_FAILED = "more_failed"
        const val DONE = "done"
        const val CHANGE = "change"
        const val CANCELLED = "cancelled"
        private const val NEED_PROJECT = "need_project"
        private val OPEN = setOf("created", NEED_PROJECT)
        private const val FIRST_WAIT_MS = 8_000L
        private const val CALLED_WAIT_MS = 5_000L
        private const val JOINED_WAIT_MS = 1_500L
        private const val MAX_TURNS = 12
    }
}
