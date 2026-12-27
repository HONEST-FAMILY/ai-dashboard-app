package com.honestfamily.dashboard.wear

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import androidx.wear.ambient.AmbientLifecycleObserver
import com.honestfamily.dashboard.wear.stretch.StretchNotices
import com.honestfamily.dashboard.wear.stretch.StretchRepo
import com.honestfamily.dashboard.wear.stretch.ui.Mat
import com.honestfamily.dashboard.wear.stretch.ui.StretchApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class StretchActivity : ComponentActivity() {
    private lateinit var repo: StretchRepo
    private val mat = Mat()

    private val dimming = object : AmbientLifecycleObserver.AmbientLifecycleCallback {
        override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) {
            mat.tick()
            mat.dark = true
        }

        override fun onUpdateAmbient() = mat.tick()

        override fun onExitAmbient() {
            mat.dark = false
        }
    }

    private lateinit var ambient: AmbientLifecycleObserver

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repo = StretchRepo.get(this)
        StretchNotices.channel(this)
        lifecycleScope.launch(Dispatchers.IO) { WatchVersion.tell(applicationContext) }
        ambient = AmbientLifecycleObserver(this, dimming)
        lifecycle.addObserver(ambient)
        lifecycle.addObserver(LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME && !ambient.isAmbient) mat.dark = false })
        setContent { StretchApp(repo, mat) }
        if (savedInstanceState == null) begin(intent)
    }

    override fun onStart() {
        super.onStart()
        repo.tidy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        begin(intent)
    }

    private fun begin(intent: Intent) {
        val course = intent.getStringExtra(COURSE) ?: return
        intent.removeExtra(COURSE)
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        repo.tidy()
        if (repo.run.value == null) repo.start(course)
    }

    companion object {
        const val COURSE = "course"
    }
}
