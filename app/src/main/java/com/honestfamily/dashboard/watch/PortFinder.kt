package com.honestfamily.dashboard.watch

import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.channels.SelectionKey
import java.nio.channels.Selector
import java.nio.channels.SocketChannel

class PortFinder(
    private val address: InetAddress,
    private val bind: (Socket) -> Unit = {},
    private val stopped: () -> Boolean = { false }
) {
    fun <T : Any> find(ports: IntRange = PORTS, limit: Long = 25_000, test: (Int) -> T?): T? {
        val end = System.nanoTime() + limit * 1_000_000
        val rest = ports.iterator()
        val open = HashMap<SelectionKey, Long>()
        val heard = ArrayDeque<Int>()
        Selector.open().use { selector ->
            try {
                while ((rest.hasNext() || open.isNotEmpty()) && System.nanoTime() < end && !stopped()) {
                    while (rest.hasNext() && open.size < AT_ONCE) knock(selector, rest.nextInt(), heard)?.let { open[it] = System.nanoTime() }
                    while (heard.isNotEmpty()) test(heard.removeFirst())?.let { return it }
                    selector.select(50)
                    val answered = selector.selectedKeys().toList()
                    selector.selectedKeys().clear()
                    for (key in answered) {
                        open.remove(key)
                        val port = key.attachment() as Int
                        if (listens(key)) test(port)?.let { return it }
                    }
                    val old = System.nanoTime() - PATIENCE
                    open.entries.filter { it.value < old }.forEach { (key, _) ->
                        open.remove(key)
                        shut(key)
                    }
                }
            } finally {
                open.keys.forEach { shut(it) }
            }
        }
        return null
    }

    private fun knock(selector: Selector, port: Int, heard: ArrayDeque<Int>): SelectionKey? {
        val channel = SocketChannel.open()
        return try {
            channel.configureBlocking(false)
            bind(channel.socket())
            if (channel.connect(InetSocketAddress(address, port))) {
                heard.add(port)
                channel.close()
                null
            } else {
                channel.register(selector, SelectionKey.OP_CONNECT, port)
            }
        } catch (e: IOException) {
            channel.close()
            null
        }
    }

    private fun listens(key: SelectionKey): Boolean {
        val channel = key.channel() as SocketChannel
        return try {
            channel.finishConnect()
        } catch (e: IOException) {
            false
        } finally {
            shut(key)
        }
    }

    private fun shut(key: SelectionKey) {
        try {
            key.channel().close()
        } catch (e: IOException) {
        }
    }

    companion object {
        val PORTS = 32768..60999
        private const val AT_ONCE = 160
        private const val PATIENCE = 1_500_000_000L
    }
}
