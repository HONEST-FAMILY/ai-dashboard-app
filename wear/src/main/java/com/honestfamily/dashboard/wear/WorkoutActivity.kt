package com.honestfamily.dashboard.wear

import android.Manifest
import android.app.RemoteInput
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.inputmethod.EditorInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import androidx.wear.ambient.AmbientLifecycleObserver
import androidx.wear.input.RemoteInputIntentHelper
import androidx.wear.input.wearableExtender
import com.honestfamily.dashboard.wear.workout.Home
import com.honestfamily.dashboard.wear.workout.Notices
import com.honestfamily.dashboard.wear.workout.WorkoutRepo
import com.honestfamily.dashboard.wear.workout.WorkoutWork
import com.honestfamily.dashboard.wear.workout.ui.Face
import com.honestfamily.dashboard.wear.workout.ui.Place
import com.honestfamily.dashboard.wear.workout.ui.SWIM_SLOT
import com.honestfamily.dashboard.wear.workout.ui.WorkoutApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class WorkoutActivity : ComponentActivity() {
    private lateinit var repo: WorkoutRepo
    private val face = Face()
    private var keyTaken = false
    private var touchedAt = 0L

    private val say = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val text = result.data?.let { RemoteInput.getResultsFromIntent(it) }?.getCharSequence(INPUT)?.toString()?.trim()
        if (!text.isNullOrEmpty()) add(text)
    }

    private val notice = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        repo.prefs.set(repo.prefs.options.value.copy(noticeAsked = true))
    }

    private val ambient = object : AmbientLifecycleObserver.AmbientLifecycleCallback {
        override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) {
            tick()
            face.ambient = true
        }

        override fun onUpdateAmbient() = tick()

        override fun onExitAmbient() {
            face.ambient = false
            repo.show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repo = WorkoutRepo.get(this)
        Notices.channels(this)
        lifecycleScope.launch(Dispatchers.Default) { WorkoutWork.keepFresh(applicationContext) }
        lifecycleScope.launch(Dispatchers.IO) { WatchVersion.tell(applicationContext) }
        lifecycle.addObserver(AmbientLifecycleObserver(this, ambient))
        setContent {
            WorkoutApp(
                repo = repo,
                face = face,
                askText = ::askText,
                askNotice = ::askNotice,
                needNotice = { !Notices.allowed(this) },
            )
        }
    }

    override fun onStart() {
        super.onStart()
        repo.show()
    }

    override fun onStop() {
        super.onStop()
        repo.hide()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        touchedAt = event.eventTime
        return super.dispatchTouchEvent(event)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && pressed(event)) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) keyTaken = swimKey()
            if (keyTaken) return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun pressed(event: KeyEvent): Boolean {
        val real = event.deviceId > 0 && event.flags and KeyEvent.FLAG_VIRTUAL_HARD_KEY == 0
        return real || event.eventTime - touchedAt > SWIPE_MS
    }

    private fun swimKey(): Boolean {
        val doc = (repo.home.value as? Home.Work)?.doc ?: return false
        val top = face.nav.top
        if (doc.slot != SWIM_SLOT || (top != Place.Main && top != Place.Timer) || face.note != null) return false
        val next = doc.board.next ?: return false
        if (face.hushed) return true
        val running = repo.timer.value
        when {
            repo.cue.value != null -> repo.clearCue()
            running != null -> {
                repo.skip()
                if (running.rest) face.nav.home()
            }
            next.timed -> if (repo.work(next.key)) face.nav.open(Place.Timer)
            else -> {
                face.checkedKey = next.key
                if (repo.check(next.key) && repo.timer.value != null) face.nav.open(Place.Timer)
            }
        }
        face.hush(KEY_GUARD_MS)
        return true
    }

    private fun askText() {
        if (face.adding) return
        val input = RemoteInput.Builder(INPUT)
            .setLabel("예) 자유형 25m\n3세트 30초 휴식")
            .wearableExtender {
                setEmojisAllowed(false)
                setInputActionType(EditorInfo.IME_ACTION_DONE)
            }
            .build()
        val intent: Intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
        RemoteInputIntentHelper.putRemoteInputsExtra(intent, listOf(input))
        RemoteInputIntentHelper.putTitleExtra(intent, "무엇을 할까요?")
        try {
            say.launch(intent)
        } catch (e: Exception) {
        }
    }

    private fun add(text: String) {
        face.adding = true
        lifecycleScope.launch {
            face.note = repo.add(text)
            face.adding = false
        }
    }

    private fun askNotice() {
        if (Build.VERSION.SDK_INT >= 33) {
            notice.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            repo.prefs.set(repo.prefs.options.value.copy(noticeAsked = true))
        }
    }

    private fun tick() {
        val now = LocalTime.now()
        face.minute = now.minute
        face.time = now.format(DateTimeFormatter.ofPattern("H:mm"))
    }

    private companion object {
        const val INPUT = "text"
        const val KEY_GUARD_MS = 900L
        const val SWIPE_MS = 900L
    }
}
