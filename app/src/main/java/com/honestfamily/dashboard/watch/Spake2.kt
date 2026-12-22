package com.honestfamily.dashboard.watch

import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.SecureRandom

class Spake2(private val phone: Boolean, password: ByteArray, seed: ByteArray = seed()) {
    private val hash = MessageDigest.getInstance("SHA-512").digest(password)
    private val mask = wholeTimesEight(EdwardsCurve.number(hash).mod(EdwardsCurve.ORDER))
    private val secret = EdwardsCurve.number(seed).mod(EdwardsCurve.ORDER).shiftLeft(3)

    val message: ByteArray = EdwardsCurve.encode(
        EdwardsCurve.add(
            EdwardsCurve.multiply(secret, EdwardsCurve.BASE),
            EdwardsCurve.multiply(mask, if (phone) PHONE_POINT else WATCH_POINT)
        )
    )

    fun key(theirs: ByteArray): ByteArray? {
        val masked = EdwardsCurve.decode(theirs) ?: return null
        val hidden = EdwardsCurve.multiply(mask, if (phone) WATCH_POINT else PHONE_POINT)
        val shared = EdwardsCurve.multiply(secret, EdwardsCurve.add(masked, EdwardsCurve.negate(hidden)))
        val digest = MessageDigest.getInstance("SHA-512")
        val parts = listOf(
            PHONE_NAME,
            WATCH_NAME,
            if (phone) message else theirs,
            if (phone) theirs else message,
            EdwardsCurve.encode(shared),
            hash
        )
        for (part in parts) {
            digest.update(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(part.size.toLong()).array())
            digest.update(part)
        }
        return digest.digest()
    }

    companion object {
        private val PHONE_POINT = EdwardsCurve.point("5ada7e4bf6ddd9adb6626d32131c6b5c51a1e347a3478f53cfcf441b88eed12e")
        private val WATCH_POINT = EdwardsCurve.point("10e3df0ae37d8e7a99b5fe74b44672103dbddcbd06af680d71329a11693bc778")
        private val PHONE_NAME = "adb pair client\u0000".toByteArray(Charsets.US_ASCII)
        private val WATCH_NAME = "adb pair server\u0000".toByteArray(Charsets.US_ASCII)
        private val EIGHT = BigInteger.valueOf(8)

        private fun seed(): ByteArray = ByteArray(64).also { SecureRandom().nextBytes(it) }

        private fun wholeTimesEight(value: BigInteger): BigInteger {
            var whole = value
            while (whole.mod(EIGHT).signum() != 0) whole = whole.add(EdwardsCurve.ORDER)
            return whole
        }
    }
}
