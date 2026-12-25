package com.honestfamily.dashboard.voice

class Ahead(private val wary: Boolean = false) {
    enum class Step { REST, SEND, ON }

    @Volatile
    var sent = 0
        private set

    @Volatile
    var dropped = 0
        private set

    private var rested = false
    private var out = false
    private var again = 0
    private var clear = 0

    fun push(end: SpeechEnd, chance: Float): Step? {
        if (end.step != SpeechEnd.Step.SPEAKING) return null
        if (chance >= CLEAR) clear++
        if (end.quietMs == 0L) return if (rested) wentOn() else null
        if (!out && sent < (if (wary) 1 else MOST) && end.quietMs >= needMs() && worth(end)) {
            rested = true
            out = true
            again = 0
            sent++
            return Step.SEND
        }
        if (!rested && end.quietMs >= REST_MS && end.spokenMs >= SHORT_MS) {
            rested = true
            again = 0
            return Step.REST
        }
        return null
    }

    private fun wentOn(): Step? {
        if (++again < AGAIN) return null
        rested = false
        if (out) dropped++
        out = false
        return Step.ON
    }

    private fun needMs(): Long = maxOf(if (wary) WARY_MS else REST_MS, NEEDS_MS[minOf(dropped, NEEDS_MS.size - 1)])

    private fun worth(end: SpeechEnd): Boolean =
        end.spokenMs >= LEAST_MS && clear >= CLEARLY && end.spokenMs * 100 >= SHARE * (end.lengthMs - end.quietMs)

    companion object {
        const val REST_MS = 300L
        const val LEAST_MS = 650L
        private const val SHORT_MS = 200L
        private const val WARY_MS = 600L
        private const val MOST = 6
        private const val AGAIN = 3
        private const val CLEAR = 0.8f
        private const val CLEARLY = 10
        private const val SHARE = 30
        private val NEEDS_MS = longArrayOf(300, 300, 500, 700, 1_000)
    }
}
