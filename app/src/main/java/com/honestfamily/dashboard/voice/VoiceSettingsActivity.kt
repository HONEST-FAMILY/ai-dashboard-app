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
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import com.honestfamily.dashboard.AppConfig
import com.honestfamily.dashboard.MainActivity
import com.honestfamily.dashboard.R
import java.text.SimpleDateFormat
import java.util.Locale

class VoiceSettingsActivity : AppCompatActivity() {
    private lateinit var onSwitch: SwitchCompat
    private lateinit var stateText: TextView
    private lateinit var onButton: Button
    private lateinit var actions: View
    private lateinit var practiceBox: View
    private lateinit var practiceButton: Button
    private lateinit var practiceText: TextView
    private lateinit var practiceWave: VoiceWave
    private lateinit var must: View
    private lateinit var checks: ViewGroup
    private lateinit var using: View
    private lateinit var moreButton: View
    private lateinit var moreIcon: View
    private lateinit var moreBox: View
    private lateinit var extra: ViewGroup
    private lateinit var know: View
    private lateinit var earphoneSwitch: SwitchCompat
    private lateinit var earphoneText: TextView
    private lateinit var earphoneAdd: Button
    private lateinit var orders: ViewGroup
    private lateinit var ordersEmpty: TextView
    private val levels = LinkedHashMap<Sensitivity, Button>()
    private val handler = Handler(Looper.getMainLooper())
    private var rendering = false
    private var practised = false
    private var opened = false
    private var afterPermission: Wish? = null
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
            next?.let { grant(it) }
        } else {
            Toast.makeText(this, "마이크를 허용해야 들을 수 있어요. ‘앱 정보’ → 권한 → 마이크에서 허용해 주세요", Toast.LENGTH_LONG).show()
        }
        render()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_voice_settings)
        afterPermission = savedInstanceState?.getString(KEY_WISH)?.let { Wish.valueOf(it) }
        onSwitch = findViewById(R.id.switch_voice)
        stateText = findViewById(R.id.text_voice_state)
        practiceBox = findViewById(R.id.box_practice)
        practiceButton = findViewById(R.id.button_practice)
        practiceText = findViewById(R.id.text_practice)
        practiceWave = findViewById(R.id.wave_practice)
        onButton = findViewById(R.id.button_on)
        actions = findViewById(R.id.box_actions)
        must = findViewById(R.id.box_must)
        checks = findViewById(R.id.list_checks)
        using = findViewById(R.id.box_using)
        moreButton = findViewById(R.id.button_more)
        moreIcon = findViewById(R.id.icon_more)
        moreBox = findViewById(R.id.box_more)
        extra = findViewById(R.id.list_extra)
        know = findViewById(R.id.box_know)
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
        onButton.setOnClickListener { toggle(true) }
        moreButton.setOnClickListener {
            opened = !opened
            renderState()
        }
        findViewById<Button>(R.id.button_talk).setOnClickListener { wish(Wish.TALK) }
        practiceButton.setOnClickListener { if (VoiceCenter.practising) stopPractice() else wish(Wish.PRACTISE) }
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
        val notes = findViewById<ViewGroup>(R.id.list_know)
        NOTES.forEach { note ->
            val view = LayoutInflater.from(this).inflate(R.layout.item_voice_note, notes, false)
            view.findViewById<TextView>(R.id.text_note).setText(note)
            notes.addView(view)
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

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_WISH, afterPermission?.name)
    }

    private fun toggle(on: Boolean) {
        if (!on) {
            VoicePrefs.setOn(this, false)
            VoiceService.running?.settleSoon()
            render()
            return
        }
        wish(Wish.LISTEN)
        render()
    }

    private fun grant(wish: Wish) {
        when (wish) {
            Wish.LISTEN -> {
                VoicePrefs.setOn(this, true)
                VoiceService.wakeUp(this)
                render()
            }
            Wish.TALK -> startActivity(Intent(this, VoiceTalkActivity::class.java))
            Wish.PRACTISE -> startPractice()
        }
    }

    private fun wish(wish: Wish) {
        val wanted = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) wanted.add(Manifest.permission.POST_NOTIFICATIONS)
        val missing = wanted.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (VoiceCenter.micAllowed(this)) {
            grant(wish)
            return
        }
        afterPermission = wish
        permissions.launch(missing.toTypedArray())
    }

    private fun startPractice() {
        practised = false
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
        val on = VoicePrefs.on(this) && VoiceCenter.micAllowed(this)
        onSwitch.visibility = if (on) View.VISIBLE else View.GONE
        onButton.visibility = if (on) View.GONE else View.VISIBLE
        actions.visibility = if (on) View.VISIBLE else View.GONE
        using.visibility = if (on) View.VISIBLE else View.GONE
        moreBox.visibility = if (on && opened) View.VISIBLE else View.GONE
        moreIcon.rotation = if (opened) 180f else 0f
        ViewCompat.setStateDescription(moreButton, if (opened) "펼쳐짐" else "접힘")
        know.visibility = if (!on || opened) View.VISIBLE else View.GONE
        stateText.setTextColor(ContextCompat.getColor(this, if (on) R.color.voice_text_accent else R.color.voice_text_sub))
        stateText.text = when {
            !on -> "꺼져 있어요"
            state.phase == Phase.OFF -> "켜는 중이에요"
            state.phase == Phase.RESTING -> "통화가 끝나면 다시 들어요"
            state.phase == Phase.HEARING || state.phase == Phase.ANSWERING -> "말씀하세요, 듣고 있어요"
            state.phase == Phase.THINKING -> "정리하고 있어요"
            state.silenced -> "다른 앱이 마이크를 쓰는 동안 쉬어요"
            state.mic == Mic.EARPHONE -> "부르길 기다리고 있어요 · ${state.earphoneName ?: "이어폰"}"
            else -> "부르길 기다리고 있어요 · 폰 마이크"
        }
    }

    private fun renderPractice() {
        val count = VoiceCenter.heardCount
        if (VoiceCenter.practising && count >= PRACTICE_TIMES) {
            practised = true
            stopPractice()
            return
        }
        val on = VoiceCenter.practising
        practiceBox.visibility = if (on || (practised && VoicePrefs.on(this))) View.VISIBLE else View.GONE
        practiceButton.text = if (on) "연습 그만하기" else getString(R.string.voice_practice)
        practiceWave.visibility = if (on) View.VISIBLE else View.GONE
        practiceWave.mode = if (on) VoiceWave.Mode.HEARING else VoiceWave.Mode.STILL
        val fresh = System.currentTimeMillis() - VoiceCenter.heardAt < 2_000
        practiceText.text = when {
            !on -> "세 번 다 알아들었어요. 이제 부르면 대답해요"
            fresh -> "네, 들었어요! ($count/$PRACTICE_TIMES)"
            count > 0 -> "한 번 더 불러 보세요 ($count/$PRACTICE_TIMES)"
            else -> "“헤이 어니스트”라고 불러 보세요"
        }
        practiceText.setTextColor(ContextCompat.getColor(this, if (fresh || !on) R.color.voice_text_accent else R.color.collector_text))
    }

    private fun renderChecks() {
        checks.removeAllViews()
        extra.removeAllViews()
        val on = VoicePrefs.on(this) && VoiceCenter.micAllowed(this)
        val free = (getSystemService(POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(packageName)
        if (!free) row(checks, "배터리 제한 풀기", "안 풀면 몇 시간 뒤에 듣기가 꺼질 수 있어요", "풀기") { openBattery() }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            row(checks, "알림 켜기", "듣기가 꺼지거나 이슈가 등록되면 알려 드려요", "켜기") { openNoticeSettings() }
        }
        must.visibility = if (on && checks.childCount > 0) View.VISIBLE else View.GONE
        val chosen = assistant()
        row(
            extra,
            if (chosen) "‘AI 대시보드’로 정해 두었어요" else "‘AI 대시보드’로 정하기",
            "· 폰을 껐다 켜도 계속 들어요\n· 옆 버튼을 길게 눌러 말해요\n· 대신 구글·빅스비는 안 나와요",
            if (chosen) null else "바꾸기"
        ) { openAssistant() }
    }

    private fun row(into: ViewGroup, title: String, detail: String, action: String?, open: () -> Unit) {
        val view = LayoutInflater.from(this).inflate(R.layout.item_voice_check, into, false)
        view.findViewById<TextView>(R.id.text_check_title).text = title
        view.findViewById<TextView>(R.id.text_check_detail).text = detail
        view.findViewById<TextView>(R.id.text_check_state).apply {
            text = action
            visibility = if (action == null) View.GONE else View.VISIBLE
        }
        view.findViewById<View>(R.id.icon_check).visibility = if (action == null) View.VISIBLE else View.GONE
        view.setOnClickListener { open() }
        into.addView(view)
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

    private enum class Wish { LISTEN, TALK, PRACTISE }

    companion object {
        private const val KEY_WISH = "wish"
        private const val PRACTICE_TIMES = 3
        private val NOTES = listOf(
            R.string.voice_know_after,
            R.string.voice_know_anyone,
            R.string.voice_know_private,
            R.string.voice_know_battery,
            R.string.voice_know_mark,
        )
    }
}
