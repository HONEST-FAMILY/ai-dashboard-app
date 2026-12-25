package com.honestfamily.dashboard.voice

class SpeechFeed(private val rate: Int = 24_000) {
    private val lock = Object()
    private var samples = ShortArray(rate * 4)
    private var size = 0
    private var at = 0
    private var half = -1
    private var over = false

    @Volatile
    var whole = false
        private set

    @Volatile
    var left = false
        private set

    val ended: Boolean get() = synchronized(lock) { over }

    val total: Int get() = synchronized(lock) { size }

    fun put(bytes: ByteArray, length: Int) = synchronized(lock) {
        if (over) return@synchronized
        var from = 0
        if (half >= 0 && length > 0) {
            push(half, bytes[0].toInt())
            half = -1
            from = 1
        }
        while (from + 1 < length) {
            push(bytes[from].toInt() and 0xFF, bytes[from + 1].toInt())
            from += 2
        }
        if (from < length) half = bytes[from].toInt() and 0xFF
        lock.notifyAll()
    }

    fun end(all: Boolean) = synchronized(lock) {
        if (over) return@synchronized
        over = true
        whole = all && size > 0
        lock.notifyAll()
    }

    fun leave() {
        left = true
    }

    fun ready(ms: Long): Boolean = synchronized(lock) { over || size - at >= ms * rate / 1_000 }

    fun await(ms: Long, limitMs: Long) = synchronized(lock) {
        val until = System.nanoTime() + limitMs * 1_000_000
        while (!ready(ms)) {
            val left = (until - System.nanoTime()) / 1_000_000
            if (left <= 0) break
            lock.wait(left)
        }
    }

    fun take(into: ShortArray): Int = synchronized(lock) {
        val count = minOf(into.size, size - at)
        System.arraycopy(samples, at, into, 0, count)
        at += count
        count
    }

    private fun push(low: Int, high: Int) {
        if (size == samples.size) samples = samples.copyOf(size * 2)
        samples[size++] = ((high shl 8) or low).toShort()
    }
}
