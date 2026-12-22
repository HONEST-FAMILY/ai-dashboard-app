package com.honestfamily.dashboard.watch

import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class PairingCipher(material: ByteArray) {
    private val key = SecretKeySpec(stretch(material), "AES")
    private var sealed = 0L
    private var opened = 0L

    fun seal(plain: ByteArray): ByteArray = cipher(Cipher.ENCRYPT_MODE, sealed++).doFinal(plain)

    fun open(secret: ByteArray): ByteArray = cipher(Cipher.DECRYPT_MODE, opened++).doFinal(secret)

    private fun cipher(mode: Int, count: Long): Cipher {
        val nonce = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).putLong(count).array()
        return Cipher.getInstance("AES/GCM/NoPadding").apply { init(mode, key, GCMParameterSpec(128, nonce)) }
    }

    private fun stretch(material: ByteArray): ByteArray {
        val first = mac(ByteArray(32), material)
        return mac(first, LABEL + 1).copyOf(16)
    }

    private fun mac(key: ByteArray, data: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(data)

    companion object {
        private val LABEL = "adb pairing_auth aes-128-gcm key".toByteArray(Charsets.US_ASCII)
    }
}
