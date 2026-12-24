package com.honestfamily.dashboard.wear

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import java.util.concurrent.TimeUnit

class TokenListenerService : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) {
        for (event in events) {
            if (event.type != DataEvent.TYPE_CHANGED) continue
            if (event.dataItem.uri.path != PATH_TOKEN) continue
            val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
            val token = dataMap.getString("token")
            if (!token.isNullOrBlank()) WatchStore.saveSynced(this, token)
            WatchVersion.tell(this)
        }
    }

    companion object {
        const val PATH_TOKEN = "/hf/token"

        fun readSyncedToken(context: Context) {
            try {
                val buffer = Tasks.await(Wearable.getDataClient(context).dataItems, 10, TimeUnit.SECONDS)
                try {
                    for (di in buffer) {
                        if (di.uri.path == PATH_TOKEN) {
                            val t = DataMapItem.fromDataItem(di).dataMap.getString("token")
                            if (!t.isNullOrBlank()) WatchStore.saveSynced(context, t)
                        }
                    }
                } finally {
                    buffer.release()
                }
            } catch (e: Exception) {
            }
        }
    }
}
