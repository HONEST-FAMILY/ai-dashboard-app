package com.honestfamily.dashboard.voice

import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Future
import java.util.concurrent.RejectedExecutionException

interface VoiceMeter {
    fun of(pcm: ShortArray, length: Int = pcm.size): FloatArray?
    fun close()
}

class Likeness(
    val match: Float?,
    val ms: Long,
    val asker: Float? = null,
    val askerMs: Long? = null,
    val loud: Double? = null,
    val learned: Boolean = false,
)

class VoiceMatch(
    private val worker: ExecutorService,
    private val owner: () -> FloatArray?,
    private val load: () -> VoiceMeter?,
) {
    private var question: VoicedSound? = null
    private var mic = Mic.OFF
    private var change = 0L
    private var known: Future<FloatArray?>? = null
    private val measuring = Any()
    private var meter: VoiceMeter? = null

    @Synchronized
    fun asked(change: Long, sound: VoicedSound, by: Mic) {
        if (change == this.change) return
        this.change = change
        question = sound
        mic = by
        known = if (sound.ms < LEAST_MS) null else later(sound)
    }

    @Synchronized
    fun measure(reply: VoicedSound, by: Mic): Likeness {
        val mine = owner()
        val here = by == mic
        val asker = known?.let { ready(it) }
        val voice = if (here && asker != null) ready(later(reply)) else null
        return Likeness(
            match = if (voice == null || asker == null) null else alike(voice, if (mine == null) asker else VoicePrint.sum(mine, asker)),
            ms = reply.ms,
            asker = if (mine == null || asker == null) null else alike(asker, mine),
            askerMs = question?.ms,
            loud = question?.takeIf { here }?.let { VoicedSound.louder(reply.loudness(), it.loudness()) },
            learned = mine != null,
        )
    }

    fun later(sound: VoicedSound): Future<FloatArray?> {
        val pcm = sound.pcm
        return worker.submit(Callable { print(pcm) })
    }

    fun print(pcm: ShortArray): FloatArray? = synchronized(measuring) { (meter ?: load().also { meter = it })?.of(pcm) }

    @Synchronized
    fun forget() {
        question = null
        mic = Mic.OFF
        change = 0
        known = null
        try {
            worker.execute { close() }
        } catch (e: RejectedExecutionException) {
            close()
        }
    }

    private fun close() = synchronized(measuring) {
        meter?.close()
        meter = null
    }

    private fun ready(print: Future<FloatArray?>): FloatArray? = try {
        print.get()
    } catch (e: Exception) {
        null
    }

    private fun alike(a: FloatArray, b: FloatArray): Float? = VoicePrint.alike(a, b).takeIf { it.isFinite() }

    companion object {
        private const val LEAST_MS = 1_000L
    }
}
