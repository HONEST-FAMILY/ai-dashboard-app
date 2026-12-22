package com.honestfamily.dashboard.watch

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import java.io.IOException
import java.net.ConnectException
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket

class WatchNetwork(context: Context, private val log: (String) -> Unit) {
    private class Own(val address: InetAddress, val bits: Int)

    private val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    val ready: Boolean get() = own().isNotEmpty()

    val addresses: Set<InetAddress> get() = own().map { it.address }.toSet()

    val prefix: String
        get() = own().firstOrNull()?.takeIf { it.bits >= 24 }?.address?.hostAddress?.substringBeforeLast('.')?.plus(".").orEmpty()

    fun open(address: InetAddress, port: Int, whenRefused: Trouble, wait: Int = ANSWER_WAIT): Socket {
        val socket = Socket()
        bind(socket)
        try {
            socket.connect(InetSocketAddress(address, port), minOf(wait, CONNECT_WAIT))
            socket.tcpNoDelay = true
            socket.soTimeout = wait
            endWhenSilent(socket)
            return socket
        } catch (e: IOException) {
            socket.close()
            val refused = e is ConnectException && REFUSED.any { e.message.orEmpty().contains(it, true) }
            throw TroubleException(if (refused) whenRefused else away(address), "$address:$port ${e.message}", e)
        }
    }

    fun bind(socket: Socket) {
        try {
            wifi()?.bindSocket(socket)
        } catch (e: IOException) {
        }
    }

    private fun endWhenSilent(socket: Socket) {
        try {
            socket.keepAlive = true
            ParcelFileDescriptor.fromSocket(socket).use { line ->
                for ((option, value) in SILENCE) Os.setsockoptInt(line.fileDescriptor, OsConstants.IPPROTO_TCP, option, value)
            }
        } catch (e: Exception) {
            log("silence is not noticed: $e")
        }
    }

    fun away(address: InetAddress): Trouble = when {
        !ready -> Trouble.NO_WIFI
        !near(address) -> Trouble.OTHER_WIFI
        else -> Trouble.NO_ANSWER
    }

    fun near(address: InetAddress): Boolean = own().any { WatchSpot.sameNetwork(it.address, it.bits, address) }

    fun throughVpn(address: InetAddress): Boolean {
        val mine = addresses
        if (mine.isEmpty() || !vpn()) return false
        return try {
            DatagramSocket().use { probe ->
                try {
                    wifi()?.bindSocket(probe)
                } catch (e: IOException) {
                }
                probe.connect(address, 9)
                probe.localAddress !in mine
            }
        } catch (e: IOException) {
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun vpn(): Boolean = connectivity.allNetworks.any {
        connectivity.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
    }

    @Suppress("DEPRECATION")
    private fun wifi(): Network? = connectivity.allNetworks.firstOrNull {
        val able = connectivity.getNetworkCapabilities(it)
        able?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true && !able.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    }

    private fun own(): List<Own> {
        val joined = wifi()?.let { connectivity.getLinkProperties(it) }?.linkAddresses.orEmpty()
            .filter { it.address is Inet4Address }
            .map { Own(it.address, it.prefixLength) }
        return joined.ifEmpty { shared() }
    }

    private fun shared(): List<Own> = try {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback && SHARED_NAMES.containsMatchIn(it.name) }
            .flatMap { it.interfaceAddresses }
            .filter { it.address is Inet4Address && it.address.isSiteLocalAddress }
            .map { Own(it.address, it.networkPrefixLength.toInt()) }
    } catch (e: IOException) {
        emptyList()
    }

    companion object {
        private const val CONNECT_WAIT = 8_000
        private const val ANSWER_WAIT = 12_000
        private const val KEEP_IDLE = 4
        private const val KEEP_BETWEEN = 5
        private val SILENCE = mapOf(KEEP_IDLE to 10, KEEP_BETWEEN to 5, OsConstants.TCP_USER_TIMEOUT to 20_000)
        private val REFUSED = listOf("ECONNREFUSED", "refused")
        private val SHARED_NAMES = Regex("^(swlan|wlan|ap|softap)")
    }
}
