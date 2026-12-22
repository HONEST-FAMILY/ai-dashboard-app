package com.honestfamily.dashboard.wear.workout

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class WorkoutReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val wait = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.Main).launch {
            try {
                withTimeoutOrNull(8000) { WorkoutRepo.get(app).awaitReady() }
                WorkoutWork.keepFresh(app)
            } finally {
                wait.finish()
            }
        }
    }
}
