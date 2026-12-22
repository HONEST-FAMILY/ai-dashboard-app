package com.honestfamily.dashboard.voice.assist

import android.content.Intent
import android.speech.RecognitionService
import android.speech.SpeechRecognizer

class HonestRecognitionService : RecognitionService() {
    override fun onStartListening(intent: Intent?, listener: Callback?) {
        try {
            listener?.error(SpeechRecognizer.ERROR_CLIENT)
        } catch (e: Exception) {
        }
    }

    override fun onStopListening(listener: Callback?) = Unit

    override fun onCancel(listener: Callback?) = Unit
}
