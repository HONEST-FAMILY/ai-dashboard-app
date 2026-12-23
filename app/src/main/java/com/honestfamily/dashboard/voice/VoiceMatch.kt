package com.honestfamily.dashboard.voice

import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Future
import java.util.concurrent.RejectedExecutionException

class Likeness(val match: Float?, val ms: Long, val loud: Double?)

class VoiceMatch(private val worker: ExecutorService, private val load: () -> VoicePrint?) {
    private var asked = VoicedSound()
    private var mic = Mic.OFF
    private var known: Future<FloatArray?>? = null
    private var print: VoicePrint? = null

    fun learn(sound: VoicedSound, by: Mic) {
        if (by != mic) asked = VoicedSound()
        mic = by
        asked.join(sound)
        known = null
    }

    fun prepare() {
        if (known != null || asked.ms < LEAST_MS) return
        val sound = asked.pcm
        known = worker.submit(Callable { print()?.of(sound) })
    }

    fun measure(reply: VoicedSound, by: Mic): Likeness {
        if (by != mic || asked.ms < LEAST_MS) return Likeness(null, reply.ms, null)
        prepare()
        val match = try {
            val mine = known?.get()
            val yours = if (mine == null) null else worker.submit(Callable { print()?.of(reply.pcm) }).get()
            if (mine == null || yours == null) null else VoicePrint.alike(mine, yours).takeIf { it.isFinite() }
        } catch (e: Exception) {
            null
        }
        return Likeness(match, reply.ms, VoicedSound.louder(reply.loudness(), asked.loudness()))
    }

    fun forget() {
        asked = VoicedSound()
        mic = Mic.OFF
        known = null
        try {
            worker.execute {
                print?.close()
                print = null
            }
        } catch (e: RejectedExecutionException) {
            print?.close()
        }
    }

    private fun print(): VoicePrint? = print ?: load().also { print = it }

    companion object {
        private const val LEAST_MS = 500L
    }
}
