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
    private var ending = false
    private var lastStart = 0
    private var offset = wallAhead()

    override fun onCreate() {
        super.onCreate()
        sound = TimerSound(this)
        notices = TimerNotices(this)
        running = this
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStart = startId
        val given = if (intent?.action == ACTION_START) WorkoutTimer.parse(intent.getStringExtra(EXTRA_TIMER)) else null
        val next = given ?: if (timer == null) TimerCenter.current(this) else null
        if (!foreground(next ?: timer)) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (next != null) run(next)
        when (intent?.action) {
            ACTION_ADJUST -> adjust(intent.getIntExtra(EXTRA_SECONDS, 0))
            ACTION_SKIP -> skip()
            ACTION_SET_DONE -> setDone(intent.getStringExtra(EXTRA_KEY))
            else -> leaveIfIdle()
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
        ending = false
        offset = wallAhead()
        TimerCenter.put(this, next)
        notices.clearTurn()
        sound.stop()
        plan()
    }

    private fun plan() {
        handler.removeCallbacksAndMessages(null)
        val timer = timer ?: return
        val now = now()
        val view = timer.view(now)
        if (view.finished) {
            finish(timer)
            return
        }
        hold(timer.endsAt - now + 60_000)
        foreground(timer)
        val left = view.partEndsAt - now
        TimerAlarm.set(this, left - TimerAlarm.BEFORE_END_MS)
        after(left - CountdownTone.BEFORE_END_MS) { sound.start(view.partEndsAt - now()) }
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
        val before = timer ?: return leaveIfIdle()
        val next = before.adjusted(seconds, now())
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
        val before = timer ?: return leaveIfIdle()
        TimerCenter.close(this, before, false)
        timer = null
        if (before.rest) notices.turn(TimerCenter.turn(this), false)
        leave()
    }

    private fun finish(done: WorkoutTimer) {
        handler.removeCallbacksAndMessages(null)
        val late = now() - done.endsAt > LATE_MS
        if (!late) {
            if (!sound.playing) sound.start(0)
            sound.duck()
            sound.end()
        }
        timer = null
        ending = true
        TimerCenter.close(this, done, true)
        notices.turn(TimerCenter.turn(this), !late)
        after(if (late) 0L else CountdownTone.TAIL_MS.toLong()) { leave() }
    }

    private fun setDone(key: String?) {
        if (timer != null) return
        val turn = TimerCenter.turn(this)
        val row = turn?.queue?.firstOrNull()
        if (row == null || !turn.accepts(key, TimerCenter.sinceCheck())) return leaveIfIdle()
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

    private fun leaveIfIdle() {
        if (timer == null && !ending) leave()
    }

    private fun leave() {
        handler.removeCallbacksAndMessages(null)
        ending = false
        sound.stop()
        TimerAlarm.clear(this)
        release()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf(lastStart)
    }

    private fun foreground(timer: WorkoutTimer?): Boolean {
        val view = timer?.view(now())
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        return try {
            ServiceCompat.startForeground(this, TimerNotices.RUNNING_ID, notices.running(timer, view), type)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun now(): Long = SystemClock.elapsedRealtime() + offset

    private fun wallAhead(): Long = System.currentTimeMillis() - SystemClock.elapsedRealtime()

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
        const val ACTION_WAKE = "com.honestfamily.dashboard.timer.WAKE"
        const val EXTRA_TIMER = "timer"
        const val EXTRA_SECONDS = "seconds"
        const val EXTRA_KEY = "key"
        private const val LATE_MS = 60_000L

        @Volatile
        var running: TimerService? = null
            private set
    }
}
