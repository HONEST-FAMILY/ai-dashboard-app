package com.honestfamily.dashboard.stretch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.honestfamily.dashboard.AppConfig
import com.honestfamily.dashboard.MainActivity
import com.honestfamily.dashboard.R

class StretchGuide : Service() {
    private data class Shown(val title: String, val text: String, val playing: Boolean)

    private val handler = Handler(Looper.getMainLooper())
    private var wake: PowerManager.WakeLock? = null
    private var ready = false

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "스트레칭 안내", NotificationManager.IMPORTANCE_LOW).apply {
                description = "지금 동작과 다음 동작을 보여 줍니다"
                setShowBadge(false)
            },
        )
        running = this
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!foreground(shown ?: Shown("스트레칭", "", false)) || shown == null) {
            leave()
            return START_NOT_STICKY
        }
        ready = true
        when (intent?.action) {
            TOGGLE -> ear?.invoke("toggle")
            END -> ear?.invoke("end")
        }
        keepAwake()
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        shown = null
        leave()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        release()
        if (running === this) running = null
        super.onDestroy()
    }

    private fun refresh() {
        val now = shown ?: return leave()
        if (!ready) return
        getSystemService(NotificationManager::class.java).notify(ID, notice(now))
        keepAwake()
    }

    private fun keepAwake() {
        handler.removeCallbacksAndMessages(null)
        if (shown?.playing == true) {
            if (wake == null) {
                wake = getSystemService(PowerManager::class.java)
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "hf:stretch")
                    .apply { setReferenceCounted(false) }
            }
            wake?.acquire(AWAKE_MS)
        } else {
            release()
            handler.postDelayed({ hide() }, HELD_MS)
        }
    }

    private fun release() {
        wake?.takeIf { it.isHeld }?.release()
    }

    private fun leave() {
        release()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun foreground(now: Shown): Boolean = try {
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        ServiceCompat.startForeground(this, ID, notice(now), type)
        true
    } catch (e: Exception) {
        false
    }

    private fun notice(now: Shown): Notification = NotificationCompat.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_stat_timer)
        .setContentTitle(if (now.playing) now.title else "멈춤 · ${now.title}")
        .setContentText(now.text)
        .setColor(ContextCompat.getColor(this, R.color.ic_launcher_bg))
        .setCategory(NotificationCompat.CATEGORY_WORKOUT)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .setContentIntent(open())
        .addAction(0, if (now.playing) "멈추기" else "이어서", send(TOGGLE, 1))
        .addAction(0, "끝내기", send(END, 2))
        .build()

    private fun open(): PendingIntent = PendingIntent.getActivity(
        this,
        ID,
        Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(AppConfig.EXTRA_OPEN_URL, AppConfig.BASE_WEB + PAGE)
            .putExtra(MainActivity.EXTRA_KEEP_PAGE, PAGE),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun send(action: String, code: Int): PendingIntent = PendingIntent.getService(
        this,
        code,
        Intent(this, StretchGuide::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        private const val CHANNEL = "stretch_run"
        private const val ID = 1781
        private const val PAGE = "/fitness/stretch"
        private const val TOGGLE = "stretch.toggle"
        private const val END = "stretch.end"
        private const val AWAKE_MS = 20L * 60 * 1000
        private const val HELD_MS = 10L * 60 * 1000

        private var running: StretchGuide? = null
        private var shown: Shown? = null
        var ear: ((String) -> Unit)? = null

        fun show(context: Context, title: String, text: String, playing: Boolean) {
            val fresh = shown == null
            if (fresh && !playing) return
            shown = Shown(title, text, playing)
            if (!fresh && running != null) {
                running?.refresh()
                return
            }
            try {
                ContextCompat.startForegroundService(context, Intent(context, StretchGuide::class.java))
            } catch (e: Exception) {
                shown = null
            }
        }

        fun hide() {
            shown = null
            running?.takeIf { it.ready }?.leave()
        }
    }
}
