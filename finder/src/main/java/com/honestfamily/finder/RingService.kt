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
    private var who = ""
    private var place = Notices.RING
    private var startedAt = 0L
    private var locked = false
    private var ringing = false
    private var lifted = false
    private var caring = false

    var words = ""
        private set

    private val written = Runnable { if (refused()) stop(true) else showAgain() }
    private val writtenLate = Runnable { if (refused()) stop(true) else if (covered()) showAgain() }

    private val pressed = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            android.util.Log.i("finder-probe", "told ${intent.action?.substringAfterLast('.')} stream ${intent.getIntExtra(STREAM, -1)} value ${intent.getIntExtra(VALUE, -1)} ringing $ringing lifted $lifted shown ${FoundActivity.shownJustNow}")
            if (!ringing || SystemClock.elapsedRealtime() - startedAt < UNTOUCHED_MS) return
            when (intent.action) {
                VOLUME_CHANGED -> if (loudly.touched(intent.getIntExtra(STREAM, -1), intent.getIntExtra(VALUE, -1))) stop(true)
                Intent.ACTION_USER_PRESENT -> if (locked) stop(true)
                Intent.ACTION_SCREEN_OFF -> if (lifted && FoundActivity.shownJustNow) stop(true)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        running = this
        loudly = Loudly(this)
        light = Light(this)
        lift = Lift(this) { held ->
            if (held) lifted = true
            loudly.soften(held)
        }
        keys = Keys(this) { stop(true) }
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
        who = intent?.getStringExtra(Ring.WHO).orEmpty()
        words = Notices(this).reason(why, who)
        if (Notices(this).caring() && android.provider.Settings.Global.getInt(contentResolver, "finder_keep", 0) == 0) {
            caring = true
            Notices(this).cared()
        }
        try {
            show()
        } catch (e: Exception) {
            Notices(this).alone()
            stopSelf()
            return START_NOT_STICKY
        }
        if (!ringing && why == Why.CALL && Calls.settled(this)) {
            stop(false)
            return START_NOT_STICKY
        }
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ stop(false) }, LENGTH_MS)
        if (!ringing) begin()
        if (why == Why.CALL && !Calls.ringing(this)) callEnded()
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
        if (!ringing) return
        handler.removeCallbacks(written)
        handler.removeCallbacks(writtenLate)
        handler.postDelayed(written, WRITTEN_MS)
        handler.postDelayed(writtenLate, WRITTEN_LATE_MS)
    }

    fun stop(found: Boolean) {
        android.util.Log.i("finder-probe", "stop $found ringing $ringing " + Throwable().stackTrace.drop(1).take(4).joinToString(" < ") { it.className.substringAfterLast('.') + "." + it.methodName })
        if (found) Calls.forget(this)
        end()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun refused(): Boolean =
        why == Why.CALL && Calls.refused(this, System.currentTimeMillis() - (SystemClock.elapsedRealtime() - startedAt))

    private fun covered(): Boolean =
        (getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isKeyguardLocked || !(getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive

    private fun show() {
        android.util.Log.i("finder-probe", "show $place $why")
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, place, Notices(this).ringing(why, who), type)
    }

    private fun showAgain() {
        if (!ringing || FoundActivity.shown) return
        place = if (place == Notices.RING) Notices.RING_AGAIN else Notices.RING
        show()
    }

    private fun begin() {
        ringing = true
        lifted = false
        startedAt = SystemClock.elapsedRealtime()
        locked = (getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isDeviceLocked
        wake = (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "finder:ring")
            .apply { acquire(LENGTH_MS + 5_000) }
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
        private const val UNTOUCHED_MS = 1_200L
        private const val WRITTEN_MS = 1_500L
        private const val WRITTEN_LATE_MS = 4_000L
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
