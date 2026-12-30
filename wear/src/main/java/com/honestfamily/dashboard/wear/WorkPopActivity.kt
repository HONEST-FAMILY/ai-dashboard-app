package com.honestfamily.dashboard.wear

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import androidx.wear.ambient.AmbientLifecycleObserver
import com.honestfamily.dashboard.wear.work.Pop
import com.honestfamily.dashboard.wear.work.WorkReceiver
import com.honestfamily.dashboard.wear.work.WorkRepo
import com.honestfamily.dashboard.wear.work.ui.PopPage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class WorkPopActivity : ComponentActivity() {
    private var pop by mutableStateOf<Pop?>(null)
    private var dark by mutableStateOf(false)
    private var shownAt = 0L
    private var ending: Job? = null

    private val dimming = object : AmbientLifecycleObserver.AmbientLifecycleCallback {
        override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) {
            dark = true
        }

        override fun onUpdateAmbient() = endWhenOld()

        override fun onExitAmbient() {
            dark = false
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        lifecycle.addObserver(AmbientLifecycleObserver(this, dimming))
        take(intent)
        setContent { pop?.let { PopPage(it, dark, open = ::open, close = ::close) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        take(intent)
    }

    override fun onResume() {
        super.onResume()
        endWhenOld()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) WorkRepo.get(this).hush()
        return super.dispatchTouchEvent(event)
    }

    private fun take(intent: Intent) {
        val next = Pop.of(intent) ?: return finish()
        pop = next
        shownAt = SystemClock.elapsedRealtime()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        ending?.cancel()
        ending = lifecycleScope.launch {
            delay(BRIGHT_MS)
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            delay(STAY_MS - BRIGHT_MS)
            finish()
        }
    }

    private fun endWhenOld() {
        if (SystemClock.elapsedRealtime() - shownAt > STAY_MS) finish()
    }

    private fun open() {
        val id = pop?.id ?: 0
        WorkRepo.get(this).hush()
        startActivity(
            Intent(this, WatchActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(WorkReceiver.ITEM, id),
        )
        finish()
    }

    private fun close() {
        WorkRepo.get(this).hush()
        finish()
    }

    private companion object {
        const val BRIGHT_MS = 12_000L
        const val STAY_MS = 10 * 60_000L
    }
}
