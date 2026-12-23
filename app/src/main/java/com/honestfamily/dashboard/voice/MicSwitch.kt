package com.honestfamily.dashboard.voice

enum class Link { NONE, ASKING, READY, REFUSED }

enum class Route { UNKNOWN, PHONE, EARPHONE }

interface MicLine {
    val refused: Boolean
    val startedAt: Long
    val blockAt: Long
    val soundAt: Long
    val sounds: Int
    val route: Route
}

interface MicHands {
    val phone: MicLine
    val earphone: MicLine
    val link: Link
    fun phoneOn()
    fun phoneOff()
    fun earphoneOn()
    fun earphoneOff()
    fun askLink()
    fun dropLink()
}

class MicFail(val why: MicWhy, val step: MicSwitch.Step, val tookMs: Long, val count: Int, val waitMs: Long)

class MicSwitch(private val hands: MicHands, private val failed: (MicFail) -> Unit = {}) {
    enum class Step { OFF, PHONE, ASKING, PROVING, BOTH, ALONE }

    @Volatile
    var step = Step.OFF
        private set

    @Volatile
    var why: MicWhy? = null
        private set

    @Volatile
    var retryAt = 0L
        private set

    private var failures = 0
    private var since = 0L
    private var askedAt = 0L
    private var alone = false
    private var aloneFailed = false
    private var last: MicWhy? = null

    val ready: Boolean get() = step == Step.BOTH || step == Step.ALONE

    val linked: Boolean get() = step >= Step.ASKING

    val mic: Mic
        get() = when (step) {
            Step.OFF -> Mic.OFF
            Step.BOTH, Step.ALONE -> Mic.EARPHONE
            else -> Mic.PHONE
        }

    fun turn(wish: MicWish, now: Long, bad: MicWhy? = null): Long? = when (wish.mic) {
        Mic.OFF -> {
            leaveEarphone()
            if (step != Step.OFF) hands.phoneOff()
            go(Step.OFF, wish.why, now)
            null
        }
        Mic.PHONE -> {
            phone(wish.why, now)
            null
        }
        Mic.EARPHONE -> when (step) {
            Step.OFF, Step.PHONE -> begin(now)
            Step.ASKING -> ask(now, bad)
            Step.PROVING -> prove(now, bad)
            else -> watch(now, bad)
        }
    }

    fun hold(now: Long): Long? = when (step) {
        Step.OFF, Step.ASKING, Step.PROVING -> {
            phone(null, now)
            null
        }
        Step.BOTH, Step.ALONE -> watch(now, null)
        else -> null
    }

    fun forgive() {
        failures = 0
        retryAt = 0
        last = null
        aloneFailed = false
    }

    private fun begin(now: Long): Long {
        hands.phoneOn()
        if (step == Step.OFF) go(Step.PHONE, null, now)
        if (now < retryAt) {
            why = last
            return retryAt - now
        }
        why = null
        val hearing = hands.phone.startedAt > 0 && hands.phone.blockAt >= hands.phone.startedAt
        if (!hearing && now - since < PHONE_START_MS) return LOOK_MS
        askedAt = now
        alone = false
        hands.askLink()
        go(Step.ASKING, null, now)
        return LOOK_MS
    }

    private fun ask(now: Long, bad: MicWhy?): Long {
        val link = hands.link
        return when {
            bad != null -> fail(bad, now)
            link == Link.REFUSED -> fail(MicWhy.REFUSED, now)
            link == Link.READY -> {
                hands.earphoneOn()
                go(Step.PROVING, null, now)
                LOOK_MS
            }
            now - since >= LINK_MS -> fail(MicWhy.NO_LINK, now)
            deaf(now) -> fail(MicWhy.NO_SOUND, now)
            else -> LOOK_MS
        }
    }

    private fun prove(now: Long, bad: MicWhy?): Long {
        val line = hands.earphone
        val lively = line.startedAt >= since && line.sounds >= ENOUGH_SOUNDS
        val over = line.refused || now - since >= if (alone) ALONE_MS else BOTH_MS
        return when {
            bad != null -> fail(bad, now)
            hands.link != Link.READY -> fail(MicWhy.LOST, now)
            lively && line.route != Route.PHONE -> settle(now)
            !over -> LOOK_MS
            !alone && !aloneFailed -> tryAlone(now)
            else -> {
                if (alone) aloneFailed = true
                fail(
                    when {
                        line.refused -> MicWhy.NO_START
                        lively -> MicWhy.WRONG_MIC
                        line.startedAt >= since && line.blockAt >= since -> MicWhy.NO_SOUND
                        else -> MicWhy.STALLED
                    },
                    now
                )
            }
        }
    }

    private fun tryAlone(now: Long): Long {
        alone = true
        hands.earphoneOff()
        hands.phoneOff()
        hands.earphoneOn()
        since = now
        return LOOK_MS
    }

    private fun settle(now: Long): Long {
        if (!alone && hands.phone.route == Route.EARPHONE) {
            hands.phoneOff()
            alone = true
        }
        go(if (alone) Step.ALONE else Step.BOTH, null, now)
        return WATCH_MS
    }

    private fun watch(now: Long, bad: MicWhy?): Long {
        val line = hands.earphone
        if (now - since >= HEALTHY_MS) failures = 0
        val still = now - maxOf(line.blockAt, since)
        val silent = now - maxOf(line.soundAt, since)
        when {
            bad != null -> return fail(bad, now)
            hands.link != Link.READY -> return fail(MicWhy.LOST, now)
            line.refused || still >= STALL_MS -> return fail(MicWhy.STALLED, now)
            silent >= (if (step == Step.ALONE) DEAF_MS else LONG_SILENCE_MS) -> return fail(MicWhy.NO_SOUND, now)
        }
        if (step == Step.BOTH && silent < DEAF_MS && now - maxOf(hands.phone.soundAt, since) >= DEAF_MS) {
            hands.phoneOff()
            alone = true
            go(Step.ALONE, null, now)
        }
        return WATCH_MS
    }

    private fun deaf(now: Long): Boolean = now - maxOf(hands.phone.soundAt, askedAt) >= DEAF_MS

    private fun fail(reason: MicWhy, now: Long): Long {
        val at = step
        val took = now - since
        failures++
        last = reason
        val wait = WAITS_MS[minOf(failures, WAITS_MS.size) - 1]
        retryAt = now + wait
        phone(reason, now)
        failed(MicFail(reason, at, took, failures, wait))
        return wait
    }

    private fun phone(reason: MicWhy?, now: Long) {
        leaveEarphone()
        hands.phoneOn()
        go(Step.PHONE, reason, now)
    }

    private fun leaveEarphone() {
        if (!linked) return
        hands.earphoneOff()
        hands.dropLink()
    }

    private fun go(next: Step, reason: MicWhy?, now: Long) {
        why = reason
        if (step == next) return
        step = next
        since = now
    }

    companion object {
        const val DEAF_MS = 2_500L
        val WAITS_MS = longArrayOf(3 * 60_000L, 10 * 60_000L, 30 * 60_000L)
        private const val ENOUGH_SOUNDS = 4
        private const val PHONE_START_MS = 1_000L
        private const val LINK_MS = 4_000L
        private const val BOTH_MS = 2_000L
        private const val ALONE_MS = 1_800L
        private const val STALL_MS = 1_500L
        private const val LONG_SILENCE_MS = 3 * 60_000L
        private const val HEALTHY_MS = 10 * 60_000L
        private const val LOOK_MS = 200L
        private const val WATCH_MS = 400L
    }
}
