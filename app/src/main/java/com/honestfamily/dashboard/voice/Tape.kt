package com.honestfamily.dashboard.voice

class Tape(private val keep: Int = SECONDS * Ear.RATE) {
    private val ring = ShortArray(keep)
    private var count = 0L
    private var putAt = 0L

    val end: Long @Synchronized get() = count

    @Synchronized
    fun put(pcm: ShortArray, length: Int, now: Long) {
        var at = (count % keep).toInt()
        for (i in 0 until length) {
            ring[at] = pcm[i]
            if (++at == keep) at = 0
        }
        count += length
        putAt = now
    }

    @Synchronized
    fun since(from: Long, to: Long = Long.MAX_VALUE): ShortArray {
        val start = inside(from)
        return ShortArray((inside(to) - start).toInt().coerceAtLeast(0)) { ring[((start + it) % keep).toInt()] }
    }

    @Synchronized
    fun placeAt(time: Long): Long = inside(count - (putAt - time) * PER_MS)

    @Synchronized
    fun timeOf(place: Long): Long = putAt - (count - place) / PER_MS

    private fun inside(place: Long): Long = place.coerceIn(maxOf(0L, count - keep), count)

    companion object {
        const val PER_MS = Ear.RATE / 1_000L
        private const val SECONDS = 12
    }
}
