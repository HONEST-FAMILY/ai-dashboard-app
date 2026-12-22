package com.honestfamily.dashboard.watch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket

class PortFinderTest {
    private val here = InetAddress.getByName("127.0.0.1")

    @Test
    fun theRightOneOfTwoOpenPortsIsFound() {
        ServerSocket(0, 5, here).use { wrong ->
            ServerSocket(0, 5, here).use { right ->
                val ports = minOf(wrong.localPort, right.localPort) - 20..maxOf(wrong.localPort, right.localPort) + 20
                val tried = ArrayList<Int>()
                val found = PortFinder(here).find(ports) { port ->
                    tried.add(port)
                    port.takeIf { it == right.localPort }
                }
                assertEquals(right.localPort, found)
                assertTrue(right.localPort in tried)
            }
        }
    }

    @Test
    fun nothingOpenEndsWithoutAnAnswer() {
        val closed = ServerSocket(0, 5, here).use { it.localPort }
        assertNull(PortFinder(here).find(closed..closed) { it })
    }

    @Test
    fun stopsWhenTold() {
        val start = System.nanoTime()
        assertNull(PortFinder(here, stopped = { true }).find(PortFinder.PORTS) { null })
        assertTrue(System.nanoTime() - start < 2_000_000_000)
    }
}
