package com.honestfamily.finder

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private var asked: Need? = null

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answers ->
        if (answers.isNotEmpty() && answers.values.any { !it } && answers.keys.none { shouldShowRequestPermissionRationale(it) }) open(Needs.about(this))
        render()
    }

    private val microphone = registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (!allowed && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) open(Needs.about(this))
        voice(allowed)
    }

    private val screens = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { render() }

    private val contact = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        android.util.Log.i("finder-probe", "code ${result.resultCode} uri ${result.data?.data} flags ${result.data?.flags} type ${result.data?.type} extras ${result.data?.extras?.keySet()}")
        result.data?.data?.let { uri ->
            try {
                contentResolver.query(uri, null, null, null, null)?.use { rows -> android.util.Log.i("finder-probe", "rows ${rows.count} columns ${rows.columnNames.take(60)}") } ?: android.util.Log.i("finder-probe", "no cursor")
            } catch (e: Exception) {
                android.util.Log.i("finder-probe", "failed $e")
            }
        }
        if (result.resultCode == Activity.RESULT_OK) picked(result.data)
        render()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        findViewById<View>(R.id.button_pick).setOnClickListener { pick() }
        findViewById<View>(R.id.button_type).setOnClickListener { type() }
        findViewById<View>(R.id.button_add).setOnClickListener { pick() }
        findViewById<View>(R.id.button_add_type).setOnClickListener { type() }
        findViewById<View>(R.id.button_next).setOnClickListener { asked?.let { ask(it) } }
        findViewById<View>(R.id.button_try).setOnClickListener { Ring.start(this, Why.TRY) }
        findViewById<View>(R.id.row_voice).setOnClickListener { voice(!Voice.on(this)) }
        Care.plan(this)
    }

    override fun onResume() {
        super.onResume()
        if (RingService.running == null) Before.back(this)
        if (Voice.on(this) && Voice.allowed(this) && EarService.running == null) EarService.start(this)
        Notices(this).cared()
        render()
    }

    private fun render() {
        val left = Needs.left(this)
        asked = left.firstOrNull()
        show(R.id.card_step, asked != null)
        show(R.id.card_ready, asked == null)
        asked?.let { step(it) }
        people()
        findViewById<SwitchCompat>(R.id.switch_voice).isChecked = Voice.on(this) && Voice.allowed(this)
        past()
    }

    private fun step(need: Need) {
        val first = need == Need.FAMILY
        text(R.id.text_step_count, getString(R.string.step_count, need.ordinal + 1, Need.entries.size))
        text(R.id.text_step_title, getString(titles.getValue(need)))
        text(R.id.text_step_why, getString(if (need == Need.KEPT && Build.VERSION.SDK_INT == 30) R.string.step_kept_why_11 else reasons.getValue(need)))
        show(R.id.button_pick, first)
        show(R.id.button_type, first)
        show(R.id.button_next, !first)
        buttons[need]?.let { text(R.id.button_next, getString(it)) }
    }

    private fun ask(need: Need) {
        when (need) {
            Need.FAMILY -> pick()
            Need.CALLS -> permissions.launch(Needs.CALLS)
            Need.NOTICES -> if (Build.VERSION.SDK_INT >= 33) permissions.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS)) else open(Needs.notices(this))
            Need.AWAKE -> open(Needs.awake(this))
            Need.KEPT -> open(Needs.kept(this, packageName))
        }
    }

    private fun people() {
        val rows = findViewById<ViewGroup>(R.id.rows_family)
        rows.removeAllViews()
        val family = Family.all(this)
        show(R.id.text_no_family, family.isEmpty())
        show(R.id.row_add, family.isNotEmpty())
        family.forEach { person ->
            val row = LayoutInflater.from(this).inflate(R.layout.row_person, rows, false)
            row.findViewById<TextView>(R.id.text_name).text = person.name
            row.findViewById<TextView>(R.id.text_number).text = Numbers.pretty(person.number)
            row.findViewById<View>(R.id.button_remove).apply {
                contentDescription = getString(R.string.remove_who, person.name)
                setOnClickListener { remove(person) }
            }
            rows.addView(row)
        }
    }

    private fun remove(person: Person) {
        AlertDialog.Builder(this)
            .setMessage(getString(R.string.remove_ask, person.name))
            .setPositiveButton(R.string.remove) { _, _ ->
                Family.remove(this, person.number)
                render()
            }
            .setNegativeButton(R.string.keep, null)
            .show()
    }

    private fun past() {
        val all = Past.all(this).filter { it.why != Why.TRY }.take(SHOWN)
        show(R.id.part_past, all.isNotEmpty())
        val time = SimpleDateFormat(getString(R.string.past_time), Locale.KOREAN)
        text(R.id.text_past, all.joinToString("\n") { "${time.format(Date(it.at))}  ${if (it.why == Why.CALL) getString(R.string.past_call, it.who) else getString(R.string.past_voice)}" })
    }

    private fun voice(on: Boolean) {
        if (on && !Voice.allowed(this)) {
            microphone.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        val now = on && Voice.allowed(this)
        Voice.set(this, now)
        if (now) EarService.start(this) else EarService.stop(this)
        render()
    }

    private fun pick() {
        try {
            contact.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI))
        } catch (e: ActivityNotFoundException) {
            type()
        }
    }

    private fun picked(data: Intent?) {
        val wanted = arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER)
        val found = contentResolver.query(data?.data ?: return, wanted, null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0).orEmpty() to it.getString(1).orEmpty() else null
        } ?: return
        added(found.first, found.second)
    }

    private fun type() {
        val form = LayoutInflater.from(this).inflate(R.layout.form_number, null)
        val name = form.findViewById<EditText>(R.id.edit_name)
        val number = form.findViewById<EditText>(R.id.edit_number)
        AlertDialog.Builder(this)
            .setView(form)
            .setPositiveButton(R.string.save) { _, _ -> added(name.text.toString(), number.text.toString()) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun added(name: String, number: String) {
        if (Numbers.dialable(number)) Family.add(this, name, number) else Toast.makeText(this, R.string.bad_number, Toast.LENGTH_LONG).show()
        render()
    }

    private fun open(intent: Intent) {
        try {
            screens.launch(intent)
        } catch (e: ActivityNotFoundException) {
            screens.launch(Needs.about(this))
        }
    }

    private fun show(id: Int, on: Boolean) {
        findViewById<View>(id).visibility = if (on) View.VISIBLE else View.GONE
    }

    private fun text(id: Int, words: String) {
        findViewById<TextView>(id).text = words
    }

    private companion object {
        const val SHOWN = 3
        val titles = mapOf(
            Need.FAMILY to R.string.step_family,
            Need.CALLS to R.string.step_calls,
            Need.NOTICES to R.string.step_notices,
            Need.AWAKE to R.string.step_awake,
            Need.KEPT to R.string.step_kept,
        )
        val reasons = mapOf(
            Need.FAMILY to R.string.step_family_why,
            Need.CALLS to R.string.step_calls_why,
            Need.NOTICES to R.string.step_notices_why,
            Need.AWAKE to R.string.step_awake_why,
            Need.KEPT to R.string.step_kept_why,
        )
        val buttons = mapOf(
            Need.CALLS to R.string.step_calls_go,
            Need.NOTICES to R.string.step_notices_go,
            Need.AWAKE to R.string.step_awake_go,
            Need.KEPT to R.string.step_kept_go,
        )
    }
}
