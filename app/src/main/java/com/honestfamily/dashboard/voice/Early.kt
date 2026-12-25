package com.honestfamily.dashboard.voice

import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class Early(val clientId: String) {
    internal class Came(val reply: VoiceApi.Reply?, val early: Boolean)

    internal val came = LinkedBlockingQueue<Came>()

    private val gone = CountDownLatch(1)

    @Volatile
    private var close: (() -> Unit)? = null

    @Volatile
    var over = false
        private set

    val broken: Boolean get() = came.isNotEmpty()

    fun come(reply: VoiceApi.Reply) {
        came.add(Came(reply, true))
        gone.countDown()
    }

    fun sent() = gone.countDown()

    fun awaitSent(ms: Long): Boolean = gone.await(ms, TimeUnit.MILLISECONDS)

    fun closeBy(work: () -> Unit) {
        close = work
    }

    fun drop() {
        over = true
        close?.invoke()
    }
}

class Lane<T : Any> {
    private var live: T? = null
    private var over = false

    @get:Synchronized
    var round = 0
        private set

    @Synchronized
    fun put(mine: Int, sent: T): Boolean {
        if (over || round != mine) return false
        live = sent
        return true
    }

    @Synchronized
    fun next(): T? {
        round++
        return take()
    }

    @Synchronized
    fun end(mine: Int = round, first: () -> Unit = {}): Boolean {
        if (over || round != mine) return false
        over = true
        first()
        return true
    }

    @Synchronized
    fun take(): T? = live.also { live = null }
}

class Answers(
    private val start: (() -> Unit) -> Unit,
    private val hungMs: Long = HUNG_MS,
    private val giveUpMs: Long = GIVE_UP_MS,
) {
    fun of(early: Early, sure: () -> Boolean, plain: () -> VoiceApi.Reply): VoiceApi.Reply {
        val came = early.came
        start { if (!sure()) came.add(Early.Came(null, false)) }
        val first = came.poll(hungMs, TimeUnit.MILLISECONDS)
        first?.reply?.takeIf { !it.lost }?.let { return it }
        start { came.add(Early.Came(plain(), false)) }
        var waiting = first?.reply == null
        var asking = true
        var best = first?.reply ?: VoiceApi.Reply(VoiceApi.OFFLINE, null)
        while (waiting || asking) {
            val next = came.poll(if (asking && best.turn == null) giveUpMs else hungMs, TimeUnit.MILLISECONDS) ?: break
            val reply = next.reply ?: continue
            if (next.early) waiting = false else asking = false
            if (!reply.lost && reply.turn?.thinking != true) {
                if (!next.early) early.drop()
                return reply
            }
            if (best.turn == null) best = reply
        }
        return best
    }

    companion object {
        const val HUNG_MS = 5_000L
        const val GIVE_UP_MS = 75_000L
    }
}
