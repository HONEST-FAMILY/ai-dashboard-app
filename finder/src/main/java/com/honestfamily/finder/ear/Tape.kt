package com.honestfamily.finder.ear

class Tape(private val keep: Int) {
    private val ring = ShortArray(keep)

    var count = 0L
        private set

    fun put(pcm: ShortArray, from: Int, length: Int) {
        var at = (count % keep).toInt()
        for (i in from until from + length) {
            ring[at] = pcm[i]
            if (++at == keep) at = 0
        }
        count += length
    }

    fun latest(length: Int): ShortArray {
        val size = minOf(length.toLong(), count, keep.toLong()).toInt()
        val start = count - size
        return ShortArray(size) { ring[((start + it) % keep).toInt()] }
    }

    fun clear() {
        count = 0
    }
}
