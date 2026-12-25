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
    val own: Float? = null,
    val asker: Float? = null,
    val askerMs: Long? = null,
    val loud: Double? = null,
    val learned: Boolean = false,
)

class OwnVoice(val match: Float, val ms: Long, val mic: Mic) {
    val fields: Map<String, String> get() = mapOf("own_match" to match.toString(), "match_ms" to ms.toString(), "mic" to mic.key)
}

class VoiceMatch(
    private val worker: ExecutorService,
    private val owner: () -> FloatArray?,
    private val load: () -> VoiceMeter?,
) {
    internal class Voice(val ms: Long, val loudness: Double, val print: FloatArray?)

    class Measured internal constructor(internal val voice: Future<Voice>, private val ms: Long, val own: Future<OwnVoice?>) {
        fun fits(sound: VoicedSound): Boolean = sound.ms - ms in 0..SAME_MS
    }

    private inner class Piece(val by: Mic, private var job: Future<Voice>? = null, private val sound: () -> VoicedSound) {
        fun start(leastMs: Long = LEAST_MS): Future<Voice> = job ?: worker.submit(Callable { measured(sound(), leastMs) }).also { job = it }
    }

    private val pieces = mutableListOf<Piece>()
    private var question: Piece? = null
    private var change = 0L
    private val measuring = Any()
    private var meter: VoiceMeter? = null

    @Synchronized
    fun ahead(by: Mic, sound: VoicedSound): Measured? {
        val mine = owner() ?: return null
        val voice = worker.submit(Callable { measured(sound, LEAST_MS) })
        return Measured(voice, sound.ms, own(voice, mine, by))
    }

    @Synchronized
    fun heard(by: Mic, before: Measured? = null, sound: () -> VoicedSound): Future<OwnVoice?>? {
        val piece = Piece(by, before?.voice, sound).also { pieces.add(it) }
        val mine = owner() ?: return null
        return before?.own ?: own(piece.start(), mine, by)
    }

    private fun own(voice: Future<Voice>, mine: FloatArray, by: Mic): Future<OwnVoice?> =
        worker.submit(Callable { voice.get().let { said -> alike(said.print, mine)?.let { OwnVoice(it, said.ms, by) } } })

    @Synchronized
    fun asked(change: Long) {
        if (change == this.change) return
        this.change = change
        question = pieces.lastOrNull()
        if (owner() == null) question?.start() else pieces.forEach { it.start() }
    }

    @Synchronized
    fun measure(reply: VoicedSound, by: Mic): Likeness {
        val mine = owner()
        val latest = question ?: return Likeness(match = null, ms = reply.ms, learned = mine != null)
        val same = latest.takeIf { it.by == by }
        val order = same?.let { ready(it.start()) }
        val asked = (mine?.let { longestOf(it, by) } ?: same)?.let { ready(it.start()) }
        val against = asked?.print?.let { if (mine == null) it else VoicePrint.sum(mine, it) }
        val said = Piece(by) { reply }
        val voice = if (mine == null && against == null) null else ready(said.start(0))?.print
        pieces.add(said)
        return Likeness(
            match = alike(voice, against),
            ms = reply.ms,
            own = alike(voice, mine),
            asker = alike(asked?.print, mine),
            askerMs = asked?.ms,
            loud = order?.let { VoicedSound.louder(reply.loudness(), it.loudness) },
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
        pieces.clear()
        question = null
        change = 0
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

    private fun measured(sound: VoicedSound, leastMs: Long) =
        Voice(sound.ms, sound.loudness(), if (sound.ms < leastMs) null else print(sound.pcm))

    private fun longestOf(mine: FloatArray, by: Mic): Piece? = pieces.filter { it.by == by }
        .mapNotNull { piece -> ready(piece.start())?.takeIf { mineAlone(it, mine) }?.let { piece to it.ms } }
        .maxByOrNull { it.second }?.first

    private fun mineAlone(voice: Voice, mine: FloatArray): Boolean {
        val limit = MINE_FROM.lastOrNull { voice.ms >= it.first }?.second ?: return false
        return (alike(voice.print, mine) ?: return false) >= limit
    }

    private fun <T> ready(job: Future<T>): T? = try {
        job.get()
    } catch (e: Exception) {
        null
    }

    private fun alike(a: FloatArray?, b: FloatArray?): Float? =
        if (a == null || b == null) null else VoicePrint.alike(a, b).takeIf { it.isFinite() }

    companion object {
        private const val LEAST_MS = 1_000L
        private const val SAME_MS = 100L
        private val MINE_FROM = listOf(LEAST_MS to 0.67f, 1_500L to 0.69f, 2_500L to 0.70f)
    }
}
