package com.honestfamily.dashboard.voice

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import com.honestfamily.dashboard.AppConfig
import com.honestfamily.dashboard.MainActivity
import com.honestfamily.dashboard.R
import com.honestfamily.dashboard.ReminderScheduler
import com.honestfamily.dashboard.act.ActAccess
import com.honestfamily.dashboard.act.Clock
import com.honestfamily.dashboard.act.ClockWords
import com.honestfamily.dashboard.act.Clocks
import com.honestfamily.dashboard.act.NoticeUse
import com.honestfamily.dashboard.look.LookNotes
import com.honestfamily.dashboard.look.LookPermissions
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
    private lateinit var mustTitle: TextView
    private lateinit var checks: ViewGroup
    private lateinit var using: View
    private lateinit var moreButton: View
    private lateinit var moreIcon: View
    private lateinit var moreBox: View
    private lateinit var extra: ViewGroup
    private lateinit var acts: ViewGroup
    private lateinit var clocksTitle: View
    private lateinit var clocks: ViewGroup
    private lateinit var know: View
    private lateinit var earphoneSwitch: SwitchCompat
    private lateinit var earphoneText: TextView
    private lateinit var earphoneAdd: Button
    private lateinit var testButton: Button
    private lateinit var testText: TextView
    private lateinit var testWave: VoiceWave
    private lateinit var orders: ViewGroup
    private lateinit var ordersEmpty: TextView
    private val levels = LinkedHashMap<Sensitivity, Button>()
    private val handler = Handler(Looper.getMainLooper())
    private var rendering = false
    private var unsure: String? = null
    private var practised = false
    private var opened = false
    private var afterPermission: Wish? = null
    private var trying: String? = null
    private var askedAt = 0L
    private var toActs = false
    private val changed: () -> Unit = { runOnUiThread { renderState() } }

    private val ticker = object : Runnable {
        override fun run() {
            renderPractice()
            sayState()
            handler.postDelayed(this, if (VoiceCenter.practising) 80 else 1_000)
        }
    }

    private val battery = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        Battery.note(this)
        render()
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

    private val calling = registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        val shut = !allowed && !shouldShowRequestPermissionRationale(Manifest.permission.CALL_PHONE)
        if (shut && SystemClock.elapsedRealtime() - askedAt < AT_ONCE_MS && tryStart(LookPermissions.appInfo(this))) {
            Toast.makeText(this, "‘권한’ → ‘전화’에서 허용해 주세요", Toast.LENGTH_LONG).show()
        }
        LookNotes.check(this)
        render()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_voice_settings)
        afterPermission = savedInstanceState?.getString(KEY_WISH)?.let { Wish.valueOf(it) }
        trying = savedInstanceState?.getString(KEY_TRYING)
        onSwitch = findViewById(R.id.switch_voice)
        stateText = findViewById(R.id.text_voice_state)
        practiceBox = findViewById(R.id.box_practice)
        practiceButton = findViewById(R.id.button_practice)
        practiceText = findViewById(R.id.text_practice)
        practiceWave = findViewById(R.id.wave_practice)
        onButton = findViewById(R.id.button_on)
        actions = findViewById(R.id.box_actions)
        must = findViewById(R.id.box_must)
        mustTitle = findViewById(R.id.text_must)
        checks = findViewById(R.id.list_checks)
        using = findViewById(R.id.box_using)
        moreButton = findViewById(R.id.button_more)
        moreIcon = findViewById(R.id.icon_more)
        moreBox = findViewById(R.id.box_more)
        extra = findViewById(R.id.list_extra)
        acts = findViewById(R.id.list_acts)
        clocksTitle = findViewById(R.id.text_clocks)
        clocks = findViewById(R.id.list_clocks)
        know = findViewById(R.id.box_know)
        earphoneSwitch = findViewById(R.id.switch_earphone)
        earphoneText = findViewById(R.id.text_earphone)
        earphoneAdd = findViewById(R.id.button_earphone_add)
        testButton = findViewById(R.id.button_test)
        testText = findViewById(R.id.text_test)
        testWave = findViewById(R.id.wave_test)
        orders = findViewById(R.id.list_orders)
        ordersEmpty = findViewById(R.id.text_orders_empty)
        levels[Sensitivity.LOW] = findViewById(R.id.button_level_low)
        levels[Sensitivity.NORMAL] = findViewById(R.id.button_level_normal)
        levels[Sensitivity.HIGH] = findViewById(R.id.button_level_high)
        if (resources.configuration.fontScale >= BIG_TEXT) {
            stack(findViewById(R.id.button_talk), practiceButton)
            stack(*levels.values.toTypedArray())
        }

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
                VoiceService.running?.forgiveEarphone()
                render()
            }
        }
        earphoneAdd.setOnClickListener {
            unsure?.let { VoicePrefs.addEarphone(this, it) }
            VoiceService.running?.forgiveEarphone()
            render()
        }
        testButton.setOnClickListener { VoiceService.running?.testEarphone() }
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
        if (savedInstanceState == null) askedFor(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        askedFor(intent)
    }

    override fun onResume() {
        super.onResume()
        ReminderScheduler.sync(this)
        LookNotes.check(this)
        ActAccess.tried(this, trying)
        trying = null
        if (VoicePrefs.on(this) && VoiceService.running == null) VoiceService.wakeUp(this)
        render()
        showActs()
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
        outState.putString(KEY_TRYING, trying)
    }

    private fun toggle(on: Boolean) {
        if (!on) {
            VoicePrefs.setOn(this, false)
            ListenLog.add(this, "stop", "why" to "switch")
            VoiceService.running?.settleSoon()
            render()
            return
        }
        wish(Wish.LISTEN)
        render()
    }

    private fun askedFor(intent: Intent) {
        if (intent.getBooleanExtra(EXTRA_BATTERY, false) && !Battery.free(this)) openBattery()
        toActs = intent.getBooleanExtra(EXTRA_ACTS, false)
    }

    private fun showActs() {
        if (toActs) acts.post { acts.requestRectangleOnScreen(Rect(0, 0, acts.width, acts.height)) }
    }

    private fun grant(wish: Wish) {
        when (wish) {
            Wish.LISTEN -> {
                VoicePrefs.setOn(this, true)
                VoiceService.wakeUp(this)
                render()
                if (!Battery.free(this)) openBattery()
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
        val name = if (known == null) finder.unknown() else known.takeIf { !VoicePrefs.onlyMine(this, it) }
        unsure = name
        earphoneText.text = when {
            known != null && name != null -> "지금 연결됨: $known\n스피커일 수도 있어서 돈 이야기는 화면에만 보여 드려요"
            known != null -> "지금 연결됨: $known"
            name != null -> "‘$name’는 차인지 이어폰인지 몰라서 폰 마이크로 들어요"
            else -> "지금 연결된 이어폰이 없어요"
        }
        earphoneAdd.visibility = if (name != null) View.VISIBLE else View.GONE
        testButton.visibility = if (known != null) View.VISIBLE else View.GONE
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
        sayState()
        renderTest()
    }

    private fun sayState() {
        val on = VoicePrefs.on(this) && VoiceCenter.micAllowed(this)
        stateText.setTextColor(ContextCompat.getColor(this, if (on) R.color.voice_text_accent else R.color.voice_text_sub))
        val words = if (on) MicWords.of(VoiceCenter.state, SystemClock.elapsedRealtime()) else "꺼져 있어요"
        if (stateText.text.toString() != words) stateText.text = words
    }

    private fun renderTest() {
        val test = VoiceCenter.testing
        val running = test?.running == true
        testButton.isEnabled = !running
        testButton.setText(if (running) R.string.voice_test_running else R.string.voice_test)
        testWave.visibility = if (running) View.VISIBLE else View.GONE
        testWave.mode = when (test) {
            MicTest.SPEAK, MicTest.SPEAK_PHONE -> VoiceWave.Mode.HEARING
            MicTest.LINKING -> VoiceWave.Mode.THINKING
            else -> VoiceWave.Mode.STILL
        }
        testText.visibility = if (test == null) View.GONE else View.VISIBLE
        testText.text = when (test) {
            null -> ""
            MicTest.LINKING -> "버즈 마이크를 켜고 있어요"
            MicTest.SPEAK -> "지금 아무 말이나 해 주세요 (6초)"
            MicTest.SPEAK_PHONE -> "한 번 더 말해 주세요 (6초). 이번에는 폰 마이크예요"
            MicTest.GOOD -> "버즈 마이크가 잘 들려요"
            MicTest.WEAK -> "버즈는 이어졌는데 목소리가 거의 안 들어와요. 버즈 마이크가 고장 났을 수 있어요"
            MicTest.NO_LINK -> "버즈 마이크가 열리지 않았어요. 버즈를 케이스에 넣었다 꺼낸 뒤 다시 해 보세요"
            MicTest.NO_SOUND -> "버즈 마이크는 열렸는데 소리가 안 와요. 케이스에 넣었다 꺼내도 그러면 고장일 수 있어요"
            MicTest.NOTHING_SAID -> "말소리가 안 들렸어요. 다시 눌러서 말해 주세요"
        }
        testText.setTextColor(ContextCompat.getColor(this, if (test == MicTest.GOOD || running) R.color.voice_text_accent else R.color.collector_text))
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
        val free = Battery.free(this)
        val learned = VoiceProfile.learned(this)
        val notices = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (free) {
            row(checks, "배터리 제한 없음", "화면을 꺼 두어도 계속 듣고, 알림도 제시각에 울려요", null) { openBatteryList() }
        } else {
            row(checks, "배터리 제한 풀기", "안 풀면 폰이 몇 시간 뒤에 듣기를 끄고, 알림도 늦게 울려요", "풀기") { openBattery() }
        }
        if (learned) {
            row(checks, getString(R.string.voice_learned), getString(R.string.voice_learned_hint), null) { openLearn() }
        } else {
            row(checks, getString(R.string.voice_learn_title), "익혀 두면 말로도 허락할 수 있어요. 옆 사람이 “응” 해도 바뀌지 않아요", "익히기") { openLearn() }
        }
        val looks = LookPermissions.count(this)
        row(checks, getString(R.string.look_title), "문자·연락처·통화·사진을 찾아 대답해요. ${LookPermissions.ALL.size}개 가운데 ${looks}개 켜짐", if (looks == LookPermissions.ALL.size) null else "허용") {
            startActivity(LookPermissions.screen(this))
        }
        if (!notices) row(checks, "알림 켜기", "듣기가 꺼지거나 늦게 찾은 답이 있으면 알려 드려요", "켜기") { openNoticeSettings() }
        if (!mayLightUp()) row(checks, "꺼진 화면에 대답 띄우기", "화면이 꺼져 있을 때 불러도 화면에 보여 드려요", "켜기") { openLightUp() }
        val above = ActAccess.overlay(this)
        if (!above) overlayRow(checks)
        mustTitle.setText(if (free && learned && looks > 0 && notices && mayLightUp() && above) R.string.voice_checks_done else R.string.voice_checks_title)
        must.visibility = if (on) View.VISIBLE else View.GONE
        val chosen = Assistant.chosen(this)
        row(
            extra,
            if (chosen) "기본 어시스턴트로 정해 두었어요" else "기본 어시스턴트로 정하기",
            "· 폰이 듣기를 꺼도 스스로 다시 켜져요\n· 옆 버튼을 길게 누르면 빅스비·제미나이 대신 이\u00A0앱이 나와요\n· 안 정해도 부르면 대답해요",
            if (chosen) null else "바꾸기"
        ) { Assistant.choose(this) }
        renderActs()
    }

    private fun renderActs() {
        acts.removeAllViews()
        overlayRow(acts)
        val calls = ActAccess.calls(this)
        row(acts, getString(R.string.act_calls), "“엄마한테 전화해 줘”라고 하면 걸어 드려요", if (calls) null else "허용") {
            if (calls) tryStart(LookPermissions.appInfo(this)) else askCalls()
        }
        val titles = ActAccess.titles(this)
        val does = "“이 노래 뭐야”에 대답하고, 다음 곡으로 넘어갔는지도 확인해요"
        val unread = if (NoticeUse.mayRead(this)) "" else ". 알림 내용은 읽지 않아요"
        val detail = if (titles) does + unread else "켜면 $does. 알림 내용은 읽지 않아요. 안 켜도 돼요"
        row(acts, getString(R.string.act_titles), detail, if (titles) null else "켜기") {
            if (!titles) NoticeUse.forTitles(this)
            tryOpen(ActAccess.TITLES, ActAccess.titlesScreens(this))
        }
        if (ActAccess.stuck(this, ActAccess.TITLES)) guide(acts)
        renderClocks()
    }

    private fun overlayRow(into: ViewGroup) {
        val on = ActAccess.overlay(this)
        val detail = if (on) "“넷플릭스 열어 줘”라고 하면 바로 열어요" else "켜면 “넷플릭스 열어 줘”라고 할 때 바로 열어요. 다음 화면에서 ‘${getString(R.string.app_name)}’를 켜 주세요"
        row(into, getString(R.string.act_overlay), detail, if (on) null else "켜기") { tryOpen(ActAccess.OVERLAY, ActAccess.overlayScreens(this)) }
        if (ActAccess.stuck(this, ActAccess.OVERLAY)) guide(into)
    }

    private fun guide(into: ViewGroup) {
        val view = LayoutInflater.from(this).inflate(R.layout.item_look_guide, into, false)
        view.findViewById<TextView>(R.id.text_guide).setText(R.string.act_guide)
        view.findViewById<Button>(R.id.button_app_info).setOnClickListener { tryStart(LookPermissions.appInfo(this)) }
        into.addView(view)
    }

    private fun tryOpen(kind: String, screens: List<Intent>) {
        trying = kind
        screens.firstOrNull { tryStart(it) }
    }

    private fun askCalls() {
        askedAt = SystemClock.elapsedRealtime()
        calling.launch(Manifest.permission.CALL_PHONE)
    }

    private fun renderClocks() {
        clocks.removeAllViews()
        val set = Clocks.all(this).sortedBy { it.at }
        clocksTitle.visibility = if (set.isEmpty()) View.GONE else View.VISIBLE
        set.forEach { clock ->
            val time = listOf(ClockWords.time(clock.at), ClockWords.days(clock.days)).filter { it.isNotEmpty() }.joinToString(" · ")
            row(clocks, time, ClockWords.name(clock), "지우기") { askRemove(clock, time) }
        }
    }

    private fun askRemove(clock: Clock, time: String) {
        AlertDialog.Builder(this)
            .setMessage("$time ${ClockWords.name(clock)}${if (clock.timer) "를" else "을"} 지울까요?")
            .setPositiveButton("지우기") { _, _ ->
                Clocks.stop(this, clock.id, false)
                renderClocks()
            }
            .setNegativeButton("그대로 두기", null)
            .show()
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

    private fun openLearn() {
        startActivity(Intent(this, VoiceLearnActivity::class.java))
    }

    private fun openNoticeSettings() {
        tryStart(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
    }

    private fun openBattery() {
        VoicePrefs.setBatteryAsked(this)
        try {
            battery.launch(Battery.ask(this))
        } catch (e: Exception) {
            openBatteryList()
        }
    }

    private fun openBatteryList() {
        tryStart(Battery.list())
    }

    private fun mayLightUp(): Boolean =
        Build.VERSION.SDK_INT < 34 || getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

    private fun openLightUp() {
        tryStart(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.fromParts("package", packageName, null)))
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
            val rows = VoiceApi.orders(app)?.filter { it.made }?.take(5)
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
            waiting > 0 && OrderWorker.limited(this) > 0 -> "회사 AI의 잔액이나 이번 달 한도가 다 돼서 말씀 ${waiting}개가 기다리고 있어요. 풀리면 알려 드릴게요"
            waiting > 0 -> "아직 못 보낸 말씀 ${waiting}개를 보내려고 기다리고 있어요"
            rows == null -> "지금은 불러오지 못했어요"
            rows.isEmpty() -> "아직 말로 시킨 것이 없어요"
            else -> ""
        }
        ordersEmpty.visibility = if (ordersEmpty.text.isEmpty()) View.GONE else View.VISIBLE
        showActs()
        toActs = false
    }

    private fun day(text: String?): String? = try {
        SimpleDateFormat("M월 d일 a h:mm", Locale.KOREA).format(SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).parse(text!!)!!)
    } catch (e: Exception) {
        null
    }

    private enum class Wish { LISTEN, TALK, PRACTISE }

    private fun stack(vararg buttons: Button) {
        (buttons.first().parent as LinearLayout).orientation = LinearLayout.VERTICAL
        buttons.forEachIndexed { at, button ->
            button.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                if (at > 0) topMargin = (8 * resources.displayMetrics.density).toInt()
            }
        }
    }

    companion object {
        const val EXTRA_BATTERY = "battery"
        const val EXTRA_ACTS = "acts"
        private const val BIG_TEXT = 1.5f
        private const val KEY_WISH = "wish"
        private const val KEY_TRYING = "trying"
        private const val AT_ONCE_MS = 700L
        private const val PRACTICE_TIMES = 3
        private val NOTES = listOf(
            R.string.voice_know_change,
            R.string.voice_know_money,
            R.string.voice_know_after,
            R.string.voice_know_anyone,
            R.string.voice_know_private,
            R.string.voice_know_battery,
            R.string.voice_know_mark,
        )
    }
}
