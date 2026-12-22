package com.honestfamily.dashboard.watch

import android.animation.ValueAnimator
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.addCallback
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.ViewModelProvider
import com.honestfamily.dashboard.R
import com.honestfamily.dashboard.watch.WatchInstallModel.Page
import com.honestfamily.dashboard.watch.WatchInstallModel.Stage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class WatchInstallActivity : AppCompatActivity() {
    private enum class Mood { GOOD, WAIT, PLAIN, BAD }
    private class Line(@StringRes val text: Int, val frame: WatchFrame)
    private class Guide(val number: Int, @StringRes val title: Int, @StringRes val button: Int, @StringRes val hint: Int, vararg val lines: Line)
    private class Help(@StringRes val title: Int, @StringRes val text: Int, @StringRes val button: Int, val frame: WatchFrame?)

    private lateinit var model: WatchInstallModel
    private lateinit var step: TextView
    private lateinit var scroll: ScrollView
    private lateinit var title: TextView
    private lateinit var text: TextView
    private lateinit var code: CodeField
    private lateinit var state: LinearLayout
    private lateinit var stateWait: ProgressBar
    private lateinit var stateMark: View
    private lateinit var stateText: TextView
    private lateinit var addressBox: LinearLayout
    private lateinit var address: EditText
    private lateinit var port: EditText
    private lateinit var progress: LinearLayout
    private lateinit var percent: TextView
    private lateinit var bar: ProgressBar
    private lateinit var picture: WatchPicture
    private lateinit var lines: LinearLayout
    private lateinit var hint: TextView
    private lateinit var main: Button
    private lateinit var second: Button

    private val handler = Handler(Looper.getMainLooper())
    private var entered: Page? = null
    private var enteredAt = 0L
    private var left: Page? = null
    private var addressWrong = false
    private var asking: AlertDialog? = null
    private var line = 0

    private val turnLine = object : Runnable {
        override fun run() {
            val guide = GUIDES[model.page] ?: return
            choose((line + 1) % guide.lines.size)
            handler.postDelayed(this, guide.lines[line].frame.length)
        }
    }

    private val lookAgain = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 1_500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_watch_install)
        model = ViewModelProvider(this)[WatchInstallModel::class.java]
        step = findViewById(R.id.watch_step)
        scroll = findViewById(R.id.watch_scroll)
        title = findViewById(R.id.watch_title)
        text = findViewById(R.id.watch_text)
        code = findViewById(R.id.watch_code)
        state = findViewById(R.id.watch_state)
        stateWait = findViewById(R.id.watch_state_wait)
        stateMark = findViewById(R.id.watch_state_mark)
        stateText = findViewById(R.id.watch_state_text)
        addressBox = findViewById(R.id.watch_address_box)
        address = findViewById(R.id.watch_address)
        port = findViewById(R.id.watch_port)
        progress = findViewById(R.id.watch_progress)
        percent = findViewById(R.id.watch_percent)
        bar = findViewById(R.id.watch_bar)
        picture = findViewById(R.id.watch_picture)
        lines = findViewById(R.id.watch_lines)
        hint = findViewById(R.id.watch_hint)
        main = findViewById(R.id.watch_main)
        second = findViewById(R.id.watch_second)
        WindowCompat.getInsetsController(window, scroll).isAppearanceLightNavigationBars = true

        findViewById<View>(R.id.watch_back).setOnClickListener { leave() }
        onBackPressedDispatcher.addCallback(this) { leave() }
        main.setOnClickListener { if (SystemClock.uptimeMillis() - enteredAt >= DOUBLE_TAP) goOn() }
        second.setOnClickListener { other() }
        code.doAfterTextChanged { model.typeCode(it.toString()) }
        address.doAfterTextChanged {
            split(it.toString())
            addressWrong = false
            refresh()
        }
        port.doAfterTextChanged {
            addressWrong = false
            refresh()
        }
        for (field in listOf(code, port)) {
            field.setOnEditorActionListener { _, action, _ ->
                if (action == EditorInfo.IME_ACTION_DONE && main.isEnabled) goOn()
                true
            }
        }
        if (savedInstanceState != null) {
            val page = Page.entries.find { it.name == savedInstanceState.getString(PAGE) }
            if (page != null) model.comeBack(page, savedInstanceState.getBoolean(UPDATING))
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(PAGE, model.page.name)
        outState.putBoolean(UPDATING, model.updating)
    }

    override fun onStart() {
        super.onStart()
        model.listener = { render() }
        model.shown()
        render()
        handler.postDelayed(lookAgain, 1_500)
    }

    override fun onStop() {
        super.onStop()
        model.listener = null
        if (!isChangingConfigurations) model.hidden()
        handler.removeCallbacksAndMessages(null)
        left = entered
        entered = null
    }

    override fun onDestroy() {
        super.onDestroy()
        asking?.dismiss()
    }

    private fun render() {
        if (model.page != entered) enter(model.page)
        refresh()
    }

    private fun enter(page: Page) {
        val from = entered ?: left
        val again = page == from
        entered = page
        enteredAt = SystemClock.uptimeMillis()
        if (page != Page.WORKING) asking?.dismiss()
        val guide = GUIDES[page]
        val help = if (page == Page.TROUBLE) HELP[model.trouble] ?: UNKNOWN else null
        step.text = if (guide == null || model.updating) "" else getString(R.string.watch_install_step, guide.number)
        text.isVisible = false
        hint.isVisible = false
        second.isVisible = false
        main.isVisible = true
        code.isVisible = page == Page.CODE
        addressBox.isVisible = page == Page.PORT
        progress.isVisible = page == Page.WORKING
        lines.isVisible = guide != null
        picture.isVisible = true
        picture.minimumHeight = if (page == Page.CODE || page == Page.PORT) 0 else resources.getDimensionPixelSize(R.dimen.watch_install_picture_least)
        addressWrong = false
        handler.removeCallbacks(turnLine)

        if (guide != null) {
            say(title, guide.title)
            main.setText(guide.button)
            if (guide.hint != 0) say(hint, guide.hint)
            fillLines(guide)
        }
        if (help != null) {
            say(title, help.title)
            say(text, help.text)
            main.setText(help.button)
            picture.isVisible = help.frame != null
            help.frame?.let { picture.frame = it }
            show(
                second,
                when (model.trouble) {
                    Trouble.PHONE_TOO_OLD, Trouble.NEWER_THERE -> 0
                    Trouble.NO_WIFI -> R.string.watch_install_wifi_open
                    Trouble.VPN_ON -> R.string.watch_install_vpn_open
                    else -> R.string.watch_install_copy
                }
            )
        }
        when (page) {
            Page.HOME -> home()
            Page.CODE -> {
                say(title, R.string.watch_install_code_title)
                main.setText(R.string.watch_install_code_button)
                code.setText(model.code)
                if (address.text.isEmpty()) address.setText(model.prefix)
            }
            Page.PORT -> {
                say(title, R.string.watch_install_port_title)
                say(text, R.string.watch_install_port_text)
                main.setText(R.string.watch_install_port_button)
                picture.frame = WatchFrame.ADDRESS
                if (!again) {
                    if (from != Page.TROUBLE || address.text.isEmpty()) address.setText(model.likelyAddress)
                    port.setText("")
                }
            }
            Page.WORKING -> {
                picture.frame = WatchFrame.APP
                main.isVisible = false
                show(second, R.string.watch_install_stop)
            }
            Page.DONE -> done()
            else -> Unit
        }
        if (page == Page.NEW_DEVICE) port.setText("")
        when (page) {
            Page.CODE -> type(code)
            Page.PORT -> type(port)
            else -> quiet()
        }
        val awake = page !in setOf(Page.HOME, Page.DONE, Page.TROUBLE)
        if (awake) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        scroll.scrollTo(0, 0)
        if (from != null && !again) {
            scroll.alpha = 0f
            scroll.animate().alpha(1f).setDuration(180).start()
        }
    }

    private fun refresh() {
        val page = model.page
        if (page != entered) return
        when (page) {
            Page.SAME_WIFI -> {
                tell(if (model.phoneReady) R.string.watch_install_wifi_on else R.string.watch_install_wifi_off, if (model.phoneReady) Mood.GOOD else Mood.BAD)
                show(second, if (model.phoneReady) 0 else R.string.watch_install_wifi_open)
            }
            Page.WIRELESS -> when {
                model.seesWireless -> tell(R.string.watch_install_wireless_seen, Mood.GOOD)
                model.updating -> tell(R.string.watch_install_wireless_look, Mood.WAIT)
                else -> state.isVisible = false
            }
            Page.CODE -> refreshCode()
            Page.PORT -> {
                if (addressWrong) tell(R.string.watch_install_address_wrong, Mood.BAD) else state.isVisible = false
                main.isEnabled = port.text.isNotEmpty()
            }
            Page.WORKING -> {
                state.isVisible = false
                say(title, STAGES.getValue(model.stage))
                say(text, if (model.stage == Stage.FINISH) R.string.watch_install_finish_text else R.string.watch_install_working_text)
                percent.text = getString(R.string.watch_install_percent, model.progress)
                bar.setProgress(model.progress, ValueAnimator.areAnimatorsEnabled())
            }
            Page.DONE -> {
                val off = model.outcome?.switchedOff == true
                tell(if (off) R.string.watch_install_done_off else R.string.watch_install_done_on, if (off) Mood.GOOD else Mood.BAD)
            }
            else -> state.isVisible = false
        }
        if (page != Page.CODE && page != Page.PORT) main.isEnabled = true
        place(
            state,
            when (page) {
                Page.CODE -> R.id.watch_address_box
                Page.PORT -> R.id.watch_progress
                else -> R.id.watch_hint
            }
        )
    }

    private fun refreshCode() {
        val hand = model.byHand && !model.seesPairing
        addressBox.isVisible = hand
        code.wrong = model.codeWrong
        picture.frame = if (hand) WatchFrame.CODE_ADDRESS else WatchFrame.CODE
        when {
            model.codeWrong -> tell(R.string.watch_install_code_wrong, Mood.BAD)
            addressWrong -> tell(R.string.watch_install_address_wrong, Mood.BAD)
            model.seesPairing -> tell(R.string.watch_install_code_seen, Mood.GOOD)
            hand -> tell(R.string.watch_install_code_by_hand, Mood.PLAIN)
            model.waiting -> tell(R.string.watch_install_code_wait, Mood.WAIT)
            else -> tell(R.string.watch_install_code_look, Mood.WAIT)
        }
        main.isEnabled = model.code.length == WatchInstallModel.CODE_SIZE && (!hand || port.text.isNotEmpty())
    }

    private fun home() {
        val watch = model.known
        picture.frame = WatchFrame.APP
        if (watch == null) {
            say(title, R.string.watch_install_title)
            say(text, R.string.watch_install_home_text)
            main.setText(R.string.watch_install_home_button)
            return
        }
        show(second, R.string.watch_install_other_watch)
        if (watch.at == 0L) {
            say(title, R.string.watch_install_title)
            say(text, R.string.watch_install_paired_text)
            main.setText(R.string.watch_install_paired_button)
            return
        }
        say(title, R.string.watch_install_update_title)
        text.isVisible = true
        text.text = if (watch.name.isEmpty()) getString(R.string.watch_install_update_plain) else getString(R.string.watch_install_update_text, watch.name)
        main.setText(R.string.watch_install_update_button)
        hint.isVisible = true
        hint.text = getString(R.string.watch_install_update_last, SimpleDateFormat("M월 d일", Locale.KOREA).format(Date(watch.at)))
    }

    private fun done() {
        val outcome = model.outcome ?: return
        picture.frame = WatchFrame.READY
        say(
            title,
            when {
                !outcome.fresh -> R.string.watch_install_done_same_title
                outcome.opened -> R.string.watch_install_done_title
                else -> R.string.watch_install_done_closed_title
            }
        )
        say(
            text,
            when {
                !outcome.opened -> R.string.watch_install_done_closed_text
                outcome.fresh -> R.string.watch_install_done_text
                else -> R.string.watch_install_done_same_text
            }
        )
        if (outcome.first) say(hint, R.string.watch_install_done_wifi)
        main.setText(R.string.watch_install_done_button)
    }

    private fun fillLines(guide: Guide) {
        lines.removeAllViews()
        guide.lines.forEachIndexed { index, item ->
            val view = LayoutInflater.from(this).inflate(R.layout.item_watch_line, lines, false)
            view.findViewById<TextView>(R.id.watch_line_number).text = "${index + 1}"
            view.findViewById<TextView>(R.id.watch_line_text).text = strong(getString(item.text))
            view.setOnClickListener {
                handler.removeCallbacks(turnLine)
                choose(index)
            }
            lines.addView(view)
        }
        choose(0)
        if (guide.lines.size > 1 && ValueAnimator.areAnimatorsEnabled()) handler.postDelayed(turnLine, guide.lines[0].frame.length)
    }

    private fun choose(index: Int) {
        val guide = GUIDES[model.page] ?: return
        line = index
        for (at in 0 until lines.childCount) lines.getChildAt(at).isSelected = at == index
        picture.frame = guide.lines[index].frame
    }

    private fun goOn() {
        when (model.page) {
            Page.HOME -> if (model.known == null) model.begin() else model.update()
            Page.CODE -> if (!model.pair(address.text.toString(), port.text.toString())) complain()
            Page.PORT -> if (!model.connect(address.text.toString(), port.text.toString())) complain()
            Page.DONE -> finish()
            Page.TROUBLE -> if (model.trouble == Trouble.PHONE_TOO_OLD || model.trouble == Trouble.NEWER_THERE) finish() else model.retry()
            else -> model.next()
        }
    }

    private fun other() {
        when (model.page) {
            Page.HOME -> model.begin()
            Page.SAME_WIFI -> openWifi()
            Page.WORKING -> leave()
            Page.TROUBLE -> when (model.trouble) {
                Trouble.NO_WIFI -> openWifi()
                Trouble.VPN_ON -> open(Settings.ACTION_VPN_SETTINGS, Settings.ACTION_SETTINGS)
                else -> copyReport()
            }
            else -> Unit
        }
    }

    private fun leave() {
        if (model.page != Page.WORKING) {
            if (!model.back()) finish()
            return
        }
        asking?.dismiss()
        asking = AlertDialog.Builder(this)
            .setTitle(R.string.watch_install_stop_title)
            .setMessage(R.string.watch_install_stop_text)
            .setPositiveButton(R.string.watch_install_stop_no, null)
            .setNegativeButton(R.string.watch_install_stop_yes) { _, _ -> if (model.page == Page.WORKING) model.back() }
            .show()
    }

    private fun complain() {
        if (model.waiting) return
        addressWrong = true
        refresh()
    }

    private fun split(typed: String) {
        if (!typed.contains(':')) return
        address.setText(typed.substringBefore(':'))
        port.setText(typed.substringAfter(':').filter { it.isDigit() }.take(5))
        port.requestFocus()
        port.setSelection(port.text.length)
    }

    private fun openWifi() {
        val panel = if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS
        open(panel, Settings.ACTION_WIFI_SETTINGS)
    }

    private fun open(first: String, other: String) {
        try {
            startActivity(Intent(first))
        } catch (e: Exception) {
            startActivity(Intent(other))
        }
    }

    private fun copyReport() {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.watch_install_title), model.report()))
        Toast.makeText(this, R.string.watch_install_copied, Toast.LENGTH_LONG).show()
    }

    private fun tell(@StringRes what: Int, mood: Mood) {
        state.isVisible = true
        stateWait.isVisible = mood == Mood.WAIT
        stateMark.isVisible = mood == Mood.GOOD
        say(stateText, what)
        stateText.setTextColor(getColor(if (mood == Mood.BAD) R.color.widget_rose else R.color.collector_text))
    }

    private fun place(view: View, beforeId: Int) {
        val content = view.parent as LinearLayout
        val target = findViewById<View>(beforeId)
        val at = content.indexOfChild(target)
        if (content.indexOfChild(view) == at - 1) return
        content.removeView(view)
        content.addView(view, content.indexOfChild(target))
    }

    private fun show(button: Button, @StringRes what: Int) {
        button.isVisible = what != 0
        if (what != 0) button.setText(what)
    }

    private fun say(view: TextView, @StringRes what: Int) {
        val whole = strong(getString(what))
        view.isVisible = true
        if (view.text.toString() != whole.toString()) view.text = whole
    }

    private fun strong(whole: String): SpannableString {
        val kept = QUOTED.replace(whole) { if (it.value.length > LONG_NAME) it.value else it.value.replace(' ', '\u00a0') }
        val marked = SpannableString(kept)
        for (word in QUOTED.findAll(kept)) {
            marked.setSpan(StyleSpan(Typeface.BOLD), word.range.first, word.range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return marked
    }

    private fun type(field: EditText) {
        field.requestFocus()
        field.postDelayed({
            if (field.isVisible && field.isFocused) WindowCompat.getInsetsController(window, field).show(WindowInsetsCompat.Type.ime())
        }, 250)
    }

    private fun quiet() {
        WindowCompat.getInsetsController(window, scroll).hide(WindowInsetsCompat.Type.ime())
        currentFocus?.clearFocus()
    }

    companion object {
        private val QUOTED = Regex("‘[^’]+’")
        private const val LONG_NAME = 14
        private const val DOUBLE_TAP = 300L
        private const val PAGE = "page"
        private const val UPDATING = "updating"

        private val STAGES = mapOf(
            Stage.LINK to R.string.watch_install_stage_link,
            Stage.DOWNLOAD to R.string.watch_install_stage_download,
            Stage.SEND to R.string.watch_install_stage_send,
            Stage.FINISH to R.string.watch_install_stage_finish,
            Stage.OPEN to R.string.watch_install_stage_open
        )

        private val GUIDES = mapOf(
            Page.SAME_WIFI to Guide(
                1, R.string.watch_install_wifi_title, R.string.watch_install_wifi_button, 0,
                Line(R.string.watch_install_wifi_1, WatchFrame.CONNECTIONS),
                Line(R.string.watch_install_wifi_2, WatchFrame.WIFI)
            ),
            Page.OPTIONS to Guide(
                2, R.string.watch_install_options_title, R.string.watch_install_options_button, R.string.watch_install_options_hint,
                Line(R.string.watch_install_options_1, WatchFrame.ABOUT),
                Line(R.string.watch_install_options_2, WatchFrame.SOFTWARE),
                Line(R.string.watch_install_options_3, WatchFrame.VERSION)
            ),
            Page.SWITCHES to Guide(
                3, R.string.watch_install_switches_title, R.string.watch_install_switches_button, R.string.watch_install_switches_hint,
                Line(R.string.watch_install_switches_1, WatchFrame.OPTIONS),
                Line(R.string.watch_install_switches_2, WatchFrame.DEBUGGING),
                Line(R.string.watch_install_switches_3, WatchFrame.KEEP_WIFI)
            ),
            Page.WIRELESS to Guide(
                4, R.string.watch_install_wireless_title, R.string.watch_install_wireless_button, R.string.watch_install_wireless_hint,
                Line(R.string.watch_install_wireless_1, WatchFrame.WIRELESS),
                Line(R.string.watch_install_wireless_2, WatchFrame.WIRELESS_ON),
                Line(R.string.watch_install_wireless_3, WatchFrame.ALLOW)
            ),
            Page.NEW_DEVICE to Guide(
                5, R.string.watch_install_device_title, R.string.watch_install_device_button, R.string.watch_install_device_hint,
                Line(R.string.watch_install_device_1, WatchFrame.REGISTER),
                Line(R.string.watch_install_device_2, WatchFrame.CODE)
            )
        )

        private val HELP = mapOf(
            Trouble.PHONE_TOO_OLD to Help(R.string.watch_trouble_phone_old, R.string.watch_trouble_phone_old_do, R.string.watch_install_done_button, null),
            Trouble.NO_WIFI to Help(R.string.watch_trouble_no_wifi, R.string.watch_trouble_no_wifi_do, R.string.watch_install_again, null),
            Trouble.OTHER_WIFI to Help(R.string.watch_trouble_other_wifi, R.string.watch_trouble_other_wifi_do, R.string.watch_install_again, WatchFrame.WIFI),
            Trouble.VPN_ON to Help(R.string.watch_trouble_vpn, R.string.watch_trouble_vpn_do, R.string.watch_install_again, null),
            Trouble.CODE_CLOSED to Help(R.string.watch_trouble_code_closed, R.string.watch_trouble_code_closed_do, R.string.watch_trouble_code_closed_button, WatchFrame.REGISTER),
            Trouble.WRONG_ADDRESS to Help(R.string.watch_trouble_address, R.string.watch_trouble_address_do, R.string.watch_trouble_address_button, null),
            Trouble.NO_ANSWER to Help(R.string.watch_trouble_no_answer, R.string.watch_trouble_no_answer_do, R.string.watch_install_again, null),
            Trouble.SWITCHED_OFF to Help(R.string.watch_trouble_switched_off, R.string.watch_trouble_switched_off_do, R.string.watch_trouble_switched_off_button, WatchFrame.WIRELESS_ON),
            Trouble.FORGOTTEN to Help(R.string.watch_trouble_forgotten, R.string.watch_trouble_forgotten_do, R.string.watch_trouble_forgotten_button, WatchFrame.REGISTER),
            Trouble.NOT_A_WATCH to Help(R.string.watch_trouble_not_watch, R.string.watch_trouble_not_watch_do, R.string.watch_install_again, WatchFrame.REGISTER),
            Trouble.NO_INTERNET to Help(R.string.watch_trouble_no_internet, R.string.watch_trouble_no_internet_do, R.string.watch_install_again, null),
            Trouble.BAD_FILE to Help(R.string.watch_trouble_bad_file, R.string.watch_trouble_bad_file_do, R.string.watch_install_again, null),
            Trouble.NO_ROOM to Help(R.string.watch_trouble_no_room, R.string.watch_trouble_no_room_do, R.string.watch_install_again, null),
            Trouble.PHONE_NO_ROOM to Help(R.string.watch_trouble_phone_no_room, R.string.watch_trouble_phone_no_room_do, R.string.watch_install_again, null),
            Trouble.WATCH_TOO_OLD to Help(R.string.watch_trouble_watch_old, R.string.watch_trouble_watch_old_do, R.string.watch_install_again, null),
            Trouble.OTHER_MAKER to Help(R.string.watch_trouble_other_maker, R.string.watch_trouble_other_maker_do, R.string.watch_trouble_other_maker_button, null),
            Trouble.NEWER_THERE to Help(R.string.watch_trouble_newer, R.string.watch_trouble_newer_do, R.string.watch_install_done_button, null),
            Trouble.BLOCKED to Help(R.string.watch_trouble_blocked, R.string.watch_trouble_blocked_do, R.string.watch_install_again, null),
            Trouble.CUT_OFF to Help(R.string.watch_trouble_cut_off, R.string.watch_trouble_cut_off_do, R.string.watch_install_again, null)
        )

        private val UNKNOWN = Help(R.string.watch_trouble_unknown, R.string.watch_trouble_unknown_do, R.string.watch_install_again, null)
    }
}
