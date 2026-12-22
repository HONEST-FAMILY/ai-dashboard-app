package com.honestfamily.dashboard.watch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class WatchSpotTest {
    private fun at(text: String): InetAddress = InetAddress.getByName(text)

    @Test
    fun plainAddressIsPreferred() {
        val found = listOf(at("fe80::1"), at("2001:db8::5"), at("192.168.0.12"))
        assertEquals(at("192.168.0.12"), WatchSpot.best(found))
        assertEquals(at("2001:db8::5"), WatchSpot.best(found.take(2)))
        assertNull(WatchSpot.best(emptyList()))
    }

    @Test
    fun thePhoneItselfIsNotTheWatch() {
        val phone = WatchSpot("adb-phone", at("192.168.0.3"), 40000)
        val watch = WatchSpot("adb-watch", at("192.168.0.12"), 40001)
        assertEquals(watch, WatchSpot.pick(listOf(watch, phone), setOf(at("192.168.0.3"))))
        assertEquals(phone, WatchSpot.pick(listOf(phone), setOf(at("192.168.0.3"))))
        assertNull(WatchSpot.pick(emptyList(), emptySet()))
    }

    @Test
    fun theSameWatchIsFoundUnderACopiedName() {
        val old = WatchSpot("adb-R5-abcdef", at("192.168.0.12"), 40001)
        val copy = WatchSpot("adb-R5-abcdef (2)", at("192.168.0.13"), 40002)
        val other = WatchSpot("adb-R5-abcdefgh", at("192.168.0.14"), 40003)
        assertEquals(listOf(copy, old), WatchSpot.named(listOf(old, other, copy), "adb-R5-abcdef"))
        assertEquals(listOf(copy), WatchSpot.named(listOf(copy, other), "adb-R5-abcdef"))
        assertTrue(WatchSpot.named(listOf(other), "adb-R5-abcdef").isEmpty())
    }

    @Test
    fun theNewestOtherDeviceComesFirst() {
        val phone = WatchSpot("adb-phone", at("192.168.0.3"), 40000)
        val first = WatchSpot("adb-first", at("192.168.0.12"), 40001)
        val second = WatchSpot("adb-second", at("192.168.0.13"), 40002)
        assertEquals(listOf(second, first), WatchSpot.others(listOf(first, phone, second), setOf(at("192.168.0.3"))))
        assertEquals(second, WatchSpot.pick(listOf(first, phone, second), setOf(at("192.168.0.3"))))
    }

    @Test
    fun sameNetworkFollowsTheMask() {
        assertTrue(WatchSpot.sameNetwork(at("192.168.0.3"), 24, at("192.168.0.200")))
        assertFalse(WatchSpot.sameNetwork(at("192.168.0.3"), 24, at("192.168.1.3")))
        assertTrue(WatchSpot.sameNetwork(at("172.30.1.9"), 22, at("172.30.3.9")))
        assertFalse(WatchSpot.sameNetwork(at("172.30.1.9"), 22, at("172.30.4.9")))
    }

    @Test
    fun onlyWholeAddressesAndPortsAreTaken() {
        assertEquals(at("192.168.0.12"), WatchSpot.address(" 192.168.0.12 "))
        for (wrong in listOf("", "192.168.0.", "192.168.0", "192.168.0.256", "192.168.0.12:3", "a.b.c.d")) assertNull(wrong, WatchSpot.address(wrong))
        assertEquals(37413, WatchSpot.port("37413"))
        for (wrong in listOf("", "0", "65536", "3x")) assertNull(wrong, WatchSpot.port(wrong))
    }
}
