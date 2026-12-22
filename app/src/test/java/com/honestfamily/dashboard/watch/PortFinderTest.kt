package com.honestfamily.dashboard.watch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        val finder = PortFinder(here)
        assertNull(finder.find(closed..closed) { it })
        assertTrue(finder.whole)
        assertEquals(1, finder.refused)
    }

    @Test
    fun aSilentAddressIsGivenUpEarly() {
        val start = System.nanoTime()
        val finder = PortFinder(InetAddress.getByName("192.0.2.1"))
        assertNull(finder.find { it })
        assertFalse(finder.whole && finder.refused > 0)
        assertTrue(System.nanoTime() - start < 12_000_000_000)
    }

    @Test
    fun portsSeenOnRealWatchesComeEarly() {
        val first = PortFinder.PORTS.take(7_100)
        for (port in listOf(37413, 40799, 32961, 44999)) assertTrue("$port", port in first)
    }

    @Test
    fun stopsWhenTold() {
        val start = System.nanoTime()
        assertNull(PortFinder(here, stopped = { true }).find(PortFinder.PORTS) { null })
        assertTrue(System.nanoTime() - start < 2_000_000_000)
    }
}
