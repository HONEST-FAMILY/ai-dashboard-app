package com.honestfamily.dashboard.wear.stretch

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import com.honestfamily.dashboard.wear.workout.Now
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class StretchService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var repo: StretchRepo

    override fun onCreate() {
        super.onCreate()
        running = true
        repo = StretchRepo.get(this)
        StretchNotices.channel(this)
        front()
        scope.launch {
            repo.run.collectLatest { run ->
                val course = run?.let { repo.course(it.course) }
                if (run == null || course == null) {
                    delay(LINGER_MS)
                    leave()
                } else if (run.held) {
                    StretchNotices.update(this@StretchService, StretchNotices.of(this@StretchService, run, course))
                    delay(StretchRepo.HOLD_MS)
                    repo.stop()
                } else {
                    while (true) {
                        StretchNotices.update(this@StretchService, StretchNotices.of(this@StretchService, run, course))
                        val elapsed = run.elapsed(Now.moment(this@StretchService))
                        val next = course.starts.firstOrNull { it > elapsed } ?: break
                        delay(next - elapsed + 40)
                    }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        front()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        running = false
        scope.cancel()
        super.onDestroy()
    }

    private fun front() {
        try {
            val run = repo.run.value
            val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH else 0
            ServiceCompat.startForeground(this, StretchNotices.ID, StretchNotices.of(this, run, run?.let { repo.course(it.course) }), type)
        } catch (e: Exception) {
        }
    }

    private fun leave() {
        running = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        private const val LINGER_MS = 4_000L

        @Volatile
        private var running = false

        fun start(context: Context) {
            if (running) return
            try {
                context.startForegroundService(Intent(context, StretchService::class.java))
            } catch (e: Exception) {
            }
        }
    }
}
