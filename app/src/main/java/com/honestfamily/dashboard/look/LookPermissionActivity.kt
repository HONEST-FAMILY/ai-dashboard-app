package com.honestfamily.dashboard.look

import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import com.honestfamily.dashboard.R
import com.honestfamily.dashboard.voice.Assistant

class LookPermissionActivity : AppCompatActivity() {
    private lateinit var allButton: Button
    private lateinit var countText: TextView
    private lateinit var rows: ViewGroup
    private lateinit var extra: ViewGroup
    private var wanted = emptyList<String>()
    private var asking = emptyList<String>()
    private var askedAt = 0L
    private var fixing: String? = null
    private var pointed: String? = null

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answered() }

    private val files = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { done() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_look_permission)
        allButton = findViewById(R.id.button_look_all)
        countText = findViewById(R.id.text_look_count)
        rows = findViewById(R.id.list_look)
        extra = findViewById(R.id.list_look_extra)
        findViewById<View>(R.id.button_back).setOnClickListener { finish() }
        allButton.setOnClickListener {
            wanted = emptyList()
            ask(LookPermissions.ALL)
        }
        if (savedInstanceState == null) {
            askedFor(intent)
        } else {
            wanted = savedInstanceState.getStringArrayList(KEY_WANTED).orEmpty()
            asking = savedInstanceState.getStringArrayList(KEY_ASKING).orEmpty()
            fixing = savedInstanceState.getString(KEY_FIXING)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        askedFor(intent)
    }

    override fun onResume() {
        super.onResume()
        LookNotes.check(this)
        render()
        val kind = fixing ?: return
        fixing = null
        if (LookPermissions.granted(this, kind)) done() else ask(listOf(kind))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList(KEY_WANTED, ArrayList(wanted))
        outState.putStringArrayList(KEY_ASKING, ArrayList(asking))
        outState.putString(KEY_FIXING, fixing)
    }

    private fun askedFor(intent: Intent) {
        val kinds = intent.getStringArrayListExtra(LookPermissions.EXTRA_KINDS).orEmpty().filter { it in LookPermissions.ALL }.distinct()
        wanted = if (kinds.size < LookPermissions.ALL.size) kinds else emptyList()
        if (wanted.isNotEmpty()) ask(wanted)
    }

    private fun ask(kinds: List<String>) {
        asking = kinds.filter { !LookPermissions.whole(this, it) }
        val names = asking.flatMap { LookPermissions.wanted(it) }.distinct()
        if (names.isEmpty()) {
            askFiles()
            return
        }
        askedAt = SystemClock.elapsedRealtime()
        permissions.launch(names.toTypedArray())
    }

    private fun answered() {
        val atOnce = SystemClock.elapsedRealtime() - askedAt < AT_ONCE_MS
        val asked = asking.filter { LookPermissions.wanted(it).isNotEmpty() }
        val before = asked.filter { LookPermissions.stuck(this, it) != null }
        asked.forEach { kind ->
            LookPermissions.answered(this, kind, LookPermissions.wanted(kind).any { shouldShowRequestPermissionRationale(it) }, atOnce)
        }
        LookNotes.check(this)
        val stuck = asked.firstOrNull { LookPermissions.stuck(this, it) != null }
        pointed = stuck
        if (stuck != null && stuck in before) Toast.makeText(this, "아직 막혀 있어요. ‘앱 정보 열기’를 눌러 풀어 주세요", Toast.LENGTH_LONG).show()
        askFiles()
    }

    private fun askFiles() {
        val open = "files" in asking && !LookPermissions.granted(this, "files")
        asking = emptyList()
        if (open) openFiles() else done()
    }

    private fun done() {
        LookNotes.check(this)
        render()
        if (wanted.isEmpty() || wanted.any { !LookPermissions.granted(this, it) }) return
        Toast.makeText(this, "허용했어요. 다시 물어보시면 찾아 드려요", Toast.LENGTH_LONG).show()
        setResult(RESULT_OK)
        finish()
    }

    private fun render() {
        rows.removeAllViews()
        LookPermissions.ALL.forEach { row(it) }
        val on = LookPermissions.count(this)
        countText.text = if (on == LookPermissions.ALL.size) "모두 켜져 있어요" else "${LookPermissions.ALL.size}개 가운데 ${on}개 켜짐"
        allButton.visibility = if (LookPermissions.ALL.all { LookPermissions.whole(this, it) }) View.GONE else View.VISIBLE
        extra.removeAllViews()
        val chosen = Assistant.chosen(this)
        row(
            extra,
            "인증번호와 채팅+까지 빠짐없이 읽기",
            if (chosen) "기본 비서 앱을 어니스트로 정해 두었어요" else "기본 비서 앱을 어니스트로 바꾸면 돼요\n그러면 옆 버튼을 길게 누를 때 이\u00A0앱이 나와요",
            if (chosen) null else "바꾸기",
        ) { Assistant.choose(this) }
    }

    private fun row(kind: String) {
        val on = LookPermissions.granted(this, kind)
        val some = kind == "photos" && LookPermissions.partly(this)
        val stuck = LookPermissions.stuck(this, kind)
        val (title, reason) = WORDS.getValue(kind)
        val detail = when {
            some -> "지금은 고르신 사진만 봐요\n모두 허용하면 방금 찍은 사진도 찾아요"
            stuck == LookPermissions.Stuck.RESTRICTED -> "폰이 막아 뒀어요. 한 번만 풀면 돼요"
            stuck == LookPermissions.Stuck.FIXED -> "이제 폰이 묻지 않아요. 직접 켜 주세요"
            kind == "files" && !on -> "$reason\n다음 화면에서 ‘모든 파일 관리’를 켜 주세요"
            else -> reason
        }
        row(rows, if (some) "$title (고른 것만)" else title, detail, if (some) "모두 허용" else if (on) null else "허용") {
            if (on && !some) open(LookPermissions.appInfo(this)) else ask(listOf(kind))
        }
        if (stuck != null) guide(kind, stuck)
    }

    private fun row(into: ViewGroup, title: String, detail: String, action: String?, press: () -> Unit) {
        val view = LayoutInflater.from(this).inflate(R.layout.item_voice_check, into, false) as LinearLayout
        view.findViewById<TextView>(R.id.text_check_title).text = title
        view.findViewById<TextView>(R.id.text_check_detail).text = detail
        val pill = view.findViewById<TextView>(R.id.text_check_state)
        pill.text = action
        pill.visibility = if (action == null) View.GONE else View.VISIBLE
        view.findViewById<View>(R.id.icon_check).visibility = if (action == null) View.VISIBLE else View.GONE
        ViewCompat.setStateDescription(view, if (action == null) "켜짐" else "꺼짐")
        if (action != null && resources.configuration.fontScale >= BIG_TEXT) stack(view, pill)
        view.setOnClickListener { press() }
        into.addView(view)
    }

    private fun guide(kind: String, stuck: LookPermissions.Stuck) {
        val view = LayoutInflater.from(this).inflate(R.layout.item_look_guide, rows, false)
        view.findViewById<TextView>(R.id.text_guide).text = when (stuck) {
            LookPermissions.Stuck.RESTRICTED -> "1. 아래 ‘앱 정보 열기’를 눌러요\n2. 오른쪽 위 점 세 개 → ‘제한된 설정 허용’을 눌러요\n3. 여기로 돌아와서 ‘허용’을 눌러요"
            LookPermissions.Stuck.FIXED -> "1. 아래 ‘앱 정보 열기’를 눌러요\n2. ‘권한’ → ${NAMES.getValue(kind)} 눌러요\n3. ‘허용’을 고르고 여기로 돌아와요"
        }
        view.findViewById<Button>(R.id.button_app_info).setOnClickListener {
            fixing = kind
            open(LookPermissions.appInfo(this))
        }
        rows.addView(view)
        if (pointed == kind) {
            pointed = null
            view.post { view.requestRectangleOnScreen(Rect(0, 0, view.width, view.height)) }
        }
    }

    private fun stack(view: LinearLayout, pill: View) {
        view.orientation = LinearLayout.VERTICAL
        view.gravity = Gravity.START
        (view.findViewById<View>(R.id.text_check_title).parent as View).layoutParams =
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        pill.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (48 * resources.displayMetrics.density).toInt()).apply {
            topMargin = (10 * resources.displayMetrics.density).toInt()
        }
    }

    private fun openFiles() {
        val mine = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.fromParts("package", packageName, null))
        for (screen in listOf(mine, Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION), LookPermissions.appInfo(this))) {
            try {
                files.launch(screen)
                return
            } catch (e: Exception) {
                continue
            }
        }
    }

    private fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "폰 설정을 열지 못했어요. 설정 → 애플리케이션에서 이 앱을 찾아 주세요", Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        private const val KEY_WANTED = "wanted"
        private const val KEY_ASKING = "asking"
        private const val KEY_FIXING = "fixing"
        private const val BIG_TEXT = 1.5f
        private const val AT_ONCE_MS = 700L
        private val WORDS = mapOf(
            "contacts" to ("연락처" to "이름만 말해도 누구인지 알아들어요"),
            "messages" to ("문자" to "온 문자를 읽고, 지난 문자도 찾아요"),
            "calls" to ("통화 기록" to "누구와 언제 통화했는지 알려 드려요"),
            "recordings" to ("통화 녹음" to "통화 녹음을 찾아 이슈에 붙여요"),
            "photos" to ("사진" to "방금 찍은 사진과 캡처를 찾아요"),
            "files" to ("받은 파일" to "카톡·인터넷에서 받은 파일을 찾아요"),
        )
        private val NAMES = mapOf(
            "contacts" to "‘연락처’를",
            "messages" to "‘SMS’를",
            "calls" to "‘통화 기록’을",
            "recordings" to "‘음악 및 오디오’를",
            "photos" to "‘사진 및 동영상’을",
            "files" to "‘파일’을",
        )
    }
}
