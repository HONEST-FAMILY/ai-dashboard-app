package com.honestfamily.dashboard.voice

class Lead(private val before: ShortArray, private val write: (ShortArray, Int) -> Unit) {
    private val kept = Tape(KEEP)
    private var open = false

    fun put(pcm: ShortArray, length: Int) {
        if (open) write(pcm, length) else kept.put(pcm, length, 0)
    }

    fun open() {
        if (open) return
        open = true
        if (before.isNotEmpty() && kept.end <= AT_ONCE) write(before, before.size)
        kept.since(0).let { write(it, it.size) }
    }

    companion object {
        const val KEEP = 2 * Ear.RATE
        private const val AT_ONCE = Ear.RATE * 35 / 100L
    }
}
