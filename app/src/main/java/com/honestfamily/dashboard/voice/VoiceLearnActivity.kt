package com.honestfamily.dashboard.voice

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.honestfamily.dashboard.R

class VoiceLearnActivity : AppCompatActivity() {
    private enum class Page { START, READING, MEASURING, DONE, LEARNED }

    private lateinit var title: TextView
    private lateinit var note: TextView
    private lateinit var body: TextView
    private lateinit var promise: TextView
    private lateinit var line: TextView
    private lateinit var wave: VoiceWave
    private lateinit var next: TextView
    private lateinit var firstButton: Button
    private lateinit var secondButton: Button
    private val lines by lazy { VoiceProfile.lines(this) }
    private var again = false
    private var erased = false
    private val changed: () -> Unit = { runOnUiThread { render() } }

    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) begin() else Toast.makeText(this, "마이크를 허용해야 목소리를 익힐 수 있어요", Toast.LENGTH_LONG).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_voice_learn)
        title = findViewById(R.id.text_learn_title)
        note = findViewById(R.id.text_learn_note)
        body = findViewById(R.id.text_learn_body)
        promise = findViewById(R.id.text_learn_promise)
        line = findViewById(R.id.text_learn_line)
        wave = findViewById(R.id.wave_learn)
        next = findViewById(R.id.text_learn_next)
        firstButton = findViewById(R.id.button_learn_first)
        secondButton = findViewById(R.id.button_learn_second)
        findViewById<View>(R.id.button_back).setOnClickListener { finish() }
        again = savedInstanceState?.getBoolean(KEY_AGAIN) ?: false
        if (savedInstanceState == null) VoiceCenter.learn(null)
        VoiceCenter.listen(changed)
    }

    override fun onResume() {
        super.onResume()
        if ((getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isKeyguardLocked) finish() else render()
    }

    override fun onPause() {
        stop()
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_AGAIN, again)
    }

    override fun onDestroy() {
        VoiceCenter.unlisten(changed)
        super.onDestroy()
    }

    private fun begin() {
        erased = false
        if (VoiceCenter.micAllowed(this)) VoiceService.learn(this) else permission.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun stop() {
        if (VoiceCenter.learning?.going != true) return
        VoiceCenter.learn(null)
        VoiceService.running?.hush()
    }

    private fun erase() {
        VoiceProfile.erase(this)
        ListenLog.add(this, "learn", "result" to "erased")
        VoiceCenter.learn(null)
        erased = true
        render()
    }

    private fun page(now: Learning?): Page = when (now?.step) {
        Learning.Step.READING -> Page.READING
        Learning.Step.MEASURING -> Page.MEASURING
        Learning.Step.DONE -> Page.DONE
        Learning.Step.OPENING, Learning.Step.STOPPED -> Page.START
        null -> if (VoiceProfile.learned(this) && !again) Page.LEARNED else Page.START
    }

    private fun render() {
        val now = VoiceCenter.learning
        val page = page(now)
        if (now?.going == true) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        title.text = when (page) {
            Page.START -> getString(R.string.voice_learn_title)
            Page.READING -> "${now!!.line + 1}/${lines.size}"
            Page.MEASURING -> getString(R.string.voice_learn_measuring)
            Page.DONE -> getString(R.string.voice_learn_done)
            Page.LEARNED -> getString(R.string.voice_learned)
        }
        show(note, noteOf(page, now))
        show(
            body,
            when (page) {
                Page.START -> R.string.voice_learn_intro
                Page.DONE -> R.string.voice_learn_done_hint
                Page.LEARNED -> R.string.voice_learned_hint
                else -> null
            }
        )
        promise.visibility = if (page == Page.START || page == Page.LEARNED) View.VISIBLE else View.GONE
        line.visibility = if (page == Page.READING) View.VISIBLE else View.GONE
        if (page == Page.READING) line.text = lines[now!!.line]
        next.visibility = line.visibility
        wave.visibility = if (page == Page.READING || page == Page.MEASURING) View.VISIBLE else View.GONE
        wave.mode = when (page) {
            Page.READING -> VoiceWave.Mode.HEARING
            Page.MEASURING -> VoiceWave.Mode.THINKING
            else -> VoiceWave.Mode.STILL
        }
        firstButton.isEnabled = now?.step != Learning.Step.OPENING
        firstButton.alpha = if (firstButton.isEnabled) 1f else 0.5f
        when (page) {
            Page.START -> buttons(R.string.voice_learn_start to { begin() }, null)
            Page.READING, Page.MEASURING -> buttons(null, R.string.voice_close to { stop() })
            Page.DONE -> buttons(R.string.voice_ok to { finish() }, null)
            Page.LEARNED -> buttons(
                R.string.voice_learn_again to {
                    again = true
                    render()
                },
                R.string.voice_learn_erase to { erase() },
            )
        }
        secondButton.setTextColor(ContextCompat.getColor(this, if (page == Page.LEARNED) R.color.widget_rose else R.color.collector_text))
    }

    private fun noteOf(page: Page, now: Learning?): Int? = when {
        page == Page.START && now?.step == Learning.Step.STOPPED -> R.string.voice_learn_stopped
        page == Page.START && erased -> R.string.voice_learn_erased
        page != Page.READING -> null
        else -> when (now?.note) {
            Lesson.Note.SILENT -> R.string.voice_learn_silent
            Lesson.Note.SHORT -> R.string.voice_learn_short
            Lesson.Note.MIXED -> R.string.voice_learn_mixed
            else -> null
        }
    }

    private fun show(view: TextView, text: Int?) {
        view.visibility = if (text == null) View.GONE else View.VISIBLE
        if (text != null) view.setText(text)
    }

    private fun buttons(first: Pair<Int, () -> Unit>?, second: Pair<Int, () -> Unit>?) {
        listOf(firstButton to first, secondButton to second).forEach { (button, act) ->
            button.visibility = if (act == null) View.GONE else View.VISIBLE
            if (act != null) button.setText(act.first)
            button.setOnClickListener { act?.second?.invoke() }
        }
    }

    companion object {
        private const val KEY_AGAIN = "again"
    }
}
