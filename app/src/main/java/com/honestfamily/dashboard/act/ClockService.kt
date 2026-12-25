package com.honestfamily.dashboard.act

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
import androidx.core.content.ContextCompat
import com.honestfamily.dashboard.voice.VoiceCenter

class ClockService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val talked: () -> Unit = { handler.post(::hush) }
    private val waited = Runnable { hush() }
    private lateinit var notices: ClockNotices
    private lateinit var sound: ClockSound
    private var wake: PowerManager.WakeLock? = null
    private var shown = ""
    private var latest = 0

    override fun onCreate() {
        super.onCreate()
        notices = ClockNotices(this)
        sound = ClockSound(this)
        running = this
        Hush.watch()
        VoiceCenter.listen(talked)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latest = startId
        running = this
        when (intent?.action) {
            STOP -> Clocks.quiet(this)
            AGAIN -> Clocks.again(this)
        }
        refresh(intent?.action == null)
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        VoiceCenter.unlisten(talked)
        if (running === this) running = null
        sound.stop()
        wake?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    fun changed() {
        handler.post { if (running === this) refresh(false) }
    }

    private fun refresh(started: Boolean) {
        handler.removeCallbacksAndMessages(null)
        Clocks.over(this).forEach { notices.missed(it, false) }
        val rows = Clocks.ringing(this)
        val now = rows.joinToString { "${it.id}@${it.at}" }
        if (started || (rows.isNotEmpty() && now != shown)) foreground(rows)
        shown = now
        if (rows.isEmpty()) {
            leave()
            return
        }
        hold()
        sound.start(rows.none { it.timer }, Hush.leftMs() > 0)
        hush()
        handler.postDelayed({ refresh(false) }, maxOf(1_000, rows.minOf { it.at } + Clocks.RING_MS - System.currentTimeMillis()))
    }

    private fun hush() {
        val left = Hush.leftMs()
        sound.hush(left > 0)
        handler.removeCallbacks(waited)
        if (left > 0) handler.postDelayed(waited, left)
    }

    private fun leave() {
        running = null
        endedAt = SystemClock.elapsedRealtime()
        sound.stop()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf(latest)
        ClockRingActivity.close()
    }

    private fun foreground(rows: List<Clock>) {
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        try {
            ServiceCompat.startForeground(this, ClockNotices.RING_ID, if (rows.isEmpty()) notices.nothing() else notices.ringing(rows), type)
        } catch (e: Exception) {
            if (rows.isNotEmpty()) notices.alone(rows)
        }
    }

    private fun hold() {
        val lock = wake ?: (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "HonestFamily:clock")
            .apply { setReferenceCounted(false) }
            .also { wake = it }
        lock.acquire(Clocks.RING_MS + 30_000)
    }

    companion object {
        const val STOP = "com.honestfamily.dashboard.act.CLOCK_STOP"
        const val AGAIN = "com.honestfamily.dashboard.act.CLOCK_AGAIN"

        private const val JUST_NOW_MS = 20_000L
        @Volatile private var endedAt = 0L

        @Volatile
        var running: ClockService? = null
            private set

        fun justEnded(): Boolean = running != null || (endedAt > 0 && SystemClock.elapsedRealtime() - endedAt < JUST_NOW_MS)

        fun ring(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, ClockService::class.java))
            } catch (e: Exception) {
                ClockNotices(context).alone(Clocks.all(context).filter { it.days.isEmpty() && it.at <= System.currentTimeMillis() })
            }
        }
    }
}
