package com.honestfamily.dashboard.watch

import android.os.PowerManager
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.wearable.WearableListenerService
import com.honestfamily.dashboard.Api
import java.util.concurrent.Executors

class WatchErrandService : WearableListenerService() {
    override fun onRequest(nodeId: String, path: String, request: ByteArray): Task<ByteArray>? {
        if (path != WatchErrand.PATH) return null
        val answer = TaskCompletionSource<ByteArray>()
        hands.execute { answer.setResult(run(request)) }
        return answer.task
    }

    private fun run(request: ByteArray): ByteArray {
        val errand = WatchErrand.read(request) ?: return WatchErrand.answer(WatchErrand.NOWHERE, null)
        val lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "hf:watch-errand")
        lock.acquire(AWAKE_MS)
        try {
            val got = Api.run(errand)
            return WatchErrand.answer(got.code, got.body)
        } finally {
            if (lock.isHeld) lock.release()
        }
    }

    companion object {
        private const val AWAKE_MS = 20_000L
        private val hands = Executors.newFixedThreadPool(3)
    }
}
