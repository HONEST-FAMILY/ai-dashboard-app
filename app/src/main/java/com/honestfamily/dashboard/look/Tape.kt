package com.honestfamily.dashboard.look

import com.honestfamily.dashboard.CallRecordingNames
import com.honestfamily.dashboard.PhoneNumbers
import kotlin.math.abs

class Call(
    val id: Long,
    val phone: String,
    val name: String?,
    val way: String,
    val at: Long,
    val sec: Long,
    val end: Long = at + sec * 1000,
) {
    val talked: Boolean get() = sec > 0 && (way == Ask.IN || way == Ask.OUT)
}

class Tape(
    val id: Long,
    val file: String,
    val at: Long,
    val sec: Long,
    val size: Long,
    val changed: Long,
    val mime: String = "audio/mp4",
) {
    private val party: String? = CallRecordingNames.parse(file)?.party
    val phone: String? = party?.takeIf { PhoneNumbers.looksLikePhone(it) }?.let { PhoneNumbers.normalize(it) }
    val name: String? = if (phone == null) party else null

    companion object {
        fun startOf(file: String, added: Long, ms: Long): Long = CallRecordingNames.parse(file)?.time ?: (added - ms)
    }
}

object Tapes {
    const val WRITING = "writing"
    const val OFF = "off"
    const val NONE = "none"
    const val RECENT_MS = 14 * 24 * 60 * 60_000L
    private const val EARLY_MS = 30_000L
    private const val RINGING_MS = 120_000L
    private const val FRESH_MS = 90_000L
    private const val SEVERAL = 3

    fun pair(tapes: List<Tape>, calls: List<Call>): Map<Long, Call> {
        val talks = calls.filter { it.talked }.sortedBy { it.at }
        val found = HashMap<Long, Call>()
        for (tape in tapes) {
            val near = talks.filter { tape.at in it.at - EARLY_MS..it.at + RINGING_MS + it.sec * 1000 }
            val same = near.filter { party(tape, it) }
            same.ifEmpty { near }.minByOrNull { abs(tape.at - it.at) }?.let { found[tape.id] = it }
        }
        return found
    }

    fun byCall(tapes: List<Tape>, calls: List<Call>): Map<Long, Tape> {
        val pairs = pair(tapes, calls)
        return tapes.filter { it.id in pairs }.groupBy { pairs.getValue(it.id).id }.mapValues { (_, same) -> same.maxBy { it.sec } }
    }

    fun off(talks: Int, tapes: Int): Boolean = talks >= SEVERAL && tapes == 0

    fun fresh(call: Call, now: Long): Boolean = now - call.end < FRESH_MS

    fun why(call: Call?, now: Long, talks: Int, tapes: Int): String = when {
        off(talks, tapes) -> OFF
        call != null && fresh(call, now) -> WRITING
        else -> NONE
    }

    private fun party(tape: Tape, call: Call): Boolean =
        (tape.phone != null && tape.phone == call.phone) ||
            (tape.name != null && call.name != null && Called.of(tape.name).whole == Called.of(call.name).whole)
}
