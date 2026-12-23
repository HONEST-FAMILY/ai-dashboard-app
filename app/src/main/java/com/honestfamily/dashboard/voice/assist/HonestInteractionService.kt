package com.honestfamily.dashboard.voice.assist

import android.service.voice.VoiceInteractionService
import com.honestfamily.dashboard.voice.VoiceService

class HonestInteractionService : VoiceInteractionService() {
    override fun onReady() {
        super.onReady()
        if (VoiceService.running == null) VoiceService.wakeUp(this, "assistant")
    }
}
