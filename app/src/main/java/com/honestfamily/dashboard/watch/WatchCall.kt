package com.honestfamily.dashboard.watch

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.Wearable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

object WatchCall {
    private const val PATH = "/hf/changed"
    private const val GATHER_MS = 500L
    private const val WAIT_S = 5L
    private val hand = Executors.newSingleThreadScheduledExecutor()
    private var booked = false

    fun changed(context: Context) {
        val app = context.applicationContext
        synchronized(this) {
            if (booked) return
            booked = true
        }
        hand.schedule({
            synchronized(this) { booked = false }
            ring(app)
        }, GATHER_MS, TimeUnit.MILLISECONDS)
    }

    private fun ring(app: Context) {
        try {
            val messages = Wearable.getMessageClient(app)
            Tasks.await(Wearable.getNodeClient(app).connectedNodes, WAIT_S, TimeUnit.SECONDS).forEach {
                Tasks.await(messages.sendMessage(it.id, PATH, ByteArray(0)), WAIT_S, TimeUnit.SECONDS)
            }
        } catch (e: Exception) {
        }
    }
}
