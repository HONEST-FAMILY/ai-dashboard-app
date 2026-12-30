package com.honestfamily.dashboard.wear

import android.os.PowerManager
import com.google.android.gms.wearable.CapabilityInfo
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.honestfamily.dashboard.wear.work.WorkRepo
import com.honestfamily.dashboard.wear.workout.WorkoutRepo
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

class PhoneNewsService : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        if (event.path == CHANGED) catchUp()
    }

    override fun onCapabilityChanged(info: CapabilityInfo) {
        if (info.name == PhoneLine.HELPS && info.nodes.isNotEmpty()) catchUp()
    }

    private fun catchUp() {
        val lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "hf:phone-news")
        lock.acquire(WAIT_MS + 1_000)
        try {
            runBlocking {
                withTimeoutOrNull(WAIT_MS) {
                    val told = WorkRepo.get(applicationContext).catchUp()
                    WorkoutRepo.get(applicationContext).catchUp(!told)
                    if (!told) WorkRepo.get(applicationContext).catchUp()
                }
            }
        } finally {
            if (lock.isHeld) lock.release()
        }
    }

    companion object {
        private const val CHANGED = "/hf/changed"
        private const val WAIT_MS = 20_000L
    }
}
