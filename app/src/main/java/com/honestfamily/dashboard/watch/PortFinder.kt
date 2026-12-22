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
    var refused = 0
        private set
    var whole = false
        private set

    fun <T : Any> find(ports: Iterable<Int> = PORTS, limit: Long = 30_000, test: (Int) -> T?): T? {
        val start = System.nanoTime()
        val end = start + limit * 1_000_000
        var alive = false
        var rest: Iterator<Int> = ports.iterator()
        val open = HashMap<SelectionKey, Long>()
        val heard = ArrayDeque<Int>()
        val silent = ArrayList<Int>()
        refused = 0
        whole = false
        Selector.open().use { selector ->
            try {
                while (System.nanoTime() < end && !stopped()) {
                    if (!alive && refused == 0 && System.nanoTime() - start > SILENCE) break
                    if (!rest.hasNext() && open.isEmpty()) {
                        if (refused == 0 || silent.isEmpty()) {
                            whole = true
                            break
                        }
                        rest = silent.toList().iterator()
                        silent.clear()
                    }
                    while (rest.hasNext() && open.size < AT_ONCE) knock(selector, rest.next(), heard)?.let { open[it] = System.nanoTime() }
                    while (heard.isNotEmpty()) test(heard.removeFirst())?.let { return it }
                    selector.select(50)
                    val answered = selector.selectedKeys().toList()
                    selector.selectedKeys().clear()
                    for (key in answered) {
                        open.remove(key)
                        val port = key.attachment() as Int
                        if (listens(key)) {
                            alive = true
                            test(port)?.let { return it }
                        }
                    }
                    val old = System.nanoTime() - PATIENCE
                    open.entries.filter { it.value < old }.forEach { (key, _) ->
                        open.remove(key)
                        silent.add(key.attachment() as Int)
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
            count(e)
            channel.close()
            null
        }
    }

    private fun listens(key: SelectionKey): Boolean {
        val channel = key.channel() as SocketChannel
        return try {
            channel.finishConnect()
        } catch (e: IOException) {
            count(e)
            false
        } finally {
            shut(key)
        }
    }

    private fun count(e: IOException) {
        if (e.message.orEmpty().contains("refused", true)) refused++
    }

    private fun shut(key: SelectionKey) {
        try {
            key.channel().close()
        } catch (e: IOException) {
        }
    }

    companion object {
        val PORTS = 32769..60999 step 2
        private const val AT_ONCE = 160
        private const val PATIENCE = 1_500_000_000L
        private const val SILENCE = 6_000_000_000L
    }
}
