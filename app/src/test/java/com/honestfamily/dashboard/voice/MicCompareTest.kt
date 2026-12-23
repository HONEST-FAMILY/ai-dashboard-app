package com.honestfamily.dashboard.voice

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MicCompareTest {
    private var now = 50_000L

    private fun MicCompare.hear(ms: Long, phone: Boolean, earphone: Boolean) {
        repeat((ms / 80).toInt()) {
            now += 80
            phone(now, phone)
            earphone(now, earphone)
        }
    }

    private fun MicCompare.call(phone: Boolean, earphone: Boolean) {
        hear(1_200, phone, earphone)
        if (phone) phoneHeardCall(now)
        if (earphone) earphoneHeardCall(now)
        hear(2_000, false, false)
    }

    @Test
    fun `both hear the call`() {
        val compare = MicCompare()
        compare.call(phone = true, earphone = true)
        assertFalse(compare.weak)
        assertTrue(compare.proven)
    }

    @Test
    fun `earphones without a voice are found at the first call`() {
        val compare = MicCompare()
        compare.call(phone = true, earphone = false)
        assertTrue(compare.weak)
    }

    @Test
    fun `earphones that hear speech but miss the word are not faulty`() {
        val compare = MicCompare()
        compare.hear(1_200, phone = true, earphone = true)
        compare.phoneHeardCall(now)
        compare.hear(2_000, phone = false, earphone = false)
        assertFalse(compare.weak)
    }

    @Test
    fun `earphones that worked before need two misses`() {
        val compare = MicCompare()
        compare.call(phone = true, earphone = true)
        compare.call(phone = true, earphone = false)
        assertFalse(compare.weak)
        compare.call(phone = true, earphone = false)
        assertTrue(compare.weak)
    }

    @Test
    fun `twenty seconds of talk that never reaches the earphones`() {
        val compare = MicCompare()
        compare.hear(15_000, phone = true, earphone = false)
        assertFalse(compare.weak)
        compare.hear(8_000, phone = true, earphone = false)
        assertTrue(compare.weak)
    }

    @Test
    fun `silence says nothing about the earphones`() {
        val compare = MicCompare()
        compare.hear(600_000, phone = false, earphone = false)
        assertFalse(compare.weak)
    }

    @Test
    fun `alone and close to dead for twenty seconds`() {
        val compare = MicCompare()
        repeat(300) {
            now += 80
            compare.alone(now, if (it == 200) 30.0 else 1.0)
        }
        assertFalse(compare.weak)
        repeat(300) {
            now += 80
            compare.alone(now, 1.0)
        }
        assertTrue(compare.weak)
        compare.reset()
        assertFalse(compare.weak)
    }
}
