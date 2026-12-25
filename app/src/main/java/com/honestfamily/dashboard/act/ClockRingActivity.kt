package com.honestfamily.dashboard.act

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.honestfamily.dashboard.R

class ClockRingActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_clock_ring)
        findViewById<Button>(R.id.button_clock_stop).setOnClickListener {
            Clocks.quiet(this)
            finish()
        }
        findViewById<Button>(R.id.button_clock_again).setOnClickListener {
            Clocks.again(this)
            finish()
        }
        shown = this
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        render()
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    override fun onDestroy() {
        if (shown === this) shown = null
        super.onDestroy()
    }

    private fun render() {
        val rows = Clocks.ringing(this)
        if (rows.isEmpty()) {
            finish()
            return
        }
        findViewById<TextView>(R.id.text_clock_time).text = ClockWords.time(System.currentTimeMillis())
        findViewById<TextView>(R.id.text_clock_title).text = ClockWords.title(rows)
    }

    companion object {
        @Volatile private var shown: ClockRingActivity? = null

        fun intent(context: Context): Intent =
            Intent(context, ClockRingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)

        fun close() {
            shown?.let { screen -> screen.runOnUiThread { screen.finish() } }
        }
    }
}
