package com.honestfamily.dashboard.watch

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.RequiresApi
import java.util.concurrent.Executor

class WatchFinder(private val context: Context, private val log: (String) -> Unit, private val changed: () -> Unit) {
    private var manager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val handler = Handler(Looper.getMainLooper())
    private val searches = ArrayList<Search>()

    @Volatile
    var pairing: List<WatchSpot> = emptyList()
        private set

    @Volatile
    var connect: List<WatchSpot> = emptyList()
        private set

    private val askAgain = object : Runnable {
        override fun run() {
            val stuck = searches.any { it.stuck }
            if (stuck) startOver()
            for (search in searches.filter { stuck || it.foundNothing }) {
                searches.remove(search)
                search.end()
                look(search.type, false)
            }
            handler.postDelayed(this, ASK_AGAIN)
        }
    }

    fun start() {
        if (searches.isNotEmpty()) return
        for (type in listOf(PAIRING, CONNECT)) look(type)
        if (Build.VERSION.SDK_INT < 34) handler.postDelayed(askAgain, ASK_AGAIN)
    }

    private fun startOver() {
        log("no answer about a found name, asking anew")
        if (Build.VERSION.SDK_INT >= 30) manager = context.createAttributionContext(null).getSystemService(Context.NSD_SERVICE) as? NsdManager
        pairing = emptyList()
        connect = emptyList()
        changed()
    }

    private fun look(type: String, first: Boolean = true) {
        val nsd = manager ?: return
        val search = Search(type, nsd, first)
        searches.add(search)
        try {
            nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, search)
        } catch (e: Exception) {
            log("search $type: $e")
            again(search)
        }
    }

    private fun again(search: Search) {
        handler.postDelayed({
            if (searches.remove(search)) look(search.type)
        }, 2_000)
    }

    fun stop() {
        handler.removeCallbacks(askAgain)
        val old = searches.toList()
        searches.clear()
        old.forEach { it.end() }
        pairing = emptyList()
        connect = emptyList()
    }

    private fun tell(search: Search) {
        val spots = search.spots.values.toList()
        if (search.type == PAIRING) pairing = spots else connect = spots
        changed()
    }

    private inner class Search(val type: String, private val nsd: NsdManager, private val first: Boolean) : NsdManager.DiscoveryListener {
        val spots = LinkedHashMap<String, WatchSpot>()
        private val waiting = ArrayDeque<NsdServiceInfo>()
        private val watchers = HashMap<String, Any>()
        private var askedAt = 0L
        private var ended = false
        val foundNothing: Boolean get() = spots.isEmpty() && waiting.isEmpty() && askedAt == 0L
        val stuck: Boolean get() = askedAt > 0 && SystemClock.elapsedRealtime() - askedAt > STUCK

        fun end() {
            ended = true
            try {
                nsd.stopServiceDiscovery(this)
            } catch (e: Exception) {
            }
            if (Build.VERSION.SDK_INT >= 34) watchers.values.forEach { forget(it) }
            watchers.clear()
        }

        override fun onDiscoveryStarted(serviceType: String) {
            if (first) log("search $type on")
        }

        override fun onDiscoveryStopped(serviceType: String) = Unit
        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
            log("search $type failed $errorCode")
            again(this)
        }

        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = log("search $type stop failed $errorCode")

        override fun onServiceFound(info: NsdServiceInfo) {
            handler.post {
                if (ended) return@post
                log("seen $type ${info.serviceName}")
                if (Build.VERSION.SDK_INT >= 34) {
                    follow(info)
                } else {
                    waiting.add(info)
                    askNext()
                }
            }
        }

        override fun onServiceLost(info: NsdServiceInfo) {
            handler.post {
                log("gone $type ${info.serviceName}")
                waiting.removeAll { it.serviceName == info.serviceName }
                if (Build.VERSION.SDK_INT >= 34) watchers.remove(info.serviceName)?.let { forget(it) }
                drop(info.serviceName)
            }
        }

        private fun put(info: NsdServiceInfo) {
            if (ended) return
            val name = info.serviceName ?: return
            val address = WatchSpot.best(addresses(info)) ?: return
            val model = info.attributes["name"]?.let { String(it, Charsets.UTF_8) }?.takeIf { it.isNotBlank() }
            val spot = WatchSpot(name, address, info.port, model)
            if (spots[name] == spot) return
            log("found $type $name ${address.hostAddress}:${info.port} ${model.orEmpty()}")
            spots.remove(name)
            spots[name] = spot
            tell(this)
        }

        private fun drop(name: String) {
            if (!ended && spots.remove(name) != null) tell(this)
        }

        @Suppress("DEPRECATION")
        private fun addresses(info: NsdServiceInfo) =
            if (Build.VERSION.SDK_INT >= 34) info.hostAddresses else listOfNotNull(info.host)

        @RequiresApi(34)
        private fun follow(info: NsdServiceInfo) {
            val name = info.serviceName
            if (name in watchers) return
            val watcher = object : NsdManager.ServiceInfoCallback {
                override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {
                    log("follow $name failed $errorCode")
                    watchers.remove(name)
                    handler.postDelayed({ if (!ended) follow(info) }, 2_000)
                }

                override fun onServiceUpdated(serviceInfo: NsdServiceInfo) = put(serviceInfo)
                override fun onServiceInfoCallbackUnregistered() = Unit
                override fun onServiceLost() = drop(name)
            }
            watchers[name] = watcher
            try {
                nsd.registerServiceInfoCallback(info, Executor { handler.post(it) }, watcher)
            } catch (e: Exception) {
                log("follow $name: $e")
            }
        }

        @RequiresApi(34)
        private fun forget(watcher: Any) {
            try {
                nsd.unregisterServiceInfoCallback(watcher as NsdManager.ServiceInfoCallback)
            } catch (e: Exception) {
            }
        }

        @Suppress("DEPRECATION")
        private fun askNext() {
            if (askedAt > 0 || ended) return
            val info = waiting.removeFirstOrNull() ?: return
            askedAt = SystemClock.elapsedRealtime()
            nsd.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(failed: NsdServiceInfo, errorCode: Int) = answered {
                    if (errorCode == NsdManager.FAILURE_ALREADY_ACTIVE) waiting.add(info) else log("resolve ${info.serviceName} failed $errorCode")
                }

                override fun onServiceResolved(found: NsdServiceInfo) = answered { put(found) }
            })
        }

        private fun answered(work: () -> Unit) {
            handler.post {
                askedAt = 0
                work()
                handler.postDelayed({ askNext() }, 200)
            }
        }
    }

    companion object {
        const val PAIRING = "_adb-tls-pairing._tcp"
        const val CONNECT = "_adb-tls-connect._tcp"
        private const val ASK_AGAIN = 6_000L
        private const val STUCK = 5_000L
    }
}
