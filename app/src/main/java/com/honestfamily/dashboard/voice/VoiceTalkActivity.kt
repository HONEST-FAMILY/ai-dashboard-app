package com.honestfamily.dashboard.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import androidx.activity.addCallback
import androidx.appcompat.app.AppCompatActivity
import com.honestfamily.dashboard.AppConfig
import com.honestfamily.dashboard.MainActivity
import com.honestfamily.dashboard.R

class VoiceTalkActivity : AppCompatActivity() {
    private lateinit var title: TextView
    private lateinit var detail: TextView
    private lateinit var wave: VoiceWave
    private lateinit var moreWave: VoiceWave
    private lateinit var more: View
    private lateinit var madeMark: View
    private lateinit var buttons: View
    private lateinit var openButton: Button
    private lateinit var cancelButton: Button
    private val handler = Handler(Looper.getMainLooper())
    private var talked = false
    private var asked = false
    private val changed: () -> Unit = { runOnUiThread { render() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val byVoice = intent.getBooleanExtra(EXTRA_WATCH_ONLY, false)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(!byVoice && VoiceService.running == null)
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        setContentView(R.layout.activity_voice_talk)
        title = findViewById(R.id.text_voice_title)
        detail = findViewById(R.id.text_voice_detail)
        wave = findViewById(R.id.voice_wave)
        moreWave = findViewById(R.id.voice_wave_more)
        more = findViewById(R.id.voice_more)
        madeMark = findViewById(R.id.voice_made)
        buttons = findViewById(R.id.voice_buttons)
        openButton = findViewById(R.id.button_voice_open)
        cancelButton = findViewById(R.id.button_voice_cancel)
        findViewById<View>(R.id.voice_outside).setOnClickListener { if (!waitingForOrder()) finish() }
        findViewById<View>(R.id.button_voice_close).setOnClickListener { close() }
        onBackPressedDispatcher.addCallback(this) { close() }
        findViewById<View>(R.id.voice_card).setOnClickListener { }
        openButton.setOnClickListener { openIssue() }
        cancelButton.setOnClickListener { cancelOrder() }
        asked = savedInstanceState != null || byVoice
        VoiceCenter.listen(changed)
    }

    override fun onResume() {
        super.onResume()
        if (!asked) {
            asked = true
            if (!VoiceCenter.micAllowed(this)) {
                startActivity(Intent(this, VoiceSettingsActivity::class.java))
                finish()
                return
            }
            val by = if (intent.action == null) VoiceService.BUTTON else VoiceService.ASSIST
            if (!VoiceCenter.talking) VoiceService.talk(this, by)
        }
        render()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (!intent.getBooleanExtra(EXTRA_WATCH_ONLY, false)) asked = false
    }

    override fun onDestroy() {
        VoiceCenter.unlisten(changed)
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun render() {
        val state = VoiceCenter.state
        val order = state.order
        if (VoiceCenter.talking) {
            talked = true
            handler.removeCallbacksAndMessages(null)
        }
        val listening = state.phase == Phase.HEARING
        val thinking = state.phase == Phase.THINKING
        val made = order != null && order.made && order.status != "cancelled"
        val asking = made && order?.status == "need_project"
        val settled = made && !asking && !thinking
        madeMark.visibility = if (settled) View.VISIBLE else View.GONE
        wave.visibility = if (settled) View.INVISIBLE else View.VISIBLE
        wave.mode = when {
            listening -> VoiceWave.Mode.HEARING
            thinking -> VoiceWave.Mode.THINKING
            state.speaking -> VoiceWave.Mode.SPEAKING
            else -> VoiceWave.Mode.STILL
        }
        more.visibility = if (settled && listening) View.VISIBLE else View.GONE
        moreWave.mode = if (settled && listening) VoiceWave.Mode.HEARING else VoiceWave.Mode.STILL
        when {
            thinking -> say("정리하고 있어요", order?.title ?: "")
            order != null && order.status == "cancelled" && order.title == null -> say("취소할 것이 없어요", "방금 시킨 이슈가 없어요")
            order != null && order.status == "cancelled" -> say("취소했어요", order.title ?: "")
            asking -> say("어느 프로젝트인지 말씀해 주세요", order?.title ?: "")
            made -> say(order?.title ?: "", order?.project ?: "")
            listening -> say("듣고 있어요", "다 말씀하시면 알아서 정리할게요")
            state.clip == VoiceTalk.AGAIN -> say("잘 못 들었어요", "다시 말씀해 주세요")
            state.clip == VoiceTalk.SAVED_OFFLINE -> say("인터넷이 안 돼서 저장해 뒀어요", "연결되면 바로 등록할게요")
            state.clip == VoiceTalk.FAILED -> say("지금은 등록을 못 했어요", "저장해 두고 다시 해 볼게요")
            state.clip == VoiceTalk.NOTHING -> say("네, 그럼 들어가 볼게요", "")
            else -> say("네, 말씀 부탁드려요", "")
        }
        buttons.visibility = if (made) View.VISIBLE else View.GONE
        cancelButton.visibility = if (made && order?.status in UNDOABLE) View.VISIBLE else View.GONE
        if (talked && !VoiceCenter.talking) {
            handler.removeCallbacksAndMessages(null)
            handler.postDelayed({ finish() }, if (made) CLOSE_AFTER_MADE_MS else CLOSE_MS)
        }
    }

    private fun waitingForOrder(): Boolean = VoiceCenter.talking && VoiceCenter.state.order == null

    private fun close() {
        if (waitingForOrder()) VoiceService.running?.giveUp() else VoiceService.running?.hush()
        finish()
    }

    private fun say(first: String, second: String) {
        title.text = first
        detail.text = second
        detail.visibility = if (second.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun openIssue() {
        val url = VoiceCenter.state.order?.issueUrl ?: return
        startActivity(
            Intent(this, MainActivity::class.java)
                .putExtra(AppConfig.EXTRA_OPEN_URL, url)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        )
        finish()
    }

    private fun cancelOrder() {
        val order = VoiceCenter.state.order ?: return
        cancelButton.isEnabled = false
        val app = applicationContext
        Thread {
            val after = VoiceApi.cancel(app, order.id)
            runOnUiThread {
                cancelButton.isEnabled = true
                if (after != null) {
                    VoiceNotices(app).hideResult()
                    VoiceCenter.change { it.copy(order = after) }
                } else {
                    say("연결이 안 돼서 취소를 못 했어요", "이슈 화면에서 취소해 주세요")
                }
            }
        }.start()
    }

    companion object {
        private const val EXTRA_WATCH_ONLY = "watch_only"
        private val UNDOABLE = setOf("created", "need_project")
        private const val CLOSE_MS = 2_500L
        private const val CLOSE_AFTER_MADE_MS = 6_000L

        fun open(context: Context) {
            try {
                context.startActivity(
                    Intent(context, VoiceTalkActivity::class.java)
                        .putExtra(EXTRA_WATCH_ONLY, true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                )
            } catch (e: Exception) {
            }
        }
    }
}
