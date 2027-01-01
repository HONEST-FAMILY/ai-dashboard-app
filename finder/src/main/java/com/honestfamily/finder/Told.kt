package com.honestfamily.finder

class Told {
    private var who = NOBODY
    private var at = 0L

    fun first(who: String, now: Long): Boolean {
        if (who == this.who && now - at < LONGEST_MS) return false
        this.who = who
        at = now
        return true
    }

    fun over() {
        who = NOBODY
    }

    private companion object {
        const val NOBODY = ""
        const val LONGEST_MS = 120_000L
    }
}
