package com.honestfamily.dashboard.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MicSwitchTest {
    private enum class Gives { SOUND, ZEROS, NOTHING, REFUSES }

    private class Line : MicLine {
        override var refused = false
        override var startedAt = 0L
        override var blockAt = 0L
        override var soundAt = 0L
        override var sounds = 0
        override var route = Route.UNKNOWN
        var open = false

        fun begin() {
            open = true
            refused = false
            startedAt = 0
            blockAt = 0
            soundAt = 0
            sounds = 0
            route = Route.UNKNOWN
        }
    }

    private class World(val failed: MutableList<MicFail> = mutableListOf()) : MicHands {
        override val phone = Line()
        override val earphone = Line()
        override var link = Link.NONE
        var now = 1_000_000L
        var linkAfter = 300L
        var linkEnds = Link.READY
        var phoneGives: World.() -> Gives = { Gives.SOUND }
        var earphoneGives: World.() -> Gives = { Gives.SOUND }
        var phoneRoute: World.() -> Route = { Route.PHONE }
        var earphoneRoute: World.() -> Route = { Route.EARPHONE }
        val switch = MicSwitch(this) { failed.add(it) }
        var wish = MicWish(Mic.EARPHONE)
        var bad: MicWhy? = null
        var longestDeaf = 0L
        var links = 0
        private var askedAt = 0L
        private var phoneAt = 0L
        private var earphoneAt = 0L
        private var heardAt = now
        private var lookAt = now
        private var tick = 0

        override fun phoneOn() {
            if (!phone.open) {
                phone.begin()
                phoneAt = now
            }
        }

        override fun phoneOff() {
            phone.open = false
        }

        override fun earphoneOn() {
            if (!earphone.open) {
                earphone.begin()
                earphoneAt = now
            }
        }

        override fun earphoneOff() {
            earphone.open = false
        }

        override fun askLink() {
            links++
            askedAt = now
            link = Link.ASKING
        }

        override fun dropLink() {
            link = Link.NONE
        }

        fun run(ms: Long) {
            val until = now + ms
            while (now < until) {
                now += 40
                if (link == Link.ASKING && now - askedAt >= linkAfter) link = linkEnds
                if (++tick % 2 == 0) {
                    give(phone, phoneAt, phoneGives(this), phoneRoute(this), true)
                    give(earphone, earphoneAt, earphoneGives(this), earphoneRoute(this), switch.ready)
                }
                if (switch.step != MicSwitch.Step.OFF) longestDeaf = maxOf(longestDeaf, now - heardAt)
                if (now >= lookAt) look()
            }
        }

        fun look() {
            val next = switch.turn(wish, now, bad)
            lookAt = now + minOf(next ?: 60_000L, 60_000L)
        }

        fun want(next: MicWish) {
            wish = next
            look()
        }

        private fun give(line: Line, from: Long, gives: Gives, route: Route, used: Boolean) {
            if (!line.open || now - from < 120) return
            if (gives == Gives.REFUSES) {
                line.refused = true
                return
            }
            if (line.startedAt == 0L) line.startedAt = now
            if (gives == Gives.NOTHING) return
            line.blockAt = now
            line.route = route
            if (gives == Gives.ZEROS) return
            line.soundAt = now
            line.sounds++
            if (used) heardAt = now
        }
    }

    private fun World.settled() = run(12_000)

    private fun World.onPhone(why: MicWhy) {
        assertEquals(MicSwitch.Step.PHONE, switch.step)
        assertEquals(why, switch.why)
        assertTrue(phone.open)
        assertFalse(earphone.open)
        assertEquals(Link.NONE, link)
        assertEquals(why, failed.last().why)
    }

    @Test
    fun `both microphones together when the phone allows it`() {
        val world = World().apply { settled() }
        assertEquals(MicSwitch.Step.BOTH, world.switch.step)
        assertEquals(Mic.EARPHONE, world.switch.mic)
        assertNull(world.switch.why)
        assertTrue(world.phone.open && world.earphone.open)
        assertTrue(world.longestDeaf < 500)
    }

    @Test
    fun `the link never comes - the phone keeps hearing`() {
        val world = World().apply { linkAfter = Long.MAX_VALUE; settled() }
        world.onPhone(MicWhy.NO_LINK)
        assertTrue(world.longestDeaf < 500)
        assertTrue(world.failed.single().tookMs in 4_000..4_400)
    }

    @Test
    fun `the link is refused`() {
        val world = World().apply { linkEnds = Link.REFUSED; settled() }
        world.onPhone(MicWhy.REFUSED)
        assertTrue(world.longestDeaf < 500)
    }

    @Test
    fun `the earphone recording does not start`() {
        val world = World().apply { earphoneGives = { Gives.REFUSES }; settled() }
        world.onPhone(MicWhy.NO_START)
        assertTrue("deaf ${world.longestDeaf}", world.longestDeaf < 2_500)
    }

    @Test
    fun `the earphones give nothing but zeros`() {
        val world = World().apply { earphoneGives = { Gives.ZEROS }; settled() }
        world.onPhone(MicWhy.NO_SOUND)
        assertTrue("deaf ${world.longestDeaf}", world.longestDeaf < 2_600)
    }

    @Test
    fun `the earphone recording opens but stays empty`() {
        val world = World().apply { earphoneGives = { Gives.NOTHING }; settled() }
        world.onPhone(MicWhy.STALLED)
        assertTrue("deaf ${world.longestDeaf}", world.longestDeaf < 2_600)
    }

    @Test
    fun `the second recording is quietly taken from the phone microphone`() {
        val world = World().apply { earphoneRoute = { Route.PHONE }; settled() }
        world.onPhone(MicWhy.WRONG_MIC)
        assertTrue("deaf ${world.longestDeaf}", world.longestDeaf < 2_600)
    }

    @Test
    fun `a phone that opens the earphones only when they are alone`() {
        val world = World().apply {
            earphoneGives = { if (phone.open) Gives.ZEROS else Gives.SOUND }
            settled()
        }
        assertEquals(MicSwitch.Step.ALONE, world.switch.step)
        assertFalse(world.phone.open)
        assertTrue("deaf ${world.longestDeaf}", world.longestDeaf < 1_500)
        assertTrue(world.failed.isEmpty())
    }

    @Test
    fun `when both recordings share the earphones only one is kept`() {
        val world = World().apply {
            phoneRoute = { if (earphone.open) Route.EARPHONE else Route.PHONE }
            settled()
        }
        assertEquals(MicSwitch.Step.ALONE, world.switch.step)
        assertFalse(world.phone.open)
        assertTrue(world.longestDeaf < 500)
    }

    @Test
    fun `when the phone microphone goes silent next to the earphones it is closed`() {
        val world = World().apply {
            phoneGives = { if (switch.ready) Gives.ZEROS else Gives.SOUND }
            settled()
        }
        assertEquals(MicSwitch.Step.ALONE, world.switch.step)
        assertTrue(world.longestDeaf < 500)
    }

    @Test
    fun `asking for the link silences the phone - it goes back in time`() {
        val world = World().apply {
            linkAfter = Long.MAX_VALUE
            phoneGives = { if (link == Link.ASKING) Gives.ZEROS else Gives.SOUND }
            settled()
        }
        world.onPhone(MicWhy.NO_SOUND)
        assertTrue("deaf ${world.longestDeaf}", world.longestDeaf < 3_000)
    }

    @Test
    fun `earphones that stop while alone hand back to the phone within three seconds`() {
        listOf(Gives.NOTHING to MicWhy.STALLED, Gives.ZEROS to MicWhy.NO_SOUND, Gives.REFUSES to MicWhy.STALLED).forEach { (gives, why) ->
            var broken = false
            val world = World().apply {
                earphoneGives = { if (phone.open) Gives.ZEROS else if (broken) gives else Gives.SOUND }
                settled()
            }
            assertEquals(MicSwitch.Step.ALONE, world.switch.step)
            world.run(60_000)
            broken = true
            world.longestDeaf = 0
            world.run(5_000)
            world.onPhone(why)
            assertTrue("$gives deaf ${world.longestDeaf}", world.longestDeaf < 3_200)
        }
    }

    @Test
    fun `earphones that stop next to the phone cost nothing`() {
        var broken = false
        val world = World().apply {
            earphoneGives = { if (broken) Gives.NOTHING else Gives.SOUND }
            settled()
        }
        broken = true
        world.run(5_000)
        world.onPhone(MicWhy.STALLED)
        assertTrue(world.longestDeaf < 500)
    }

    @Test
    fun `the link breaks while listening`() {
        val world = World().apply { settled() }
        world.link = Link.NONE
        world.run(1_000)
        world.onPhone(MicWhy.LOST)
        assertTrue(world.longestDeaf < 500)
    }

    @Test
    fun `earphones judged too faint are left`() {
        val world = World().apply { settled() }
        world.bad = MicWhy.WEAK_SOUND
        world.run(1_000)
        world.onPhone(MicWhy.WEAK_SOUND)
    }

    @Test
    fun `each failure waits longer and new earphones start over`() {
        val world = World().apply { linkEnds = Link.REFUSED }
        world.run(50 * 60_000L)
        assertEquals(listOf(3L, 10L, 30L, 30L), world.failed.map { it.waitMs / 60_000 })
        assertEquals(4, world.links)
        world.switch.forgive()
        world.look()
        world.run(2_000)
        assertEquals(3L, world.failed.last().waitMs / 60_000)
        assertEquals(5, world.links)
    }

    @Test
    fun `ten good minutes forget earlier failures`() {
        val world = World().apply { linkEnds = Link.REFUSED }
        world.run(5_000)
        world.linkEnds = Link.READY
        world.run(4 * 60_000L)
        assertEquals(MicSwitch.Step.BOTH, world.switch.step)
        world.run(11 * 60_000L)
        world.link = Link.NONE
        world.run(1_000)
        assertEquals(3L, world.failed.last().waitMs / 60_000)
    }

    @Test
    fun `it does not try alone again for the same earphones`() {
        val world = World().apply { earphoneGives = { Gives.ZEROS } }
        world.run(6_000)
        assertTrue(world.longestDeaf > 1_000)
        world.longestDeaf = 0
        world.run(4 * 60_000L)
        assertEquals(2, world.failed.size)
        assertTrue("deaf ${world.longestDeaf}", world.longestDeaf < 500)
    }

    @Test
    fun `music or a lit screen gives the earphones back without a failure`() {
        val world = World().apply { settled() }
        world.want(MicWish(Mic.PHONE, MicWhy.MEDIA))
        assertEquals(MicSwitch.Step.PHONE, world.switch.step)
        assertEquals(MicWhy.MEDIA, world.switch.why)
        assertEquals(Link.NONE, world.link)
        assertFalse(world.earphone.open)
        assertTrue(world.failed.isEmpty())
        world.want(MicWish(Mic.EARPHONE))
        world.run(3_000)
        assertEquals(MicSwitch.Step.BOTH, world.switch.step)
    }

    @Test
    fun `a call closes both and it comes back after it`() {
        val world = World().apply { settled() }
        world.want(MicWish(Mic.OFF, MicWhy.CALL))
        assertEquals(MicSwitch.Step.OFF, world.switch.step)
        assertFalse(world.phone.open || world.earphone.open)
        assertEquals(Link.NONE, world.link)
        world.want(MicWish(Mic.EARPHONE))
        assertTrue(world.phone.open)
        world.run(4_000)
        assertEquals(MicSwitch.Step.BOTH, world.switch.step)
    }

    @Test
    fun `a talk keeps what works and does not start anything new`() {
        val ready = World().apply { settled() }
        ready.switch.hold(ready.now)
        assertEquals(MicSwitch.Step.BOTH, ready.switch.step)
        val asking = World().apply { linkAfter = Long.MAX_VALUE; run(1_500) }
        assertEquals(MicSwitch.Step.ASKING, asking.switch.step)
        assertNull(asking.switch.hold(asking.now))
        assertEquals(MicSwitch.Step.PHONE, asking.switch.step)
        assertTrue(asking.phone.open)
        assertTrue(asking.failed.isEmpty())
    }

    @Test
    fun `a talk by button opens the phone microphone even when listening is off`() {
        val world = World()
        world.want(MicWish(Mic.OFF))
        assertFalse(world.phone.open)
        assertNull(world.switch.hold(world.now))
        assertEquals(MicSwitch.Step.PHONE, world.switch.step)
        assertTrue(world.phone.open)
        assertTrue(world.failed.isEmpty())
    }

    @Test
    fun `earphones lost in the middle of a talk go back to the phone`() {
        val world = World().apply {
            earphoneGives = { if (phone.open) Gives.ZEROS else Gives.SOUND }
            settled()
        }
        world.link = Link.NONE
        world.switch.hold(world.now)
        world.onPhone(MicWhy.LOST)
    }
}
