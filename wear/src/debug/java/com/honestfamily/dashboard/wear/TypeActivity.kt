package com.honestfamily.dashboard.wear

import android.app.Activity
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.inputmethod.EditorInfo
import androidx.wear.input.RemoteInputIntentHelper
import androidx.wear.input.wearableExtender

class TypeActivity : Activity() {
    private var way = "a"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        way = intent.getStringExtra("way") ?: "a"
        if (savedInstanceState != null) return
        val builder = RemoteInput.Builder("text").setLabel(if (way == "e") "Label" else "예) 자유형 25m\n3세트 30초 휴식")
        val input = when (way) {
            "a" -> builder.wearableExtender {
                setEmojisAllowed(false)
                setInputActionType(EditorInfo.IME_ACTION_DONE)
            }.build()
            "b" -> builder.wearableExtender {
                setEmojisAllowed(false)
                setInputActionType(EditorInfo.IME_ACTION_SEND)
            }.build()
            "c" -> builder.wearableExtender { setInputActionType(EditorInfo.IME_ACTION_DONE) }.build()
            else -> builder.build()
        }
        val ask: Intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
        RemoteInputIntentHelper.putRemoteInputsExtra(ask, listOf(input))
        if (way == "a") RemoteInputIntentHelper.putTitleExtra(ask, "무엇을 할까요?")
        startActivityForResult(ask, 1)
    }

    @Deprecated("probe")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val text = data?.let { RemoteInput.getResultsFromIntent(it) }?.getCharSequence("text")
        Log.d("TypeProbe", "way=$way code=$resultCode text=$text data=$data extras=${data?.extras?.keySet()} clip=${data?.clipData}")
        finish()
    }
}
