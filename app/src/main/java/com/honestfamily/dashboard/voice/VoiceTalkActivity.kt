package com.honestfamily.dashboard.voice

import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.os.PowerManager
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.addCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import com.honestfamily.dashboard.AppConfig
import com.honestfamily.dashboard.MainActivity
import com.honestfamily.dashboard.R

class VoiceTalkActivity : AppCompatActivity() {
    private lateinit var heard: TextView
    private lateinit var title: TextView
    private lateinit var detail: TextView
    private lateinit var withdrawButton: Button
    private lateinit var wave: VoiceWave
    private lateinit var moreWave: VoiceWave
    private lateinit var more: View
    private lateinit var moreText: TextView
    private lateinit var madeMark: View
    private lateinit var madeText: TextView
    private lateinit var scroll: ScrollView
    private lateinit var draftBox: View
    private lateinit var draftText: TextView
    private lateinit var rows: LinearLayout
    private lateinit var changes: LinearLayout
    private lateinit var rest: TextView
    private lateinit var buttons: LinearLayout
    private lateinit var firstButton: Button
    private lateinit var secondButton: Button
    private lateinit var learnButton: Button
    private lateinit var needBox: View
    private lateinit var needButtons: List<Button>
    private val handler = Handler(Looper.getMainLooper())
    private var talked = false
    private var asked = false
    private var touched = false
    private var keptId = 0L
    private var kept: VoiceTurn? = null
    private var trouble: String? = null
    private var limit: Limit? = null
    private var working = false
    private var leaving = false
    private var drawn: Any? = null
    private val changed: () -> Unit = { runOnUiThread { render() } }
    private val unlockLook = Runnable { if (locked()) watchLock() else render() }

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!VoiceCenter.talking && shown()?.covered == true) finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        overLock(intent)
        setContentView(R.layout.activity_voice_talk)
        heard = findViewById(R.id.text_voice_heard)
        title = findViewById(R.id.text_voice_title)
        detail = findViewById(R.id.text_voice_detail)
        withdrawButton = findViewById(R.id.button_voice_withdraw)
        wave = findViewById(R.id.voice_wave)
        moreWave = findViewById(R.id.voice_wave_more)
        more = findViewById(R.id.voice_more)
        moreText = findViewById(R.id.text_voice_more)
        madeMark = findViewById(R.id.voice_made)
        madeText = findViewById(R.id.text_voice_made)
        scroll = findViewById(R.id.voice_scroll)
        draftBox = findViewById(R.id.voice_draft)
        draftText = findViewById(R.id.text_voice_draft)
        rows = findViewById(R.id.list_voice_rows)
        changes = findViewById(R.id.list_voice_changes)
        rest = findViewById(R.id.text_voice_rest)
        buttons = findViewById(R.id.voice_buttons)
        firstButton = findViewById(R.id.button_voice_first)
        secondButton = findViewById(R.id.button_voice_second)
        learnButton = findViewById(R.id.button_voice_learn)
        needBox = findViewById(R.id.voice_needs)
        needButtons = listOf(R.id.button_voice_need_first, R.id.button_voice_need_second, R.id.button_voice_need_third).map { findViewById(it) }
        findViewById<View>(R.id.voice_outside).setOnClickListener { if (!waitingForAnswer()) finish() }
        findViewById<View>(R.id.button_voice_close).setOnClickListener { close() }
        learnButton.setOnClickListener { unlocked { learn() } }
        onBackPressedDispatcher.addCallback(this) { close() }
        findViewById<View>(R.id.voice_card).setOnClickListener { }
        findViewById<View>(R.id.button_voice_copy).setOnClickListener { copyDraft() }
        listOf(title, detail, draftText).forEach { it.revealOnFocusHint = false }
        if (resources.configuration.fontScale >= BIG_TEXT) stack()
        madeText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, MADE_SIZE * minOf(resources.configuration.fontScale, MADE_MOST))
        asked = savedInstanceState != null || intent.getBooleanExtra(EXTRA_WATCH_ONLY, false)
        openKept(savedInstanceState?.getLong(EXTRA_TURN) ?: intent.getLongExtra(EXTRA_TURN, 0))
        VoiceCenter.listen(changed)
        ContextCompat.registerReceiver(this, screen, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onResume() {
        super.onResume()
        VoiceCenter.cardOpen = true
        VoiceNotices(this).hideTalking()
        if (!asked) {
            asked = true
            if (!VoiceCenter.micAllowed(this)) {
                startActivity(Intent(this, VoiceSettingsActivity::class.java))
                finish()
                return
            }
            val by = if (intent.action == null) VoiceService.BUTTON else VoiceService.ASSIST
            if (!VoiceCenter.talking) {
                VoiceCenter.change { it.copy(turn = null, clip = null, note = null, limit = null) }
                VoiceService.talk(this, by)
            }
        }
        render()
    }

    override fun onPause() {
        VoiceCenter.cardOpen = false
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        overLock(intent)
        touched = false
        trouble = null
        limit = null
        stay()
        val id = intent.getLongExtra(EXTRA_TURN, 0)
        openKept(id)
        if (id == 0L && !intent.getBooleanExtra(EXTRA_WATCH_ONLY, false)) asked = false
        render()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(EXTRA_TURN, keptId)
    }

    override fun onDestroy() {
        VoiceCenter.unlisten(changed)
        unregisterReceiver(screen)
        title.removeCallbacks(unlockLook)
        stay()
        super.onDestroy()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            touched = true
            stay()
            if (secret()) closeIn(SECRET_MS)
        }
        return super.dispatchTouchEvent(event)
    }

    private fun closeIn(ms: Long) {
        if (leaving) return
        leaving = true
        handler.postDelayed({ finish() }, ms)
    }

    private fun stay() {
        leaving = false
        handler.removeCallbacksAndMessages(null)
    }

    private fun watchLock() {
        title.removeCallbacks(unlockLook)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) title.postDelayed(unlockLook, UNLOCK_LOOK_MS)
    }

    private fun shown(): VoiceTurn? = if (keptId == 0L) VoiceCenter.state.turn else kept

    private fun secret(): Boolean = !VoiceCenter.talking && shown()?.private == true

    private fun overLock(intent: Intent) {
        val watching = intent.getBooleanExtra(EXTRA_WATCH_ONLY, false)
        val light = if (watching) intent.getBooleanExtra(EXTRA_LIGHT, false) else VoiceService.running == null
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(light)
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
            if (light) window.addFlags(WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
    }

    private fun openKept(id: Long) {
        keptId = id
        kept = if (id == 0L) null else VoiceCenter.turn(id)
        if (id == 0L || kept?.question == null && kept != null) return
        val app = applicationContext
        Thread {
            val turn = VoiceApi.turn(app, id)
            runOnUiThread {
                if (keptId != id) return@runOnUiThread
                kept = turn ?: kept
                if (turn != null) VoiceCenter.remember(turn) else if (kept == null) trouble = "지금은 불러오지 못했어요"
                render()
            }
        }.start()
    }

    private fun render() {
        val state = VoiceCenter.state
        if (state.gone && keptId == 0L && (talked || intent.getBooleanExtra(EXTRA_WATCH_ONLY, false))) {
            finish()
            return
        }
        if (keptId != 0L && !VoiceCenter.talking) {
            still()
            show(kept)
            if (kept?.private == true) closeIn(SECRET_MS)
            return
        }
        keptId = 0
        if (VoiceCenter.talking || state.note != null) {
            trouble = state.note
            limit = state.limit
        }
        if (VoiceCenter.talking) {
            talked = true
            stay()
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        val turn = state.turn
        val listening = state.phase == Phase.HEARING
        val thinking = state.phase == Phase.THINKING
        wave.mode = when {
            listening -> VoiceWave.Mode.HEARING
            thinking -> VoiceWave.Mode.THINKING
            state.speaking -> VoiceWave.Mode.SPEAKING
            else -> VoiceWave.Mode.STILL
        }
        if (turn != null) {
            show(turn)
            val unanswered = state.clip == VoiceTalk.KEPT && !listening && turn.question != null && !(turn.covered && locked())
            more.visibility = if (listening || unanswered) View.VISIBLE else View.GONE
            moreWave.visibility = if (listening && madeMark.visibility == View.VISIBLE) View.VISIBLE else View.GONE
            moreWave.mode = if (listening) VoiceWave.Mode.HEARING else VoiceWave.Mode.STILL
            moreText.setText(
                when {
                    unanswered -> R.string.voice_more_kept
                    state.asking -> if (VoiceProfile.learned(this)) R.string.voice_more_reply else R.string.voice_more_press
                    turn.order?.made == true && !turn.order.cancelled -> R.string.voice_more
                    else -> R.string.voice_more_turn
                }
            )
        } else {
            clear()
            when {
                state.note != null -> say(state.note, if (state.clip == VoiceTalk.SAVED) "하신 말씀은 저장해 뒀어요. 다시 되면 알림으로 알려 드릴게요" else "")
                thinking -> say("알아보고 있어요", "")
                listening -> say("듣고 있어요", "물어보거나 시켜 주세요")
                state.clip == VoiceTalk.DONE -> say(getString(R.string.voice_did), state.did.orEmpty())
                state.clip == VoiceTalk.AGAIN -> say("잘 못 들었어요", "다시 말씀해 주세요")
                state.clip == VoiceTalk.LOOKING -> say("찾아보고 알려 드릴게요", "다 되면 알림으로 보여 드려요")
                state.clip == VoiceTalk.SAVED_OFFLINE -> say("인터넷이 안 돼서 저장해 뒀어요", "연결되면 바로 할게요")
                state.clip == VoiceTalk.SAVED -> say("지금은 못 했어요", "저장해 두고 다시 해 볼게요")
                state.clip == VoiceTalk.NOTHING -> say("네, 그럼 들어가 볼게요", "")
                else -> say(getString(R.string.voice_ready), "")
            }
            need(Need.left(this, listOfNotNull(limit?.kind)))
        }
        if (!talked || VoiceCenter.talking) return
        when {
            turn?.covered == true && !lit() -> finish()
            !touched -> closeIn(if (needBox.visibility == View.VISIBLE) maxOf(stayMs(turn), CLOSE_QUESTION_MS) else stayMs(turn))
            turn?.private == true -> closeIn(SECRET_MS)
        }
    }

    private fun stayMs(turn: VoiceTurn?): Long = when {
        turn == null -> if (VoiceCenter.state.note != null) CLOSE_NOTE_MS else CLOSE_MS
        turn.question != null || (turn.covered && locked()) -> CLOSE_QUESTION_MS
        else -> CLOSE_ANSWER_MS + turn.letters * READ_LETTER_MS + turn.items.size * READ_ROW_MS
    }

    private fun still() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        more.visibility = View.GONE
        wave.mode = VoiceWave.Mode.STILL
    }

    private fun clear() {
        drawn = null
        listOf(title, detail).forEach { it.setTextIsSelectable(false) }
        heard.visibility = View.GONE
        draftBox.visibility = View.GONE
        rows.visibility = View.GONE
        changes.visibility = View.GONE
        rest.visibility = View.GONE
        buttons.visibility = View.GONE
        learnButton.visibility = View.GONE
        needBox.visibility = View.GONE
        withdrawButton.visibility = View.GONE
        madeMark.visibility = View.GONE
        wave.visibility = View.VISIBLE
        title.gravity = Gravity.CENTER
        title.textSize = 22f
        dress(false)
    }

    private fun dress(whole: Boolean) {
        detail.gravity = title.gravity
        detail.textSize = if (whole) 17f else 16f
        detail.setTextColor(ContextCompat.getColor(this, if (whole) R.color.collector_text else R.color.voice_text_sub))
    }

    private fun show(turn: VoiceTurn?) {
        if (turn == null) {
            clear()
            say(trouble ?: "불러오고 있어요", "")
            return
        }
        val locked = locked()
        val hidden = turn.covered && locked
        val needs = if (hidden) emptyList() else Need.left(this, turn.needs + listOfNotNull(limit?.kind))
        if (locked) watchLock()
        listOf(title, detail, draftText).forEach { it.setTextIsSelectable(!locked) }
        val now = listOf(turn, hidden, trouble, waiting(), VoiceProfile.learned(this), needs)
        if (now == drawn) return
        val fresh = (drawn as? List<*>)?.firstOrNull() != turn
        drawn = now
        if (fresh && !touched) stay()
        val order = turn.order.takeIf { turn.question == null }
        val change = turn.change
        val made = order?.made == true && !order.cancelled && order.status != "need_project"
        val done = (turn.kind == "changed" || turn.kind == "added") && !turn.aside
        val body = turn.body.takeIf { !hidden && trouble == null && turn.order == null && turn.question == null }
        madeMark.visibility = if (!hidden && (made || done)) View.VISIBLE else View.GONE
        madeText.setText(if (made) R.string.voice_made else R.string.voice_done)
        wave.visibility = if (madeMark.visibility == View.VISIBLE) View.INVISIBLE else View.VISIBLE
        val words = when {
            hidden -> getString(if (turn.private) R.string.voice_private else R.string.voice_locked)
            order != null && order.cancelled -> if (order.title == null) "취소할 것이 없어요" else "취소했어요"
            order != null && order.status == "need_project" -> "어느 프로젝트인지 말씀해 주세요"
            made -> order.title.orEmpty()
            turn.failed -> "지금은 못 했어요"
            turn.kind == "change" && turn.question?.ask != null -> listOfNotNull(turn.lead, turn.question?.ask).joinToString(" ")
            body != null -> turn.head.orEmpty()
            else -> turn.words ?: turn.note ?: SHORT[turn.kind] ?: SHORT_CLIPS[turn.clip] ?: turn.question?.ask ?: done(turn)
        }
        val under = when {
            body != null -> body
            trouble != null -> trouble.orEmpty()
            hidden -> if (turn.private) getString(R.string.voice_locked) else ""
            order != null && order.cancelled -> order.title.orEmpty()
            made -> turn.told ?: listOfNotNull(order.project, order.begins(System.currentTimeMillis())).joinToString("\n")
            order != null -> (turn.told ?: order.title).orEmpty()
            turn.failed -> "잠시 뒤에 다시 말씀해 주세요"
            turn.kind == "unsure" -> turn.question?.ask.orEmpty()
            turn.order?.refused == true && turn.order.say != null -> turn.order.say
            turn.order?.made == true -> listOfNotNull(getString(if (turn.order.cancelled) R.string.voice_withdrawn else R.string.voice_made), turn.order.title).joinToString(" · ")
            else -> ""
        }
        val asked = if (hidden || order != null) null else turn.heard
        heard.text = asked?.let { "“$it”" }
        heard.visibility = if (asked == null) View.GONE else View.VISIBLE
        val draft = turn.draft.takeIf { !hidden }
        draftText.text = draft
        draftBox.visibility = if (draft == null) View.GONE else View.VISIBLE
        val long = !hidden && order == null && (words.length > SHORT_WORDS || body != null || turn.items.isNotEmpty() || turn.question != null || draft != null)
        title.gravity = if (long) Gravity.START else Gravity.CENTER
        heard.gravity = title.gravity
        title.textSize = if (long) 19f else 22f
        dress(body != null)
        say(words, under)
        draw(turn.takeIf { !hidden })
        act(turn, hidden)
        need(needs)
        if (fresh) scroll.scrollTo(0, 0)
    }

    private fun done(turn: VoiceTurn): String {
        val doing = turn.doing ?: return ""
        return getString(if (doing.unlocked && locked()) R.string.voice_do_later else R.string.voice_did)
    }

    private fun draw(turn: VoiceTurn?) {
        val change = turn?.change?.takeIf { it.asked || turn.kind == "changed" }
        rows.removeAllViews()
        changes.removeAllViews()
        turn?.items.orEmpty().forEach { item -> rows.addView(itemRow(item)) }
        change?.rows.orEmpty().forEach { row -> changes.addView(changeRow(row)) }
        listOf(rows, changes).forEach { it.visibility = if (it.childCount > 0) View.VISIBLE else View.GONE }
        val left = turn?.more ?: 0
        rest.text = "이 밖에 ${left}개가 더 있어요"
        rest.visibility = if (left > 0) View.VISIBLE else View.GONE
    }

    private fun itemRow(item: TurnItem): View {
        val view = LayoutInflater.from(this).inflate(R.layout.item_voice_row, rows, false)
        view.findViewById<TextView>(R.id.text_row_title).text = item.title
        view.findViewById<TextView>(R.id.text_row_sub).apply {
            text = listOfNotNull(item.sub, item.state).joinToString(" · ")
            visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
        }
        val tone = when (item.tone) {
            "open" -> R.color.voice_fill
            "busy" -> R.color.widget_sat
            "late" -> R.color.widget_rose
            else -> R.color.voice_wave_still
        }
        view.findViewById<View>(R.id.dot_row).backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, tone))
        view.findViewById<View>(R.id.icon_row_open).visibility = if (item.url == null) View.INVISIBLE else View.VISIBLE
        if (item.url != null) view.setOnClickListener { unlocked { open(item.url) } } else view.isClickable = false
        return view
    }

    private fun changeRow(row: ChangeRow): View {
        val view = LayoutInflater.from(this).inflate(R.layout.item_voice_change, changes, false)
        view.findViewById<TextView>(R.id.text_change_title).text = row.title
        view.findViewById<TextView>(R.id.text_change_before).apply {
            text = row.before
            visibility = if (row.before == null) View.GONE else View.VISIBLE
        }
        view.findViewById<TextView>(R.id.text_change_after).apply {
            text = row.next
            visibility = if (row.next == null) View.GONE else View.VISIBLE
        }
        return view
    }

    private fun act(turn: VoiceTurn, hidden: Boolean) {
        val order = turn.order
        val question = turn.question
        val change = turn.change
        when {
            hidden -> pair(null, getString(R.string.voice_unlock) to { unlocked { render() } })
            question != null -> pair(
                question.no to { press(Press.Act.NO, question) },
                question.yes to { press(Press.Act.YES, question) },
            )
            change != null && change.status == "done" && change.undoable -> pair(
                getString(R.string.voice_undo) to { press(Press.Act.UNDO, change) },
                getString(R.string.voice_ok) to { close() },
            )
            order != null && order.cancelMs(System.currentTimeMillis()) > 0 -> pair(
                getString(R.string.voice_cancel) to { withdraw(order) },
                getString(R.string.voice_open_issue) to { unlocked { open(order.issueUrl) } },
            )
            order != null && order.made && !order.cancelled ->
                pair(null, getString(R.string.voice_open_issue) to { unlocked { open(order.issueUrl) } })
            else -> pair(null, null)
        }
        secondButton.setTextColor(ContextCompat.getColor(this, if (question == null) R.color.widget_rose else R.color.collector_text))
        val open = order?.takeIf { question != null && !hidden && it.cancelMs(System.currentTimeMillis()) > 0 }
        set(withdrawButton, open?.let { getString(R.string.voice_cancel) to { withdraw(it) } })
        val teach = question != null && !hidden && Need.VOICE !in turn.needs && !VoiceProfile.learned(this)
        learnButton.visibility = if (teach) View.VISIBLE else View.GONE
    }

    private fun need(needs: List<Need>) {
        needButtons.forEachIndexed { at, button ->
            val need = needs.getOrNull(at)
            button.visibility = if (need == null) View.GONE else View.VISIBLE
            if (need == null) return@forEachIndexed
            val lead = at == 0 && buttons.visibility != View.VISIBLE
            button.setText(need.words)
            button.setBackgroundResource(if (lead) R.drawable.bg_voice_button else R.drawable.bg_voice_button_plain)
            button.setTextColor(ContextCompat.getColor(this, if (lead) android.R.color.white else R.color.collector_text))
            button.setOnClickListener { unlocked { meet(need) } }
        }
        needBox.visibility = if (needs.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun meet(need: Need) {
        if (go(need.screen(this, limit?.url)) && need.outside) finish()
    }

    private fun go(intent: Intent): Boolean {
        if (VoiceCenter.talking) VoiceService.running?.hush()
        return try {
            startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.voice_no_app, Toast.LENGTH_SHORT).show()
            false
        }
    }

    private fun pair(second: Pair<String, () -> Unit>?, first: Pair<String, () -> Unit>?) {
        set(firstButton, first)
        set(secondButton, second)
        buttons.visibility = if (first == null && second == null) View.GONE else View.VISIBLE
    }

    private fun set(button: Button, act: Pair<String, () -> Unit>?) {
        button.visibility = if (act == null) View.GONE else View.VISIBLE
        button.text = act?.first
        button.isEnabled = !waiting()
        button.alpha = if (waiting()) 0.5f else 1f
        button.setOnClickListener { act?.second?.invoke() }
    }

    private fun stack() {
        buttons.orientation = LinearLayout.VERTICAL
        listOf(firstButton, secondButton).forEach {
            it.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        buttons.removeView(firstButton)
        buttons.addView(firstButton, 0)
        (secondButton.layoutParams as LinearLayout.LayoutParams).topMargin = (8 * resources.displayMetrics.density).toInt()
    }

    private fun waiting(): Boolean = working || (keptId == 0L && VoiceCenter.state.pressing)

    private fun waitingForAnswer(): Boolean = VoiceCenter.talking && VoiceCenter.state.turn == null

    private fun close() {
        if (waitingForAnswer()) VoiceService.running?.giveUp() else if (VoiceCenter.talking) VoiceService.running?.hush()
        finish()
    }

    private fun say(first: String, second: String) {
        title.text = first
        detail.text = second
        detail.visibility = if (second.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun lit(): Boolean = (getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive

    private fun locked(): Boolean = (getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isKeyguardLocked

    private fun unlocked(work: () -> Unit) {
        val guard = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (!guard.isKeyguardLocked || Build.VERSION.SDK_INT < 26) {
            work()
            return
        }
        guard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() {
                drawn = null
                render()
                work()
            }
        })
    }

    private fun copyDraft() {
        val turn = shown() ?: return
        val clip = ClipData.newPlainText(getString(R.string.voice_draft), turn.draft ?: return)
        if (turn.covered && Build.VERSION.SDK_INT >= 33) {
            clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        }
        (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip)
        Toast.makeText(this, R.string.voice_copied, Toast.LENGTH_SHORT).show()
    }

    private fun learn() {
        if (VoiceCenter.talking) VoiceService.running?.hush()
        startActivity(Intent(this, VoiceLearnActivity::class.java))
    }

    private fun open(url: String?) {
        if (url == null) return
        val uri = Uri.parse(url)
        if (uri.scheme == "tel" || uri.scheme == "sms") {
            if (go(Intent(if (uri.scheme == "tel") Intent.ACTION_DIAL else Intent.ACTION_SENDTO, uri))) finish()
            return
        }
        startActivity(
            Intent(this, MainActivity::class.java)
                .putExtra(AppConfig.EXTRA_OPEN_URL, url)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        )
        finish()
    }

    private fun press(act: Press.Act, change: VoiceChange) {
        val press = Press(act, change.id, change.code)
        val live = !locked()
        if (act == Press.Act.NO) carry(press, live) else unlocked { carry(press, live) }
    }

    private fun joined(press: Press, live: Boolean): Boolean {
        if (!live || keptId != 0L || !VoiceCenter.talking || VoiceService.running?.press(press) != true) return false
        touched = false
        return true
    }

    private fun carry(press: Press, live: Boolean) {
        if (joined(press, live)) return
        if (VoiceCenter.talking) VoiceService.running?.hush()
        touched = true
        working = true
        trouble = null
        limit = null
        render()
        val app = applicationContext
        Thread {
            val reply = VoiceApi.press(app, press, false)
            val turn = reply.turn
            runOnUiThread {
                working = false
                if (turn == null) {
                    trouble = reply.why ?: getString(R.string.voice_not_done)
                } else {
                    VoiceCenter.remember(turn)
                    VoiceNotices(app).turn(turn, true)
                    keptId = turn.id
                    kept = turn
                }
                render()
            }
        }.start()
    }

    private fun withdraw(order: VoiceOrder) {
        val live = !locked()
        unlocked { cancelOrder(order, live) }
    }

    private fun cancelOrder(order: VoiceOrder, live: Boolean) {
        VoiceService.running?.leaveOut(order.id)
        if (joined(Press(Press.Act.CANCEL, order.id), live)) return
        working = true
        render()
        val app = applicationContext
        Thread {
            val after = VoiceApi.cancel(app, order.id)
            runOnUiThread {
                working = false
                if (after != null) {
                    OrderReceiver.afterCancel(app, after)
                    kept = kept?.after(after)
                    if (after.back != null && VoiceCenter.cardOpen && !locked()) confirm(app)
                } else {
                    trouble = getString(R.string.voice_not_cancelled)
                }
                render()
            }
        }.start()
    }

    private fun confirm(app: Context) {
        val service = VoiceService.running
        if (service != null) {
            service.confirm(VoiceTalk.CANCELLED)
            return
        }
        Thread {
            Speaker(app).run {
                take()
                play(VoiceTalk.CANCELLED)
                close()
            }
        }.start()
    }

    companion object {
        private const val EXTRA_WATCH_ONLY = "watch_only"
        private const val EXTRA_LIGHT = "light"
        private const val EXTRA_TURN = "turn"
        private const val BIG_TEXT = 1.3f
        private const val MADE_SIZE = 16f
        private const val MADE_MOST = 1.4f
        private const val SHORT_WORDS = 24
        private const val CLOSE_MS = 2_500L
        private const val CLOSE_ANSWER_MS = 6_000L
        private const val CLOSE_QUESTION_MS = 30_000L
        private const val CLOSE_NOTE_MS = 10_000L
        private const val SECRET_MS = 60_000L
        private const val UNLOCK_LOOK_MS = 400L
        private const val READ_LETTER_MS = 60L
        private const val READ_ROW_MS = 1_500L
        private val SHORT = mapOf("changed" to "바꿨어요", "added" to "적어 뒀어요", "cancelled" to "취소했어요")
        private val SHORT_CLIPS = mapOf("added" to "이어서 적어 뒀어요")

        fun watching(context: Context, light: Boolean): Intent = Intent(context, VoiceTalkActivity::class.java)
            .putExtra(EXTRA_WATCH_ONLY, true)
            .putExtra(EXTRA_LIGHT, light)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        fun kept(context: Context, turn: Long): Intent = Intent(context, VoiceTalkActivity::class.java)
            .putExtra(EXTRA_WATCH_ONLY, true)
            .putExtra(EXTRA_TURN, turn)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        fun open(context: Context, light: Boolean) {
            try {
                context.startActivity(watching(context, light))
            } catch (e: Exception) {
            }
        }
    }
}
