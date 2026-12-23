package com.honestfamily.dashboard.watch

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.net.InetAddress
import java.net.Socket
import kotlin.random.Random

class WatchLinkTest {
    private val watch = FakeWatch("482913")
    private val key = AdbKey.create()

    @After
    fun off() = watch.close()

    private fun socket(port: Int) = Socket(InetAddress.getLoopbackAddress(), port).apply { soTimeout = 5000 }
    private fun pair(code: String, port: Int = watch.pairingPort) =
        AdbPairing(key, "AI-Dashboard@test") { FakeWatch.BOND }.pair(socket(port), code)

    private fun trouble(work: () -> Unit) = assertThrows(TroubleException::class.java) { work() }.trouble

    @Test
    fun pairThenTalkThenInstall() {
        assertEquals(FakeWatch.NAME, pair("482913"))
        AdbConnection.open(socket(watch.connectPort), key).use { adb ->
            assertEquals("SM-R960", adb.model)
            watch.answers["settings get global device_name"] = "Galaxy Watch6 (AB12)\n"
            watch.answers["cmd package has-feature"] = "true\n"
            watch.answers["cmd package list packages"] = "package:com.honestfamily.dashboard versionCode:99\n"
            val talk = WatchTalk(adb)
            assertTrue(talk.isWatch)
            assertEquals("Galaxy Watch6 (AB12)", talk.name())
            assertEquals(99L, talk.installedVersion())
            val app = Random(7).nextBytes(700_001)
            val steps = mutableListOf<Long>()
            assertNull(talk.install(app.size.toLong(), ByteArrayInputStream(app)) { steps.add(it) })
            assertArrayEquals(app, watch.installed)
            assertEquals(app.size.toLong(), steps.last())
            assertEquals(steps.sorted(), steps)
            assertTrue(watch.asked.contains("cmd package install -r -S 700001"))
        }
    }

    @Test
    fun wrongCodeIsToldApartAndCanBeTriedAgain() {
        assertEquals(Trouble.WRONG_CODE, trouble { pair("482914") })
        assertTrue(watch.known.isEmpty())
        assertEquals(FakeWatch.NAME, pair("482913"))
    }

    @Test
    fun watchThatDoesNotKnowThePhoneSaysSo() {
        assertEquals(Trouble.FORGOTTEN, trouble { AdbConnection.open(socket(watch.connectPort), key) })
    }

    @Test
    fun keyWrittenDownLateIsTriedAgain() {
        watch.writesKeyAfter = 1_000
        pair("482913")
        val tries = mutableListOf<Socket>()
        AdbConnection.open(key, 15_000) { socket(watch.connectPort).also(tries::add) }.use { assertEquals("SM-R960", it.model) }
        assertTrue("${tries.size} tries", tries.size in 2..4)
        assertEquals(tries.size - 1, watch.refused.get())
        assertTrue(tries.all { it.isClosed })
    }

    @Test
    fun waitingForTheKeyHasAnEnd() {
        val tries = mutableListOf<Socket>()
        assertEquals(Trouble.FORGOTTEN, trouble { AdbConnection.open(key, 1_000) { socket(watch.connectPort).also(tries::add) } })
        assertTrue("${tries.size} tries", tries.size in 2..4)
        assertTrue(tries.all { it.isClosed })
    }

    @Test
    fun withoutAFreshPairingThereIsOneTry() {
        val tries = mutableListOf<Socket>()
        assertEquals(Trouble.FORGOTTEN, trouble { AdbConnection.open(key, -86_400_000) { socket(watch.connectPort).also(tries::add) } })
        assertTrue(tries.single().isClosed)
    }

    @Test
    fun leavingEndsTheTries() {
        val tries = mutableListOf<Socket>()
        assertThrows(IllegalStateException::class.java) {
            AdbConnection.open(key, 60_000) {
                check(tries.size < 2)
                socket(watch.connectPort).also(tries::add)
            }
        }
        assertEquals(2, tries.size)
        assertTrue(tries.all { it.isClosed })
    }

    @Test
    fun portsMixedUpAreToldApart() {
        assertEquals(Trouble.WRONG_ADDRESS, trouble { pair("482913", watch.connectPort) })
        assertEquals(Trouble.WRONG_ADDRESS, trouble { AdbConnection.open(socket(watch.pairingPort), key) })
    }

    @Test
    fun watchThatRefusesHalfwayStopsTheSending() {
        pair("482913")
        watch.stopAfter = 300_000
        watch.installAnswer = "Failure [INSTALL_FAILED_INSUFFICIENT_STORAGE: Failed to override installation location]\n"
        AdbConnection.open(socket(watch.connectPort), key).use { adb ->
            val app = ByteArray(2_000_000)
            var sent = 0L
            assertEquals(Trouble.NO_ROOM, WatchTalk(adb).install(app.size.toLong(), ByteArrayInputStream(app)) { sent = it })
            assertTrue(sent < app.size)
            assertEquals("", adb.run("true"))
        }
    }

    @Test
    fun appIsOpenedByNameOrByItsFirstScreen() {
        pair("482913")
        AdbConnection.open(socket(watch.connectPort), key).use { adb ->
            val talk = WatchTalk(adb)
            watch.answers["am start -n com.honestfamily.dashboard/com.honestfamily.dashboard.wear.WorkoutActivity"] = "Starting: Intent { cmp=x }\n"
            assertTrue(talk.openApp())
            watch.answers["am start -n com.honestfamily.dashboard/com.honestfamily.dashboard.wear.WorkoutActivity"] = "Starting: Intent { cmp=x }\nError type 3\n"
            watch.answers["cmd package resolve-activity"] = "priority=0 preferredOrder=0\ncom.honestfamily.dashboard/.wear.WatchActivity\n"
            watch.answers["am start -n com.honestfamily.dashboard/.wear.WatchActivity"] = "Starting: Intent { cmp=y }\n"
            assertTrue(talk.openApp())
            watch.answers["cmd package resolve-activity"] = "No activity found\n"
            assertFalse(talk.openApp())
        }
    }
}
