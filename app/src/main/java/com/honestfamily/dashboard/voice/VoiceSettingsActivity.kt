package com.honestfamily.dashboard.voice

import android.Manifest
import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import com.honestfamily.dashboard.AppConfig
import com.honestfamily.dashboard.MainActivity
import com.honestfamily.dashboard.R
import java.text.SimpleDateFormat
import java.util.Locale

class VoiceSettingsActivity : AppCompatActivity() {
    private lateinit var onSwitch: SwitchCompat
    private lateinit var stateText: TextView
    private lateinit var practiceBox: View
    private lateinit var practiceButton: Button
    private lateinit var practiceText: TextView
    private lateinit var practiceBar: ProgressBar
    private lateinit var checks: ViewGroup
    private lateinit var earphoneSwitch: SwitchCompat
    private lateinit var earphoneText: TextView
    private lateinit var earphoneAdd: Button
    private lateinit var orders: ViewGroup
    private lateinit var ordersEmpty: TextView
    private val levels = LinkedHashMap<Sensitivity, Button>()
    private val handler = Handler(Looper.getMainLooper())
    private var rendering = false
    private var afterPermission: (() -> Unit)? = null
    private val changed: () -> Unit = { runOnUiThread { renderState() } }

    private val ticker = object : Runnable {
        override fun run() {
            renderPractice()
            handler.postDelayed(this, if (VoiceCenter.practising) 80 else 1_000)
        }
    }

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val next = afterPermission
        afterPermission = null
        if (VoiceCenter.micAllowed(this)) {
            next?.invoke()
        } else {
            Toast.makeText(this, "마이크를 허용해야 들을 수 있어요. ‘앱 정보’ → 권한 → 마이크에서 허용해 주세요", Toast.LENGTH_LONG).show()
        }
        render()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_voice_settings)
        onSwitch = findViewById(R.id.switch_voice)
        stateText = findViewById(R.id.text_voice_state)
        practiceBox = findViewById(R.id.box_practice)
        practiceButton = findViewById(R.id.button_practice)
        practiceText = findViewById(R.id.text_practice)
        practiceBar = findViewById(R.id.bar_practice)
        checks = findViewById(R.id.list_checks)
        earphoneSwitch = findViewById(R.id.switch_earphone)
        earphoneText = findViewById(R.id.text_earphone)
        earphoneAdd = findViewById(R.id.button_earphone_add)
        orders = findViewById(R.id.list_orders)
        ordersEmpty = findViewById(R.id.text_orders_empty)
        levels[Sensitivity.LOW] = findViewById(R.id.button_level_low)
        levels[Sensitivity.NORMAL] = findViewById(R.id.button_level_normal)
        levels[Sensitivity.HIGH] = findViewById(R.id.button_level_high)

        findViewById<View>(R.id.button_back).setOnClickListener { finish() }
        onSwitch.setOnCheckedChangeListener { _, checked -> if (!rendering) toggle(checked) }
        findViewById<Button>(R.id.button_talk).setOnClickListener {
            allowed { startActivity(Intent(this, VoiceTalkActivity::class.java)) }
        }
        practiceButton.setOnClickListener { if (VoiceCenter.practising) stopPractice() else allowed { startPractice() } }
        earphoneSwitch.setOnCheckedChangeListener { _, checked ->
            if (!rendering) {
                VoicePrefs.setEarphone(this, checked)
                VoiceService.running?.settleSoon()
                render()
            }
        }
        earphoneAdd.setOnClickListener {
            EarphoneMic(this).unknown()?.let { VoicePrefs.addEarphone(this, it) }
            VoiceService.running?.settleSoon()
            render()
        }
        levels.forEach { (level, button) ->
            button.setOnClickListener {
                VoicePrefs.setSensitivity(this, level)
                VoiceService.running?.reload()
                render()
            }
        }
        VoiceCenter.listen(changed)
    }

    override fun onResume() {
        super.onResume()
        if (VoicePrefs.on(this) && VoiceService.running == null) VoiceService.wakeUp(this)
        render()
        loadOrders()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(ticker)
        if (VoiceCenter.practising) stopPractice()
    }

    override fun onDestroy() {
        VoiceCenter.unlisten(changed)
        super.onDestroy()
    }

    private fun toggle(on: Boolean) {
        if (!on) {
            VoicePrefs.setOn(this, false)
            VoiceService.running?.settleSoon()
            render()
            return
        }
        allowed {
            VoicePrefs.setOn(this, true)
            VoiceService.wakeUp(this)
            render()
        }
        render()
    }

    private fun allowed(next: () -> Unit) {
        val wanted = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) wanted.add(Manifest.permission.POST_NOTIFICATIONS)
        val missing = wanted.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (VoiceCenter.micAllowed(this)) {
            next()
            return
        }
        afterPermission = next
        permissions.launch(missing.toTypedArray())
    }

    private fun startPractice() {
        VoiceCenter.startPractice()
        VoiceService.practise(this)
        handler.removeCallbacks(ticker)
        handler.post(ticker)
        render()
    }

    private fun stopPractice() {
        VoiceCenter.stopPractice()
        VoiceService.running?.settleSoon()
        render()
    }

    private fun render() {
        rendering = true
        onSwitch.isChecked = VoicePrefs.on(this) && VoiceCenter.micAllowed(this)
        earphoneSwitch.isChecked = VoicePrefs.earphone(this)
        rendering = false
        val chosen = VoicePrefs.sensitivity(this)
        levels.forEach { (level, button) -> button.isSelected = level == chosen }
        val finder = EarphoneMic(this)
        val known = finder.connected()?.let { EarphoneMic.nameOf(it) }
        val unknown = if (known == null) finder.unknown() else null
        earphoneText.text = when {
            known != null -> "지금 연결됨: $known"
            unknown != null -> "‘$unknown’는 차인지 이어폰인지 몰라서 폰 마이크로 들어요"
            else -> "지금 연결된 이어폰이 없어요"
        }
        earphoneAdd.visibility = if (unknown != null) View.VISIBLE else View.GONE
        renderChecks()
        renderState()
        renderPractice()
    }

    private fun renderState() {
        val state = VoiceCenter.state
        stateText.text = when {
            !VoicePrefs.on(this) || !VoiceCenter.micAllowed(this) -> "꺼져 있어요"
            state.phase == Phase.OFF -> "켜는 중이에요"
            state.phase == Phase.RESTING -> "통화가 끝나면 다시 들어요"
            state.phase == Phase.HEARING || state.phase == Phase.ANSWERING -> "말씀하세요, 듣고 있어요"
            state.phase == Phase.THINKING -> "정리하고 있어요"
            state.silenced -> "다른 앱이 마이크를 쓰는 동안 쉬어요"
            state.mic == Mic.EARPHONE -> "듣고 있어요 · ${state.earphoneName ?: "이어폰"}"
            else -> "듣고 있어요 · 폰 마이크"
        }
    }

    private fun renderPractice() {
        val on = VoiceCenter.practising
        practiceBox.visibility = if (on) View.VISIBLE else View.GONE
        practiceButton.text = if (on) "연습 그만하기" else "불러 보기 연습"
        if (!on) return
        practiceBar.progress = (VoiceCenter.score * 100).toInt().coerceIn(0, 100)
        val count = VoiceCenter.heardCount
        val fresh = System.currentTimeMillis() - VoiceCenter.heardAt < 2_000
        practiceText.text = when {
            fresh -> "네, 들었어요! ($count 번째)"
            count > 0 -> "지금까지 ${count}번 알아들었어요. 또 불러 보세요"
            else -> "“헤이 어니스트”라고 불러 보세요"
        }
        practiceText.setTextColor(ContextCompat.getColor(this, if (fresh) R.color.widget_accent else R.color.collector_text))
    }

    private fun renderChecks() {
        checks.removeAllViews()
        row("마이크", "켤 때 한 번 물어봐요", VoiceCenter.micAllowed(this), true) { allowed { render() } }
        if (Build.VERSION.SDK_INT >= 33) {
            val notices = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            row("알림", "어떤 이슈로 등록됐는지 알림으로도 보여 드려요", notices, true) { openNoticeSettings() }
        }
        val free = (getSystemService(POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(packageName)
        row("배터리 제한 풀기", "안 풀면 폰이 몇 시간 뒤에 저절로 꺼 버릴 수 있어요", free, true) { openBattery() }
        row(
            "기본 어시스턴트로 정하기",
            "정해 두면 폰을 껐다 켜도 저절로 다시 듣고, 옆 버튼이나 이어폰을 길게 눌러도 바로 말할 수 있어요. 대신 그 자리에서 구글·빅스비는 빠져요",
            assistant(),
            false
        ) { openAssistant() }
    }

    private fun row(title: String, detail: String, done: Boolean, needed: Boolean, open: () -> Unit) {
        val view = LayoutInflater.from(this).inflate(R.layout.item_voice_check, checks, false)
        view.findViewById<TextView>(R.id.text_check_title).text = title
        view.findViewById<TextView>(R.id.text_check_detail).text = detail
        val state = view.findViewById<TextView>(R.id.text_check_state)
        state.text = if (done) "됨" else if (needed) "하기" else "고르기"
        val color = ContextCompat.getColor(this, if (done || !needed) R.color.widget_accent else R.color.widget_rose)
        state.setTextColor(color)
        view.findViewById<ImageView>(R.id.icon_check).apply {
            setImageResource(if (done) R.drawable.ic_check_circle else R.drawable.ic_circle)
            setColorFilter(if (done || needed) color else ContextCompat.getColor(this@VoiceSettingsActivity, R.color.widget_out))
        }
        view.setOnClickListener { open() }
        checks.addView(view)
    }

    private fun assistant(): Boolean {
        if (Build.VERSION.SDK_INT < 29) return false
        val roles = getSystemService(RoleManager::class.java) ?: return false
        return roles.isRoleAvailable(RoleManager.ROLE_ASSISTANT) && roles.isRoleHeld(RoleManager.ROLE_ASSISTANT)
    }

    private fun openAssistant() {
        if (!tryStart(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS))) tryStart(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
    }

    private fun openNoticeSettings() {
        tryStart(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
    }

    @SuppressLint("BatteryLife")
    private fun openBattery() {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", packageName, null))
        if (!tryStart(direct)) tryStart(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }

    private fun tryStart(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (e: Exception) {
        false
    }

    private fun loadOrders() {
        val app = applicationContext
        Thread {
            val rows = VoiceApi.recent(app)?.filter { it.made }?.take(5)
            val waiting = OrderStore.waiting(app).size
            runOnUiThread { showOrders(rows, waiting) }
        }.start()
    }

    private fun showOrders(rows: List<VoiceOrder>?, waiting: Int) {
        if (isDestroyed) return
        orders.removeAllViews()
        rows.orEmpty().forEach { order ->
            val view = LayoutInflater.from(this).inflate(R.layout.item_voice_order, orders, false)
            view.findViewById<TextView>(R.id.text_order_title).text = order.title
            view.findViewById<TextView>(R.id.text_order_detail).text = listOfNotNull(order.project, day(order.createdAt)).joinToString(" · ")
            view.setOnClickListener {
                tryStart(
                    Intent(this, MainActivity::class.java)
                        .putExtra(AppConfig.EXTRA_OPEN_URL, order.issueUrl)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                )
            }
            orders.addView(view)
        }
        ordersEmpty.text = when {
            AppConfig.widgetToken(this) == null -> "앱에서 로그인하면 여기에 보여 드려요"
            waiting > 0 -> "인터넷이 안 될 때 하신 말씀 ${waiting}개를 보내려고 기다리고 있어요"
            rows == null -> "지금은 불러오지 못했어요"
            rows.isEmpty() -> "아직 말로 시킨 것이 없어요"
            else -> ""
        }
        ordersEmpty.visibility = if (ordersEmpty.text.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun day(text: String?): String? = try {
        SimpleDateFormat("M월 d일 a h:mm", Locale.KOREA).format(SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).parse(text!!)!!)
    } catch (e: Exception) {
        null
    }
}
