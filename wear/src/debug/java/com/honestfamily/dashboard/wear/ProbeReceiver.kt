package com.honestfamily.dashboard.wear

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import java.util.concurrent.TimeUnit

class ProbeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val wait = goAsync()
        val app = context.applicationContext
        Thread {
            val key = intent.getStringExtra("key")
            val said = try {
                val data = Wearable.getDataClient(app)
                when (intent.getStringExtra("do")) {
                    "clear" -> read(app).forEach { Tasks.await(data.deleteDataItems(it.uri), 20, TimeUnit.SECONDS) }
                    "old" -> put(app, "/hf/watch") { putInt("code", 90); putString("name", "1.9"); putLong("ts", 1) }
                    "token" -> put(app, "/hf/token") { putString("token", "from-phone"); putLong("ts", System.currentTimeMillis()) }
                }
                "me=${Tasks.await(Wearable.getNodeClient(app).localNode, 20, TimeUnit.SECONDS).id} " + read(app).joinToString(" ") { "${it.uri} ${it.dataMap}" }
            } catch (e: Exception) {
                "$e"
            }
            Log.i("QaProbe", "$key $said")
            wait.finish()
        }.start()
    }

    private fun put(app: Context, path: String, fill: com.google.android.gms.wearable.DataMap.() -> Unit) {
        val request = PutDataMapRequest.create(path).apply { dataMap.fill() }.asPutDataRequest().setUrgent()
        Tasks.await(Wearable.getDataClient(app).putDataItem(request), 20, TimeUnit.SECONDS)
    }

    private fun read(app: Context): List<DataMapItem> {
        val items = Tasks.await(Wearable.getDataClient(app).dataItems, 20, TimeUnit.SECONDS)
        try {
            return items.map { DataMapItem.fromDataItem(it.freeze()) }
        } finally {
            items.release()
        }
    }
}
