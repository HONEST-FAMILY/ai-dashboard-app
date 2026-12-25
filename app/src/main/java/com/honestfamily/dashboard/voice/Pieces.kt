package com.honestfamily.dashboard.voice

import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException

class Parts(val soundId: String?, val count: Int, val rest: ByteArray, val whole: () -> ByteArray = { rest })

class Pieces(
    val soundId: String,
    private val worker: Executor?,
    private val open: () -> Boolean = { true },
    private val put: (Int, ByteArray) -> Boolean,
) {
    private var sound = ByteArray(32 * 1024)
    private var size = 0
    private var frames = 0
    private var done = 0
    private var doneTo = 0
    private var working = false
    private var over = worker == null

    @Synchronized
    fun add(frame: ByteArray) {
        if (size + frame.size > sound.size) sound = sound.copyOf(maxOf(sound.size * 2, size + frame.size))
        System.arraycopy(frame, 0, sound, size, frame.size)
        size += frame.size
        frames++
        next()
    }

    @Synchronized
    fun parts(): Parts {
        val to = size
        return if (done == 0) Parts(null, 0, sound.copyOf(to)) else Parts(soundId, done, sound.copyOfRange(doneTo, to)) { until(to) }
    }

    @Synchronized
    private fun until(to: Int): ByteArray = sound.copyOf(to)

    @Synchronized
    fun stop() {
        over = true
    }

    private fun next() {
        if (working || over || frames < FRAMES || !open()) return
        val number = done
        val to = size
        val piece = sound.copyOfRange(doneTo, to)
        frames = 0
        working = true
        try {
            worker!!.execute { settle(put(number, piece), to) }
        } catch (e: RejectedExecutionException) {
            over = true
        }
    }

    @Synchronized
    private fun settle(kept: Boolean, to: Int) {
        working = false
        if (!kept) {
            over = true
            return
        }
        done++
        doneTo = to
        next()
    }

    companion object {
        const val FRAMES = 12
    }
}
