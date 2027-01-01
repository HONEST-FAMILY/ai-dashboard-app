package com.honestfamily.finder

import android.animation.ArgbEvaluator
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.activity.addCallback
import androidx.appcompat.app.AppCompatActivity

class FoundActivity : AppCompatActivity() {
    private val blend = ArgbEvaluator()
    private var shownAt = 0L

    private val glow = object : Runnable {
        override fun run() {
            val turn = (SystemClock.uptimeMillis() - shownAt) % (2 * GLOW_MS) / GLOW_MS.toFloat()
            paint(blend.evaluate(if (turn < 1) turn else 2 - turn, getColor(R.color.signal), getColor(R.color.paper)) as Int)
            window.decorView.postDelayed(this, FRAME_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL }
        setContentView(R.layout.activity_found)
        Words.whole(findViewById<View>(R.id.found))
        findViewById<View>(R.id.button_found).setOnClickListener { found() }
        onBackPressedDispatcher.addCallback(this) { found() }
        here = this
    }

    override fun onResume() {
        super.onResume()
        val ring = RingService.running
        if (ring == null) {
            finish()
            return
        }
        shown = true
        findViewById<TextView>(R.id.text_reason).text = Words.whole(ring.words)
        shownAt = SystemClock.uptimeMillis()
        window.decorView.removeCallbacks(glow)
        glow.run()
    }

    override fun onPause() {
        shown = false
        leftAt = SystemClock.elapsedRealtime()
        window.decorView.removeCallbacks(glow)
        super.onPause()
    }

    override fun onDestroy() {
        if (here === this) here = null
        super.onDestroy()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_UP) found()
        return super.dispatchTouchEvent(event)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) found()
        return true
    }

    @Suppress("DEPRECATION")
    private fun paint(color: Int) {
        findViewById<View>(R.id.found).setBackgroundColor(color)
        window.statusBarColor = color
        window.navigationBarColor = color
    }

    private fun found() {
        RingService.running?.stop(true)
        finish()
    }

    companion object {
        private const val GLOW_MS = 700L
        private const val FRAME_MS = 40L
        private const val JUST_MS = 1_000L

        @Volatile private var here: FoundActivity? = null

        @Volatile private var leftAt = 0L

        val shownJustNow: Boolean get() = shown || leftAt != 0L && SystemClock.elapsedRealtime() - leftAt < JUST_MS

        @Volatile
        var shown = false
            private set

        fun intent(context: Context): Intent =
            Intent(context, FoundActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)

        fun close() {
            here?.let { screen -> screen.runOnUiThread { screen.finish() } }
        }
    }
}
