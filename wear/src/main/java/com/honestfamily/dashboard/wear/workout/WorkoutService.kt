package com.honestfamily.dashboard.wear.workout

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class WorkoutService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var repo: WorkoutRepo

    override fun onCreate() {
        super.onCreate()
        running = true
        repo = WorkoutRepo.get(this)
        Notices.channels(this)
        front()
        scope.launch {
            repo.awaitReady()
            combine(repo.home, repo.timer) { home, timer -> home to timer }.collectLatest { (home, timer) ->
                val doc = (home as? Home.Work)?.doc
                if (timer == null && (doc == null || !doc.started || doc.board.finished)) {
                    leave()
                } else {
                    Notices.update(this@WorkoutService, Notices.run(this@WorkoutService, home, timer))
                    if (timer == null && doc != null) {
                        delay((doc.touchedAt + IDLE_MS - System.currentTimeMillis()).coerceAtLeast(0))
                        leave()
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
            val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH else 0
            ServiceCompat.startForeground(this, Notices.RUN_ID, Notices.run(this, repo.home.value, repo.timer.value), type)
        } catch (e: Exception) {
        }
    }

    private fun leave() {
        running = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        private const val IDLE_MS = 40L * 60 * 1000

        @Volatile
        private var running = false

        fun start(context: Context) {
            if (running) return
            try {
                context.startForegroundService(Intent(context, WorkoutService::class.java))
            } catch (e: Exception) {
            }
        }
    }
}
