package com.honestfamily.dashboard.voice

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

class VoiceWakeUpActivity : AppCompatActivity() {
    override fun onResume() {
        super.onResume()
        VoiceService.wakeUp(this, "notice")
        finish()
        overridePendingTransition(0, 0)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        overridePendingTransition(0, 0)
    }
}
