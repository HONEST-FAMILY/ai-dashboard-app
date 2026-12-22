package com.honestfamily.dashboard.wear.workout

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.util.Log
import com.honestfamily.dashboard.wear.BuildConfig

class Ticker(private val app: Context, private val signals: Signals, private val onEnd: (Long) -> Unit) {
    private val thread = HandlerThread("workout-timer", Process.THREAD_PRIORITY_URGENT_AUDIO).apply { start() }
    private val handler = Handler(thread.looper)
    private val power = app.getSystemService(PowerManager::class.java)
    private val awake = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "hf:workout-timer").apply { setReferenceCounted(false) }
    private var timer: WorkoutTimer? = null
    private var last = Countdown.MARKS + 1
    private var target = 0

    private val warm = Runnable { signals.warm() }
    private val quiet = Runnable { signals.quiet() }
    private val letGo = Runnable { signals.letGo() }
    private val fire = Runnable { mark() }

    fun set(next: WorkoutTimer?) {
        if (next != null) stayAwake(next)
        handler.post {
            val before = timer
            timer = next
            last = Countdown.MARKS + 1
            handler.removeCallbacks(fire)
            handler.removeCallbacks(warm)
            if (next == null) {
                if (before != null) rest()
            } else {
                stayAwake(next)
                schedule()
            }
        }
    }

    private fun stayAwake(next: WorkoutTimer) =
        awake.acquire(next.left(Now.moment(app)).coerceAtLeast(0) + 15_000)

    fun touch() {
        handler.post { signals.touch() }
    }

    fun tryOut() {
        handler.post {
            if (timer != null) return@post
            handler.removeCallbacks(quiet)
            handler.removeCallbacks(letGo)
            signals.warm()
            handler.postDelayed({ signals.tick() }, 250)
            handler.postDelayed({ signals.tick() }, 1250)
            handler.postDelayed({ signals.end() }, 2250)
            handler.postDelayed(letGo, 2250 + LET_GO_MS)
            handler.postDelayed(quiet, 2250 + QUIET_MS)
        }
    }

    private fun schedule() {
        val running = timer ?: return
        val left = running.left(Now.moment(app))
        val at = SystemClock.uptimeMillis()
        target = Countdown.mark(left, last)
        handler.postAtTime(fire, at + Countdown.wait(left, target))
        if (last > Countdown.MARKS) {
            handler.removeCallbacks(quiet)
            handler.postAtTime(warm, at + (left - WARM_MS).coerceAtLeast(0))
            if (left > WARM_MS) handler.postAtTime(letGo, at + LET_GO_MS)
        }
    }

    private fun mark() {
        val running = timer ?: return
        val mark = target
        val late = mark * 1000L - running.left(Now.moment(app))
        if (mark == 0) {
            signals.end()
            wake()
            timer = null
            onEnd(running.id)
            rest()
        } else {
            if (late < LATE_MS) signals.tick()
            last = mark
            schedule()
        }
        if (BuildConfig.DEBUG) Log.d(TAG, "mark=$mark late=${late}ms rest=${running.rest} key=${running.key}")
    }

    private fun rest() {
        handler.removeCallbacks(quiet)
        handler.removeCallbacks(letGo)
        handler.postDelayed(letGo, LET_GO_MS)
        handler.postDelayed(quiet, QUIET_MS)
        handler.postDelayed({ if (timer == null && awake.isHeld) awake.release() }, QUIET_MS)
    }

    private fun wake() {
        try {
            @Suppress("DEPRECATION")
            power.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
                "hf:workout-go",
            ).acquire(SCREEN_MS)
        } catch (e: Exception) {
        }
    }

    private companion object {
        const val TAG = "WorkoutTimer"
        const val WARM_MS = 6_500L
        const val LET_GO_MS = 850L
        const val QUIET_MS = 2_500L
        const val SCREEN_MS = 4_500L
        const val LATE_MS = 700L
    }
}
