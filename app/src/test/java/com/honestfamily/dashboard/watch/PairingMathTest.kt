package com.honestfamily.dashboard.watch

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.math.BigInteger
import java.security.GeneralSecurityException
import java.security.MessageDigest

class PairingMathTest {
    private fun hex(raw: ByteArray) = raw.joinToString("") { "%02x".format(it) }
    private fun raw(hex: String) = ByteArray(hex.length / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    @Test
    fun curveMatchesPublishedValues() {
        assertEquals("c9a3f86aae465f0e56513864510f3997561fa2c9e85ea21dc2292309f3cd6022", hex(EdwardsCurve.encode(EdwardsCurve.multiply(BigInteger.TWO, EdwardsCurve.BASE))))
        val digest = MessageDigest.getInstance("SHA-512").digest(raw("9d61b19deffd5a60ba844af492ec2cc44449c5697b326919703bac031cae7f60"))
        val scalar = EdwardsCurve.number(digest.copyOf(32)).clearBit(0).clearBit(1).clearBit(2).clearBit(255).setBit(254)
        assertEquals("d75a980182b10ab7d54bfed3c964073a0ee172f3daa62325af021a68f707511a", hex(EdwardsCurve.encode(EdwardsCurve.multiply(scalar, EdwardsCurve.BASE))))
        assertEquals(hex(EdwardsCurve.encode(EdwardsCurve.ZERO)), hex(EdwardsCurve.encode(EdwardsCurve.multiply(EdwardsCurve.ORDER, EdwardsCurve.BASE))))
    }

    @Test
    fun pairingPointsAreTheOnesTheWatchUses() {
        val phone = EdwardsCurve.point("5ada7e4bf6ddd9adb6626d32131c6b5c51a1e347a3478f53cfcf441b88eed12e")
        assertEquals("31406539342727633121250288103050113562375374900226415211311216773867585644232", phone.x.toString())
        assertEquals("21177308356423958466833845032658859666296341766942662650232962324899758529114", phone.y.toString())
        val watch = EdwardsCurve.point("10e3df0ae37d8e7a99b5fe74b44672103dbddcbd06af680d71329a11693bc778")
        assertEquals("49918732221787544735331783592030787422991506689877079631459872391322455579424", watch.x.toString())
        assertEquals("54629554431565467720832445949441049581317094546788069926228343916274969994000", watch.y.toString())
    }

    @Test
    fun bothSidesGetTheSameKeyOnlyWithTheSameCode() {
        repeat(5) {
            val phone = Spake2(true, "123456".toByteArray())
            val watch = Spake2(false, "123456".toByteArray())
            assertArrayEquals(phone.key(watch.message), watch.key(phone.message))
            val other = Spake2(false, "123457".toByteArray())
            assertFalse(phone.key(other.message).contentEquals(other.key(phone.message)))
        }
        assertNull(Spake2(true, "123456".toByteArray()).key(ByteArray(31)))
        assertNull(Spake2(true, "123456".toByteArray()).key(ByteArray(32).also { it[0] = 2 }))
    }

    @Test
    fun cipherOpensOnlyWhatWasSealedInOrder() {
        val here = PairingCipher(ByteArray(64) { 5 })
        val there = PairingCipher(ByteArray(64) { 5 })
        val one = here.seal("one".toByteArray())
        val two = here.seal("two".toByteArray())
        assertEquals("one", String(there.open(one)))
        assertEquals("two", String(there.open(two)))
        assertThrows(GeneralSecurityException::class.java) { there.open(one) }
        assertThrows(GeneralSecurityException::class.java) { PairingCipher(ByteArray(64) { 6 }).open(one) }
    }
}
