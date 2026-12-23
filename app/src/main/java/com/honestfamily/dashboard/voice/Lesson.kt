package com.honestfamily.dashboard.voice

import java.util.concurrent.Future

class Lesson(private val parts: List<Part>, private val print: (VoicedSound) -> Future<FloatArray?>) {
    class Part(val lines: Int, val leastMs: Long = 2_000, val same: Float = 0.55f)

    enum class Note { NONE, SILENT, SHORT, MIXED }

    private val partOf = parts.flatMap { part -> List(part.lines) { part } }
    private val prints = arrayOfNulls<Future<FloatArray?>>(partOf.size)
    private val left = ArrayDeque(partOf.indices.toList())
    private var checked = false
    private var broken = false
    private var silent = 0

    var note = Note.NONE
        private set

    var tries = 0
        private set

    var voices: List<FloatArray>? = null
        private set

    val line: Int? get() = left.firstOrNull()

    val hopeless: Boolean get() = broken || silent >= MOST_SILENT || tries >= MOST_TRIES

    fun hear(sound: VoicedSound?, clean: Boolean = true) {
        val now = line ?: return
        if (sound == null) {
            silent++
            note = Note.SILENT
            return
        }
        silent = 0
        tries++
        if (!clean || sound.ms < partOf[now].leastMs) {
            note = if (clean) Note.SHORT else Note.MIXED
            return
        }
        prints[now] = print(sound)
        left.removeFirst()
        note = if (checked && left.isNotEmpty()) Note.MIXED else Note.NONE
    }

    fun check() {
        if (left.isNotEmpty() || voices != null) return
        checked = true
        val all = prints.map { ready(it) }
        broken = all.all { it == null }
        val odd = all.indices.filter { at -> all[at]?.let { alike(it, others(all, at)) < partOf[at].same } ?: true }
        if (odd.isEmpty()) {
            voices = parts.mapNotNull { part -> VoicePrint.unit(sum(all.filterIndexed { at, _ -> partOf[at] === part })) }
        } else {
            left.addAll(odd)
            note = Note.MIXED
        }
    }

    private fun others(all: List<FloatArray?>, at: Int): List<FloatArray?> =
        all.filterIndexed { other, _ -> other != at && partOf[other] === partOf[at] }

    private fun alike(one: FloatArray, rest: List<FloatArray?>): Float = VoicePrint.alike(one, sum(rest))

    private fun sum(voices: List<FloatArray?>): FloatArray = VoicePrint.sum(*voices.filterNotNull().toTypedArray())

    private fun ready(print: Future<FloatArray?>?): FloatArray? = try {
        print?.get()
    } catch (e: Exception) {
        null
    }

    companion object {
        private const val MOST_SILENT = 3
        private const val MOST_TRIES = 30
    }
}
