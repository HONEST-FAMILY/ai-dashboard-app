package com.honestfamily.dashboard.wear

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableStatusCodes
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

@SuppressLint("StaticFieldLeak")
object PhoneLine {
    const val HELPS = "hf_errand"
    private const val LOOK_MS = 2_000L
    private const val WAIT_MS = 21_000L
    private const val QUICK_MS = 5_500L

    @Volatile
    private var app: Context? = null

    fun open(context: Context) {
        app = context.applicationContext
    }

    fun unplugged(): Boolean = try {
        app!!.getSystemService(ConnectivityManager::class.java).activeNetwork == null
    } catch (e: Exception) {
        false
    }

    fun leans(): Boolean = try {
        val manager = app!!.getSystemService(ConnectivityManager::class.java)
        manager.getNetworkCapabilities(manager.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) != true
    } catch (e: Exception) {
        false
    }

    fun gap(): Gap = when {
        !unplugged() -> Gap.INTERNET
        !linked() -> Gap.PHONE
        app?.let { helper(it) } == null -> Gap.APP
        else -> Gap.INTERNET
    }

    private fun linked(): Boolean = try {
        Tasks.await(Wearable.getNodeClient(app!!).connectedNodes, LOOK_MS, TimeUnit.MILLISECONDS).isNotEmpty()
    } catch (e: Exception) {
        false
    }

    fun ask(method: String, path: String, token: String, body: JSONObject?, quick: Boolean): WatchApi.Reply? {
        val context = app ?: return null
        val phone = helper(context) ?: return null
        val nothing = WatchApi.Reply(-1, null, null)
        val once = body != null
        val errand = PhoneErrand.ask(method, path, token, System.getProperty("http.agent").orEmpty(), body?.toString(), quick)
        val data = try {
            Tasks.await(
                Wearable.getMessageClient(context).sendRequest(phone, PhoneErrand.PATH, errand),
                if (quick) QUICK_MS else WAIT_MS,
                TimeUnit.MILLISECONDS,
            )
        } catch (e: TimeoutException) {
            return if (quick || once) nothing else null
        } catch (e: Exception) {
            return if (once && !neverLeft(e)) nothing else null
        }
        val answer = PhoneErrand.read(data)
        return when (answer?.code) {
            PhoneErrand.NOWHERE -> null
            PhoneErrand.LOST, null -> if (once) nothing else null
            else -> WatchApi.reply(answer.code, answer.body)
        }
    }

    private fun neverLeft(e: Exception): Boolean =
        (e.cause as? ApiException)?.statusCode == WearableStatusCodes.TARGET_NODE_NOT_CONNECTED

    private fun helper(context: Context): String? = try {
        Tasks.await(Wearable.getCapabilityClient(context).getCapability(HELPS, CapabilityClient.FILTER_REACHABLE), LOOK_MS, TimeUnit.MILLISECONDS)
            .nodes.sortedByDescending { it.isNearby }.firstOrNull()?.id
    } catch (e: Exception) {
        null
    }
}
