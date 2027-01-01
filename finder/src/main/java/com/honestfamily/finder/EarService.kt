package com.honestfamily.finder

import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.honestfamily.finder.ear.CallEar

class EarService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val mic = Mic(::fresh, ::hear)
    private var ear: CallEar? = null
    private var wake: PowerManager.WakeLock? = null
    private var heardAt = 0L

    @Volatile
    var deaf = false
        private set

    private val changed = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = look()
    }

    override fun onCreate() {
        super.onCreate()
        running = this
        wake = (getSystemService(Context.POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "finder:ear").apply { setReferenceCounted(false) }
        val events = IntentFilter().apply { EVENTS.forEach { addAction(it) } }
        ContextCompat.registerReceiver(this, changed, events, ContextCompat.RECEIVER_EXPORTED)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val type = if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
        val ready = try {
            ServiceCompat.startForeground(this, Notices.EAR, Notices(this).listening(), type)
            !Voice.fell(this)
        } catch (e: Exception) {
            false
        }
        if (!ready) {
            running = null
            Care.check(this)
            stopSelf()
            return START_NOT_STICKY
        }
        trust()
        look()
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        unregisterReceiver(changed)
        if (running === this) running = null
        rest()
        super.onDestroy()
    }

    fun look() {
        handler.post(::decide)
    }

    private fun decide() {
        if (running !== this) return
        handler.removeCallbacksAndMessages(null)
        if (Voice.wanted(this)) {
            wake?.acquire()
            mic.open()
        } else {
            rest()
        }
        handler.postDelayed(::decide, AGAIN_MS)
    }

    private fun rest() {
        mic.close()
        wake?.let { if (it.isHeld) it.release() }
    }

    @Synchronized
    private fun trust() {
        deaf = false
        heardAt = SystemClock.elapsedRealtime()
    }

    @Synchronized
    private fun fresh() {
        heardAt = SystemClock.elapsedRealtime()
        ear = ear?.also { it.reset() } ?: Voice.tried(this) { CallEar { name -> assets.open(name).use { it.readBytes() } } }
    }

    @Synchronized
    private fun hear(block: ShortArray, count: Int) {
        notice(block, count)
        if (ear?.accept(block, count, SystemClock.elapsedRealtime()) == null) return
        mic.close()
        Ring.start(this, Why.VOICE)
        look()
    }

    private fun notice(block: ShortArray, count: Int) {
        val now = SystemClock.elapsedRealtime()
        val sound = (0 until count).any { block[it].toInt() != 0 }
        if (sound) heardAt = now
        val before = deaf
        deaf = !sound && (deaf || now - heardAt > DEAF_MS)
        if (deaf != before) handler.post { Care.check(this) }
    }

    companion object {
        private const val DEAF_MS = 30_000L
        private const val AGAIN_MS = 20_000L
        private val EVENTS = listOf(
            Intent.ACTION_SCREEN_ON,
            Intent.ACTION_SCREEN_OFF,
            Intent.ACTION_USER_PRESENT,
            Intent.ACTION_POWER_CONNECTED,
            Intent.ACTION_POWER_DISCONNECTED,
            AudioManager.RINGER_MODE_CHANGED_ACTION,
            NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED,
            "android.media.VOLUME_CHANGED_ACTION",
        )

        @Volatile
        var running: EarService? = null
            private set

        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, EarService::class.java))
            } catch (e: Exception) {
                Care.check(context)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, EarService::class.java))
        }
    }
}
