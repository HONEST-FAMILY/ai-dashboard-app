package com.honestfamily.dashboard.watch

import java.net.Inet4Address
import java.net.InetAddress

data class WatchSpot(
    val service: String,
    val address: InetAddress,
    val port: Int,
    val model: String? = null
) {
    companion object {
        fun best(addresses: List<InetAddress>): InetAddress? =
            addresses.filterIsInstance<Inet4Address>().firstOrNull { !it.isLoopbackAddress }
                ?: addresses.firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                ?: addresses.firstOrNull()

        fun pick(spots: Collection<WatchSpot>, own: Set<InetAddress>): WatchSpot? =
            others(spots, own).firstOrNull() ?: spots.lastOrNull()

        fun others(spots: Collection<WatchSpot>, own: Set<InetAddress>): List<WatchSpot> =
            spots.filter { it.address !in own }.reversed()

        fun named(spots: Collection<WatchSpot>, service: String): List<WatchSpot> =
            spots.filter { it.service == service || it.service.startsWith("$service (") }.reversed()

        fun sameNetwork(phone: InetAddress, bits: Int, other: InetAddress): Boolean {
            val mine = phone.address
            val theirs = other.address
            if (mine.size != theirs.size) return true
            return (0 until bits.coerceIn(0, mine.size * 8)).all { bit ->
                val shift = 7 - bit % 8
                (mine[bit / 8].toInt() shr shift and 1) == (theirs[bit / 8].toInt() shr shift and 1)
            }
        }

        fun address(text: String): InetAddress? {
            val parts = text.trim().split('.').map { it.toIntOrNull() ?: return null }
            if (parts.size != 4 || parts.any { it !in 0..255 }) return null
            return InetAddress.getByAddress(ByteArray(4) { parts[it].toByte() })
        }

        fun port(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in 1..65535 }
    }
}
