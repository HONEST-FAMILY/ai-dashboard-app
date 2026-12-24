package com.honestfamily.dashboard.watch

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import com.honestfamily.dashboard.AppUpdate.Version
import com.honestfamily.dashboard.R

class WatchUpdateActivity : AppCompatActivity() {
    private lateinit var title: TextView
    private lateinit var versions: TextView
    private lateinit var guide: View
    private lateinit var byPhone: View

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_watch_update)
        title = findViewById(R.id.watch_update_title)
        versions = findViewById(R.id.watch_update_versions)
        guide = findViewById(R.id.watch_update_guide)
        byPhone = findViewById(R.id.watch_update_by_phone)
        val lines = findViewById<LinearLayout>(R.id.watch_update_lines)
        for ((at, text) in LINES.withIndex()) {
            val line = layoutInflater.inflate(R.layout.item_watch_line, lines, false)
            line.findViewById<TextView>(R.id.watch_line_number).text = "${at + 1}"
            line.findViewById<TextView>(R.id.watch_line_text).setText(text)
            lines.addView(line)
        }
        findViewById<View>(R.id.watch_update_back).setOnClickListener { finish() }
        findViewById<View>(R.id.watch_update_copy).setOnClickListener { copy() }
        byPhone.setOnClickListener { startActivity(Intent(this, WatchInstallActivity::class.java)) }
        show(intent.getIntExtra(NOW_CODE, 0), intent.getStringExtra(NOW_NAME).orEmpty())
    }

    override fun onResume() {
        super.onResume()
        val app = applicationContext
        Thread {
            val now = WatchApp.now(app) ?: return@Thread
            runOnUiThread { show(now.code, now.name) }
        }.start()
    }

    private fun show(code: Int, name: String) {
        val old = code < intent.getIntExtra(NEW_CODE, 0)
        guide.isVisible = old
        byPhone.isVisible = old
        title.setText(if (old) R.string.watch_update_title else R.string.watch_update_same_title)
        val newest = getString(R.string.watch_update_new, intent.getStringExtra(NEW_NAME).orEmpty())
        val whole = if (old) getString(R.string.watch_update_versions, name, newest) else getString(R.string.watch_update_now, name)
        versions.text = SpannableString(whole).apply {
            if (old) setSpan(StyleSpan(Typeface.BOLD), whole.length - newest.length, whole.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun copy() {
        val clip = ClipData.newPlainText(getString(R.string.watch_update_title), getString(R.string.watch_update_command))
        (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip)
        Toast.makeText(this, R.string.voice_copied, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val NOW_CODE = "now_code"
        private const val NOW_NAME = "now_name"
        private const val NEW_CODE = "new_code"
        private const val NEW_NAME = "new_name"
        private val LINES = listOf(R.string.watch_update_1, R.string.watch_update_2, R.string.watch_update_3, R.string.watch_update_4)

        fun intent(context: Context, now: Version, newest: Version): Intent = Intent(context, WatchUpdateActivity::class.java)
            .putExtra(NOW_CODE, now.code)
            .putExtra(NOW_NAME, now.name)
            .putExtra(NEW_CODE, newest.code)
            .putExtra(NEW_NAME, newest.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
