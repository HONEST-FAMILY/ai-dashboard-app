package com.honestfamily.dashboard.voice

class Settle(
    private val now: () -> Long,
    private val pause: (Long) -> Unit,
    private val again: (Long) -> VoiceTurn?,
    private val find: (VoiceTurn) -> VoiceApi.Reply?,
    private val stopped: () -> Boolean = { false },
    private val looked: () -> Unit = {},
) {
    fun run(first: VoiceApi.Reply, limitMs: Long): VoiceApi.Reply {
        var reply = first
        var looks = 0
        val until = now() + limitMs
        while (now() < until && !stopped()) {
            val turn = reply.turn?.takeIf { it.pending } ?: break
            if (turn.looking) {
                if (++looks > MOST) return VoiceApi.Reply(reply.code, turn.copy(status = "failed", clip = "failed", look = null))
                looked()
                reply = found(turn) ?: break
            } else {
                pause(AGAIN_MS)
                again(turn.id)?.let { reply = VoiceApi.Reply(200, it) }
            }
        }
        return reply
    }

    private fun found(turn: VoiceTurn): VoiceApi.Reply? {
        val reply = find(turn) ?: return null
        if (reply.code != GONE) return reply
        return again(turn.id)?.takeIf { !it.pending && !it.failed }?.let { VoiceApi.Reply(200, it) } ?: reply
    }

    companion object {
        const val MOST = 4
        const val AGAIN_MS = 1_500L
        const val GONE = 409
    }
}

class Patience(private val limitMs: Long) {
    @Volatile private var lookedMs: Long? = null

    fun looked(passed: Long) {
        lookedMs = passed
    }

    fun over(passed: Long): Boolean = passed >= (lookedMs?.let { maxOf(limitMs, minOf(it + LOOK_MS, MOST_MS)) } ?: limitMs)

    companion object {
        const val LOOK_MS = 7_000L
        const val MOST_MS = 15_000L
    }
}
