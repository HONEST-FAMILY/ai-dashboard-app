package com.honestfamily.finder

import android.app.KeyguardManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

class RingService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var loudly: Loudly
    private lateinit var light: Light
    private lateinit var lift: Lift
    private lateinit var keys: Keys
    private var wake: PowerManager.WakeLock? = null
    private var why = Why.TRY
    private var startedAt = 0L
    private var locked = false
    private var ringing = false
    private var lifted = false
    private var caring = false

    var words = ""
        private set

    private val line = object : Runnable {
        override fun run() {
            if (!Calls.ringing(this@RingService)) {
                callEnded()
                return
            }
            loudly.keep()
            handler.postDelayed(this, LOOK_MS)
        }
    }

    private val pressed = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!ringing || SystemClock.elapsedRealtime() - startedAt < UNTOUCHED_MS) return
            when (intent.action) {
                VOLUME_CHANGED -> if (why != Why.CALL && loudly.touched(intent.getIntExtra(STREAM, -1), intent.getIntExtra(VALUE, -1))) stop()
                Intent.ACTION_USER_PRESENT -> if (locked) stop()
                Intent.ACTION_SCREEN_OFF -> if (lifted && (why == Why.CALL || FoundActivity.shownJustNow)) stop()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        running = this
        loudly = Loudly(this)
        light = Light(this)
        lift = Lift(this) { lifted = true }
        keys = Keys(this) { stop() }
        val events = IntentFilter().apply {
            addAction(VOLUME_CHANGED)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        ContextCompat.registerReceiver(this, pressed, events, ContextCompat.RECEIVER_EXPORTED)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        why = Why.entries.firstOrNull { it.name == intent?.getStringExtra(Ring.WHY) } ?: Why.TRY
        val who = intent?.getStringExtra(Ring.WHO).orEmpty()
        words = Notices(this).reason(why, who)
        if (Notices(this).caring()) {
            caring = true
            Notices(this).cared()
        }
        try {
            val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
            ServiceCompat.startForeground(this, Notices.RING, Notices(this).ringing(why, who), type)
        } catch (e: Exception) {
            Notices(this).alone()
            stopSelf()
            return START_NOT_STICKY
        }
        if (why == Why.CALL && !Calls.ringing(this)) {
            stop()
            return START_NOT_STICKY
        }
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed(::stop, if (why == Why.CALL) CALL_MS else LENGTH_MS)
        if (why == Why.CALL) handler.post(line)
        if (!ringing) begin(who)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        end()
        unregisterReceiver(pressed)
        if (running === this) running = null
        super.onDestroy()
        EarService.running?.look()
        if (caring) Care.check(this)
    }

    fun callEnded() {
        if (why == Why.CALL) stop()
    }

    fun stop() {
        end()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun begin(who: String) {
        ringing = true
        lifted = false
        startedAt = SystemClock.elapsedRealtime()
        locked = (getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isDeviceLocked
        wake = (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "finder:ring")
            .apply { acquire(CALL_MS + 5_000) }
        EarService.running?.look()
        Past.add(this, why, who)
        val sound = loudly.start()
        light.start()
        lift.start()
        keys.start(sound)
        if (why == Why.TRY) startActivity(FoundActivity.intent(this))
    }

    private fun end() {
        handler.removeCallbacksAndMessages(null)
        if (!ringing) return
        ringing = false
        keys.stop()
        lift.stop()
        light.stop()
        loudly.stop()
        endedAt = SystemClock.elapsedRealtime()
        wake?.let { if (it.isHeld) it.release() }
        wake = null
        FoundActivity.close()
    }

    companion object {
        const val LENGTH_MS = 60_000L
        private const val CALL_MS = 120_000L
        private const val LOOK_MS = 200L
        private const val UNTOUCHED_MS = 1_200L
        private const val VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        private const val STREAM = "android.media.EXTRA_VOLUME_STREAM_TYPE"
        private const val VALUE = "android.media.EXTRA_VOLUME_STREAM_VALUE"

        @Volatile
        var running: RingService? = null
            private set

        @Volatile
        var endedAt = 0L
            private set
    }
}
