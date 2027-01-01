package com.honestfamily.finder.ear

class Tape(private val keep: Int) {
    private val ring = ShortArray(keep)

    var count = 0L
        private set

    val first: Long get() = (count - keep).coerceAtLeast(0)

    fun put(pcm: ShortArray, from: Int, length: Int) {
        var at = (count % keep).toInt()
        for (i in from until from + length) {
            ring[at] = pcm[i]
            if (++at == keep) at = 0
        }
        count += length
    }

    fun piece(from: Long, to: Long): ShortArray {
        val start = from.coerceAtLeast(first)
        val end = to.coerceAtMost(count)
        return ShortArray((end - start).coerceAtLeast(0).toInt()) { ring[((start + it) % keep).toInt()] }
    }

    fun clear() {
        count = 0
    }
}
