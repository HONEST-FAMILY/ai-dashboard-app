package com.honestfamily.dashboard.voice

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.PowerManager

object Net {
    fun kind(context: Context): String {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val now = manager.activeNetwork?.let { manager.getNetworkCapabilities(it) }
        return when {
            now == null -> "none"
            now.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            now.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cell"
            else -> "other"
        }
    }

    fun idle(context: Context): Boolean {
        val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return power.isDeviceIdleMode || (Build.VERSION.SDK_INT >= 33 && power.isDeviceLightIdleMode)
    }
}
