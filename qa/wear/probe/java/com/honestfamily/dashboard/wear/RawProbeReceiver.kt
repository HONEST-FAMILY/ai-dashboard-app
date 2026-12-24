package com.honestfamily.dashboard.wear

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.Wearable
import java.util.concurrent.TimeUnit

class RawProbeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val wait = goAsync()
        val app = context.applicationContext
        val key = intent.getStringExtra("key")
        Thread {
            val said = try {
                val items = Tasks.await(Wearable.getDataClient(app).dataItems, 20, TimeUnit.SECONDS)
                try {
                    items.joinToString(" ") { "${it.uri} [${String(it.data ?: ByteArray(0), Charsets.ISO_8859_1).filter { one -> one in ' '..'~' }}]" }
                } finally {
                    items.release()
                }
            } catch (e: Exception) {
                "$e"
            }
            Log.i("QaProbe", "$key items: $said")
            wait.finish()
        }.start()
    }
}
