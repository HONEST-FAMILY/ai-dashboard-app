package com.honestfamily.dashboard.watch

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import com.honestfamily.dashboard.Api
import com.honestfamily.dashboard.AppConfig
import com.honestfamily.dashboard.AppUpdate.Version
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object WatchApp {
    private const val PATH = "/hf/watch"
    private const val WAIT_S = 10L
    val SILENT = Version(100, "2.0")

    fun now(context: Context): Version? = try {
        val nodes = Tasks.await(Wearable.getNodeClient(context).connectedNodes, WAIT_S, TimeUnit.SECONDS).map { it.id }
        if (nodes.isEmpty()) null else pick(nodes, told(context)) { used(context) }
    } catch (e: Exception) {
        null
    }

    fun pick(nodes: List<String>, told: Map<String, Version>, used: () -> Boolean): Version? =
        nodes.mapNotNull { told[it] }.minByOrNull { it.code } ?: if (nodes.isNotEmpty() && used()) SILENT else null

    fun trains(body: String?): Boolean = try {
        !JSONObject(body!!).getJSONObject("data").getBoolean("setup_needed")
    } catch (e: Exception) {
        false
    }

    private fun told(context: Context): Map<String, Version> {
        val items = Tasks.await(Wearable.getDataClient(context).dataItems, WAIT_S, TimeUnit.SECONDS)
        try {
            return items.filter { it.uri.path == PATH }.associate {
                val map = DataMapItem.fromDataItem(it).dataMap
                it.uri.host.orEmpty() to Version(map.getInt("code"), map.getString("name").orEmpty())
            }
        } finally {
            items.release()
        }
    }

    private fun used(context: Context): Boolean {
        if ((KnownWatch.read(context)?.at ?: 0) > 0) return true
        return trains(Api.get("/fitness", AppConfig.widgetToken(context) ?: return false))
    }
}
