package com.honestfamily.dashboard.wear

import android.Manifest
import android.app.RemoteInput
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.view.inputmethod.EditorInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.concurrent.futures.await
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import androidx.wear.ambient.AmbientLifecycleObserver
import androidx.wear.input.RemoteInputIntentHelper
import androidx.wear.input.wearableExtender
import androidx.wear.remote.interactions.RemoteActivityHelper
import com.honestfamily.dashboard.wear.work.WorkBuzz
import com.honestfamily.dashboard.wear.work.WorkNotices
import com.honestfamily.dashboard.wear.work.WorkReceiver
import com.honestfamily.dashboard.wear.work.WorkRepo
import com.honestfamily.dashboard.wear.work.ui.Desk
import com.honestfamily.dashboard.wear.work.ui.Spot
import com.honestfamily.dashboard.wear.work.ui.WorkApp
import com.honestfamily.dashboard.wear.work.ui.WorkHands
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class WatchActivity : ComponentActivity() {
    private lateinit var repo: WorkRepo
    private val desk = Desk()
    private var speaking = 0L

    private val say = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val text = result.data?.let { RemoteInput.getResultsFromIntent(it) }?.getCharSequence(INPUT)?.toString()?.trim()
        if (text.isNullOrEmpty()) return@registerForActivityResult
        val id = speaking
        lifecycleScope.launch {
            repo.awaitReady()
            if (id == 0L) repo.add(text) else desk.spoken(repo, id, text)
        }
    }

    private val notice = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        repo.prefs.set(repo.prefs.options.value.copy(asked = true))
        repo.arm()
    }

    private val dimming = object : AmbientLifecycleObserver.AmbientLifecycleCallback {
        override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) {
            desk.tick()
            desk.dark = true
            repo.hide()
        }

        override fun onUpdateAmbient() {
            desk.tick()
            repo.settle()
        }

        override fun onExitAmbient() = wake()
    }

    private lateinit var ambient: AmbientLifecycleObserver

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        speaking = savedInstanceState?.getLong(SPEAKING) ?: 0
        repo = WorkRepo.get(this)
        WorkNotices.channels(this)
        lifecycleScope.launch(Dispatchers.IO) { WatchVersion.tell(applicationContext) }
        ambient = AmbientLifecycleObserver(this, dimming)
        lifecycle.addObserver(ambient)
        lifecycle.addObserver(LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME && desk.dark && !ambient.isAmbient) wake() })
        setContent {
            WorkApp(
                repo = repo,
                desk = desk,
                hands = WorkHands(
                    speak = { id -> ask(id, "무엇을 시킬까요?") },
                    add = { ask(0, "무엇을 할까요?") },
                    phone = ::openOnPhone,
                    buzz = { WorkBuzz.done(this) },
                    askNotice = ::askNotice,
                    allowed = { WorkNotices.allowed(this) },
                ),
            )
        }
        if (savedInstanceState == null) openItem(intent) else pickAgain(savedInstanceState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openItem(intent)
    }

    override fun onStart() {
        super.onStart()
        desk.dark = false
        repo.show()
    }

    override fun onStop() {
        super.onStop()
        repo.hide()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) repo.hush()
        return super.dispatchTouchEvent(event)
    }

    private fun wake() {
        desk.dark = false
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) repo.show(seen = false)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(SPEAKING, speaking)
        desk.picking?.let {
            outState.putLong(PICKING, it.id)
            outState.putString(WORDS, it.text)
        }
    }

    private fun pickAgain(state: Bundle) {
        val id = state.getLong(PICKING)
        if (id != 0L) desk.nav.open(Spot.Pick(id, state.getString(WORDS)))
    }

    private fun openItem(intent: Intent) {
        val id = intent.getLongExtra(WorkReceiver.ITEM, 0)
        repo.opened()
        desk.home()
        if (id != 0L) desk.nav.open(Spot.Item(id))
    }

    private fun ask(id: Long, title: String) {
        speaking = id
        val input = RemoteInput.Builder(INPUT)
            .setLabel(title)
            .wearableExtender {
                setEmojisAllowed(false)
                setInputActionType(EditorInfo.IME_ACTION_DONE)
            }
            .build()
        val intent: Intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
        RemoteInputIntentHelper.putRemoteInputsExtra(intent, listOf(input))
        RemoteInputIntentHelper.putTitleExtra(intent, title)
        try {
            say.launch(intent)
        } catch (e: Exception) {
        }
    }

    private fun openOnPhone(issue: Long) {
        val page = Intent(Intent.ACTION_VIEW)
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .setData(Uri.parse("https://dashboard.honest-family.com/issues/$issue"))
        lifecycleScope.launch {
            val opened = try {
                RemoteActivityHelper(this@WatchActivity).startRemoteActivity(page).await()
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                false
            }
            repo.tellUser(if (opened) "폰에서 열었어요" else "폰이 연결돼 있지 않아요")
        }
    }

    private fun askNotice() {
        if (Build.VERSION.SDK_INT >= 33) {
            notice.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            repo.prefs.set(repo.prefs.options.value.copy(asked = true))
        }
    }

    private companion object {
        const val INPUT = "text"
        const val SPEAKING = "speaking"
        const val PICKING = "picking"
        const val WORDS = "words"
    }
}
