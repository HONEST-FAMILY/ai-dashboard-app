package com.honestfamily.dashboard.wear

import android.content.Context
import android.net.Uri
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import java.util.concurrent.TimeUnit

object WatchVersion {
    private const val PATH = "/hf/watch"
    private const val WAIT_S = 10L

    fun tell(context: Context) {
        try {
            val data = Wearable.getDataClient(context)
            val me = Tasks.await(Wearable.getNodeClient(context).localNode, WAIT_S, TimeUnit.SECONDS).id
            val mine = Uri.Builder().scheme(PutDataRequest.WEAR_URI_SCHEME).authority(me).path(PATH).build()
            val told = Tasks.await(data.getDataItem(mine), WAIT_S, TimeUnit.SECONDS)?.let { DataMapItem.fromDataItem(it).dataMap }
            if (told != null && told.getInt("code") == BuildConfig.VERSION_CODE && told.getString("name") == BuildConfig.VERSION_NAME) return
            val request = PutDataMapRequest.create(PATH).apply {
                dataMap.putInt("code", BuildConfig.VERSION_CODE)
                dataMap.putString("name", BuildConfig.VERSION_NAME)
                dataMap.putLong("ts", System.currentTimeMillis())
            }.asPutDataRequest().setUrgent()
            Tasks.await(data.putDataItem(request), WAIT_S, TimeUnit.SECONDS)
        } catch (e: Exception) {
        }
    }
}
