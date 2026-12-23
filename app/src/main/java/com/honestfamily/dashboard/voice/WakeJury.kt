package com.honestfamily.dashboard.voice

import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException

class WakeJury<T : Any>(
    private val worker: Executor,
    private val judge: (T, ShortArray, Int) -> WakeVerdict,
    private val passed: (T, WakeVerdict, List<T>) -> Unit,
    private val dropped: (T, WakeVerdict) -> Unit,
) {
    private class Case<T>(val mic: Mic, val call: T, val most: Int, var sound: ShortArray) {
        var turn = 0
        var judged = -1
        var closest: WakeVerdict? = null

        fun note(verdict: WakeVerdict) {
            if ((verdict.check ?: -1f) >= (closest?.check ?: -1f)) closest = verdict
        }
    }

    private val cases = LinkedHashMap<Mic, Case<T>>()
    private var working = false

    @Synchronized
    fun open(mic: Mic, call: T, sound: ShortArray, again: Int) {
        cases[mic] = Case(mic, call, again, sound)
        work()
    }

    @Synchronized
    fun of(mic: Mic): T? = cases[mic]?.call

    @Synchronized
    fun hear(mic: Mic, sound: () -> ShortArray) {
        val case = cases[mic] ?: return
        if (case.turn >= case.most) return
        case.turn++
        case.sound = sound()
        work()
    }

    @Synchronized
    fun clear() = cases.clear()

    private fun work() {
        if (working) return
        val case = cases.values.firstOrNull { it.judged < it.turn } ?: return
        val sound = case.sound
        val turn = case.turn
        working = true
        try {
            worker.execute { hold(case, sound, turn) }
        } catch (e: RejectedExecutionException) {
            working = false
            cases.clear()
        }
    }

    private fun hold(case: Case<T>, sound: ShortArray, turn: Int) {
        val verdict = judge(case.call, sound, turn)
        val tell = synchronized(this) {
            working = false
            case.judged = turn
            case.note(verdict)
            decide(case, verdict).also { work() }
        }
        tell?.invoke()
    }

    private fun decide(case: Case<T>, verdict: WakeVerdict): (() -> Unit)? {
        if (cases[case.mic] !== case) return null
        if (verdict.pass) {
            val others = cases.values.filter { it !== case }.map { it.call }
            cases.clear()
            return { passed(case.call, verdict, others) }
        }
        if (case.judged < case.most) return null
        cases.remove(case.mic)
        return { dropped(case.call, WakeVerdict(verdict.why, case.closest?.voice ?: verdict.voice, case.closest?.check)) }
    }
}
