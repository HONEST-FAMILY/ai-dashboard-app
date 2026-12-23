package com.honestfamily.dashboard.voice

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.honestfamily.dashboard.R

class VoiceOfferActivity : AppCompatActivity() {
    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { turnOn() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_voice_offer)
        findViewById<VoiceWave>(R.id.wave_offer).mode = VoiceWave.Mode.SPEAKING
        findViewById<View>(R.id.button_offer_yes).setOnClickListener { ask() }
        findViewById<View>(R.id.button_offer_later).setOnClickListener { later() }
        onBackPressedDispatcher.addCallback(this) { later() }
    }

    private fun ask() {
        if (VoiceCenter.micAllowed(this)) {
            turnOn()
            return
        }
        val wanted = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) wanted.add(Manifest.permission.POST_NOTIFICATIONS)
        permissions.launch(wanted.toTypedArray())
    }

    private fun turnOn() {
        if (VoiceCenter.micAllowed(this)) {
            VoicePrefs.setOn(this, true)
            VoiceService.wakeUp(this)
        }
        startActivity(Intent(this, VoiceSettingsActivity::class.java).putExtra(VoiceSettingsActivity.EXTRA_BATTERY, VoicePrefs.on(this)))
        finish()
    }

    private fun later() {
        Toast.makeText(this, R.string.voice_offer_after, Toast.LENGTH_LONG).show()
        finish()
    }
}
