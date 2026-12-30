package com.honestfamily.dashboard.wear.stretch

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.util.Log
import com.honestfamily.dashboard.wear.BuildConfig
import com.honestfamily.dashboard.wear.workout.Now

class StretchTicker(private val app: Context, private val voice: StretchVoice, private val onEnd: (Long) -> Unit) {
    private val thread = HandlerThread("stretch", Process.THREAD_PRIORITY_URGENT_AUDIO).apply { start() }
    private val handler = Handler(thread.looper)
    private val power = app.getSystemService(PowerManager::class.java)
    private val awake = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "hf:stretch").apply { setReferenceCounted(false) }
    private var run: StretchRun? = null
    private var course: Course? = null
    private var passed = 0L

    private val fire = Runnable { mark() }
    private val letGo = Runnable { voice.letGo() }
    private val hello = Runnable { say(HELLO) }
    private val quiet = Runnable {
        voice.close()
        if (awake.isHeld) awake.release()
    }

    enum class Cue { START, JUMP, RESUME, RESTORE }

    fun go(next: StretchRun, plan: Course, cue: Cue, from: Long? = null) {
        stayAwake(next, plan)
        handler.post {
            clear()
            stayAwake(next, plan)
            run = next
            course = plan
            val elapsed = next.elapsed(Now.moment(app))
            passed = if (from != null) from - 1 else elapsed
            val now = when (cue) {
                Cue.START -> HELLO
                Cue.RESUME -> plan.said(elapsed)
                else -> null
            }
            voice.open(setOfNotNull(now) + plan.clips(passed) + listOf(HELLO, BYE))
            if (cue == Cue.START) handler.postDelayed(hello, HELLO_MS)
            if (cue == Cue.RESUME && (plan.after(elapsed)?.at ?: 0) - elapsed > NEAR_MS) say(now)
            schedule()
        }
    }

    private fun stayAwake(next: StretchRun, plan: Course) =
        awake.acquire((plan.total - next.elapsed(Now.moment(app))).coerceAtLeast(0) + SPARE_MS)

    fun stop() {
        handler.post {
            clear()
            run = null
            handler.postDelayed(quiet, QUIET_MS)
        }
    }

    fun tryOut(clip: String?) {
        handler.post {
            if (run != null) return@post
            handler.removeCallbacks(quiet)
            voice.open(listOfNotNull(clip))
            handler.postDelayed({
                voice.change()
                say(clip)
            }, 500)
            handler.postDelayed(quiet, QUIET_MS)
        }
    }

    fun touch() {
        handler.post { voice.touch() }
    }

    private fun clear() {
        handler.removeCallbacks(fire)
        handler.removeCallbacks(hello)
        handler.removeCallbacks(quiet)
    }

    private fun schedule() {
        val now = run ?: return
        val next = course?.after(passed) ?: return
        handler.postDelayed(fire, (next.at - now.elapsed(Now.moment(app))).coerceAtLeast(0))
    }

    private fun mark() {
        val now = run ?: return
        val plan = course ?: return
        val mark = plan.after(passed) ?: return
        val late = now.elapsed(Now.moment(app)) - mark.at
        if (late < 0) return schedule()
        passed = mark.at
        if (mark.move == plan.moves.size) {
            voice.end()
            say(BYE)
            wake()
            run = null
            onEnd(now.id)
            handler.postDelayed(quiet, QUIET_MS)
        } else {
            if (late < LATE_MS) {
                if (mark.opens) voice.change() else voice.turn()
                say(mark.clip)
                if (mark.opens) wake()
            }
            schedule()
        }
        if (BuildConfig.DEBUG) Log.d(TAG, "mark=${mark.move}.${mark.beat} clip=${mark.clip} at=${mark.at} late=${late}ms")
    }

    private fun say(clip: String?) {
        if (clip == null) return
        handler.removeCallbacks(letGo)
        voice.say(clip)
        handler.postDelayed(letGo, LET_GO_MS)
    }

    @Suppress("DEPRECATION")
    private fun wake() {
        try {
            power.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
                "hf:stretch-go",
            ).acquire(SCREEN_MS)
        } catch (e: Exception) {
        }
    }

    companion object {
        const val HELLO = "hello"
        const val BYE = "bye"
        private const val TAG = "Stretch"
        private const val HELLO_MS = 700L
        private const val LET_GO_MS = 2_600L
        private const val QUIET_MS = 6_000L
        private const val SPARE_MS = 20_000L
        private const val SCREEN_MS = 4_500L
        private const val LATE_MS = 1_200L
        private const val NEAR_MS = 2_500L
    }
}
