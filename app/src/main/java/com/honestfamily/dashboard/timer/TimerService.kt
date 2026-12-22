package com.honestfamily.dashboard.timer

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.ServiceCompat

class TimerService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var sound: TimerSound
    private lateinit var notices: TimerNotices
    private var wake: PowerManager.WakeLock? = null
    private var timer: WorkoutTimer? = null

    override fun onCreate() {
        super.onCreate()
        sound = TimerSound(this)
        notices = TimerNotices(this)
        running = this
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val given = if (intent?.action == ACTION_START) WorkoutTimer.parse(intent.getStringExtra(EXTRA_TIMER)) else null
        val current = given ?: timer ?: TimerCenter.current(this)
        if (!foreground(current)) {
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent?.action) {
            ACTION_ADJUST -> adjust(intent.getIntExtra(EXTRA_SECONDS, 0))
            ACTION_SKIP -> skip()
            ACTION_SET_DONE -> setDone()
            else -> if (current == null) leave() else run(current)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        sound.stop()
        release()
        if (running === this) running = null
        super.onDestroy()
    }

    private fun run(next: WorkoutTimer) {
        timer = next
        TimerCenter.put(this, next)
        notices.clearTurn()
        sound.stop()
        plan()
    }

    private fun plan() {
        handler.removeCallbacksAndMessages(null)
        val timer = timer ?: return
        val now = System.currentTimeMillis()
        val view = timer.view(now)
        if (view.finished) {
            finish(timer)
            return
        }
        hold(timer.endsAt - now + 60_000)
        foreground(timer)
        val left = view.partEndsAt - now
        after(left - CountdownTone.BEFORE_END_MS) { sound.start(view.partEndsAt - System.currentTimeMillis()) }
        after(left - 5200) { sound.duck() }
        for (second in CountdownTone.TICKS downTo 1) {
            if (left >= second * 1000L) after(left - second * 1000L) { sound.tick() }
        }
        after(left) {
            if (view.part < timer.parts.lastIndex) {
                sound.end()
                plan()
                if (timer.parts[view.part + 1].seconds * 1000 > CountdownTone.TOTAL_MS) {
                    after(CountdownTone.TAIL_MS.toLong()) { sound.stop() }
                }
            } else {
                finish(timer)
            }
        }
    }

    fun adjust(seconds: Int) {
        val before = timer ?: return leave()
        val next = before.adjusted(seconds, System.currentTimeMillis())
        if (next === before) return
        timer = next
        TimerCenter.put(this, next)
        sound.stop()
        plan()
    }

    fun stop() {
        timer?.let { TimerCenter.close(this, it, false) }
        timer = null
        notices.clearTurn()
        leave()
    }

    private fun skip() {
        val before = timer ?: return leave()
        TimerCenter.close(this, before, false)
        timer = null
        if (before.rest) notices.turn(TimerCenter.turn(this), false)
        leave()
    }

    private fun finish(done: WorkoutTimer) {
        handler.removeCallbacksAndMessages(null)
        if (!sound.playing) sound.start(0)
        sound.duck()
        sound.end()
        timer = null
        TimerCenter.close(this, done, true)
        notices.turn(TimerCenter.turn(this), true)
        after(CountdownTone.TAIL_MS.toLong()) { leave() }
    }

    private fun setDone() {
        val turn = TimerCenter.turn(this)
        val row = turn?.queue?.firstOrNull() ?: return leave()
        val now = System.currentTimeMillis()
        TimerCenter.check(this, turn, row.key, now)
        val left = turn.copy(queue = turn.queue.drop(1))
        TimerCenter.moveTurn(this, left)
        val next = WorkoutTimer.afterSet(turn.queue, turn.date, turn.slot, now)
        if (next != null) {
            run(next)
        } else {
            notices.turn(left, false)
            leave()
        }
    }

    private fun leave() {
        handler.removeCallbacksAndMessages(null)
        sound.stop()
        release()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun foreground(timer: WorkoutTimer?): Boolean {
        val view = timer?.view(System.currentTimeMillis())
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        return try {
            ServiceCompat.startForeground(this, TimerNotices.RUNNING_ID, notices.running(timer, view), type)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun after(delay: Long, block: () -> Unit) {
        handler.postAtTime(block, SystemClock.uptimeMillis() + maxOf(0, delay))
    }

    private fun hold(ms: Long) {
        val lock = wake ?: (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "HonestFamily:workoutTimer")
            .apply { setReferenceCounted(false) }
            .also { wake = it }
        lock.acquire(ms)
    }

    private fun release() {
        wake?.let { if (it.isHeld) it.release() }
    }

    companion object {
        const val ACTION_START = "com.honestfamily.dashboard.timer.START"
        const val ACTION_ADJUST = "com.honestfamily.dashboard.timer.ADJUST"
        const val ACTION_SKIP = "com.honestfamily.dashboard.timer.SKIP"
        const val ACTION_SET_DONE = "com.honestfamily.dashboard.timer.SET_DONE"
        const val EXTRA_TIMER = "timer"
        const val EXTRA_SECONDS = "seconds"

        @Volatile
        var running: TimerService? = null
            private set
    }
}
