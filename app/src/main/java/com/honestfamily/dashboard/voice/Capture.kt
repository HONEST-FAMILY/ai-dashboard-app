package com.honestfamily.dashboard.voice

import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class Capture(file: File?, private val detector: SpeechDetector, private val end: SpeechEnd, louder: Float = 1f) {
    private val aac = file?.let { AacFile(it) }
    private val over = CountDownLatch(1)
    private var closed = false

    val voiced = VoicedSound()

    @Volatile
    private var broken = false

    @Volatile
    private var lost = false

    @Volatile
    var blocks = 0
        private set

    @Volatile
    var level = 0.0
        private set

    @Volatile
    var loudest = 0.0
        private set

    val spokenMs: Long get() = end.spokenMs

    val finished: Boolean get() = end.step == SpeechEnd.Step.DONE

    val nothing: Boolean get() = broken || end.step == SpeechEnd.Step.NOTHING || end.step == SpeechEnd.Step.WAITING

    val ending: String
        get() = when {
            broken -> "error"
            lost -> "no_sound"
            finished -> if (end.capped) "cap" else "pause"
            end.step == SpeechEnd.Step.NOTHING -> "nothing"
            else -> "stopped"
        }

    init {
        detector.reset(louder)
    }

    @Synchronized
    fun take(pcm: ShortArray, length: Int) {
        if (closed) return
        blocks++
        level = WakeWatcher.loudnessOf(pcm, length)
        loudest = maxOf(loudest, level)
        try {
            aac?.write(pcm, length)
            voiced.add(pcm, length, detector) { chance, loud -> end.push(chance, loud) }
        } catch (e: Exception) {
            broken = true
            over.countDown()
            return
        }
        if (end.step == SpeechEnd.Step.DONE || end.step == SpeechEnd.Step.NOTHING) over.countDown()
    }

    fun await(stopped: () -> Boolean, stuck: () -> Unit) {
        var last = blocks
        var still = 0
        while (!over.await(100, TimeUnit.MILLISECONDS)) {
            if (stopped()) return
            if (blocks == last) still++ else still = 0
            last = blocks
            if (still == STUCK) stuck()
            if (still > LOST) {
                lost = true
                return
            }
        }
    }

    @Synchronized
    fun close() {
        if (closed) return
        closed = true
        try {
            aac?.close()
        } catch (e: Exception) {
            broken = true
        }
    }

    companion object {
        private const val STUCK = 12
        private const val LOST = 50
    }
}
