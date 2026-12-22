package com.honestfamily.dashboard.watch

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.RSAKeyGenParameterSpec
import java.security.spec.RSAPublicKeySpec
import java.util.Base64

class AdbKey(val privateKey: PrivateKey, val publicKey: RSAPublicKey) {
    val certificate: X509Certificate by lazy { ownCertificate() }

    fun line(owner: String): String =
        Base64.getEncoder().encodeToString(watchForm(publicKey)) + " " + owner.replace(Regex("[^A-Za-z0-9@._-]+"), "-")

    private fun ownCertificate(): X509Certificate {
        val rule = sequence(RULE_SHA256_RSA + NOTHING)
        val name = sequence(tagged(0x31, sequence(COMMON_NAME + tagged(0x0c, "AI Dashboard".toByteArray()))))
        val period = sequence(tagged(0x17, "200101000000Z".toByteArray()) + tagged(0x17, "491231235959Z".toByteArray()))
        val version = tagged(0xa0, tagged(0x02, byteArrayOf(2)))
        val number = tagged(0x02, byteArrayOf(1))
        val body = sequence(version + number + rule + name + period + name + publicKey.encoded)
        val signature = Signature.getInstance("SHA256withRSA").run {
            initSign(privateKey)
            update(body)
            sign()
        }
        val whole = sequence(body + rule + tagged(0x03, byteArrayOf(0) + signature))
        return CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(whole)) as X509Certificate
    }

    companion object {
        private const val WORDS = 64
        private const val FILE = "phone_key"
        private val NOTHING = byteArrayOf(0x05, 0x00)
        private val COMMON_NAME = byteArrayOf(0x06, 0x03, 0x55, 0x04, 0x03)
        private val RULE_SHA256_RSA = byteArrayOf(
            0x06, 0x09, 0x2a, 0x86.toByte(), 0x48, 0x86.toByte(), 0xf7.toByte(), 0x0d, 0x01, 0x01, 0x0b
        )

        fun create(): AdbKey {
            val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(RSAKeyGenParameterSpec(WORDS * 32, RSAKeyGenParameterSpec.F4)) }.generateKeyPair()
            return AdbKey(pair.private, pair.public as RSAPublicKey)
        }

        @Synchronized
        fun load(folder: File): AdbKey {
            val file = File(folder, FILE)
            read(file)?.let { return it }
            val key = create()
            folder.mkdirs()
            val fresh = File(folder, "$FILE.new")
            fresh.writeBytes(key.privateKey.encoded)
            if (!fresh.renameTo(file)) file.writeBytes(key.privateKey.encoded)
            return key
        }

        fun watchForm(key: RSAPublicKey): ByteArray {
            val word = BigInteger.ONE.shiftLeft(32)
            val modulus = key.modulus
            val inverse = word.subtract(modulus.modInverse(word)).mod(word)
            val square = BigInteger.ONE.shiftLeft(WORDS * 32 * 2).mod(modulus)
            return ByteBuffer.allocate(4 + 4 + WORDS * 4 * 2 + 4).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(WORDS)
                .putInt(inverse.toInt())
                .put(little(modulus))
                .put(little(square))
                .putInt(key.publicExponent.toInt())
                .array()
        }

        private fun read(file: File): AdbKey? = try {
            val factory = KeyFactory.getInstance("RSA")
            val secret = factory.generatePrivate(PKCS8EncodedKeySpec(file.readBytes())) as RSAPrivateKey
            val open = factory.generatePublic(RSAPublicKeySpec(secret.modulus, RSAKeyGenParameterSpec.F4)) as RSAPublicKey
            AdbKey(secret, open)
        } catch (e: Exception) {
            null
        }

        private fun little(value: BigInteger): ByteArray {
            val big = value.toByteArray()
            return ByteArray(WORDS * 4) { i -> if (i < big.size) big[big.size - 1 - i] else 0 }
        }

        private fun sequence(content: ByteArray): ByteArray = tagged(0x30, content)

        private fun tagged(tag: Int, content: ByteArray): ByteArray {
            val out = ByteArrayOutputStream()
            out.write(tag)
            if (content.size < 0x80) {
                out.write(content.size)
            } else {
                val size = BigInteger.valueOf(content.size.toLong()).toByteArray().dropWhile { it.toInt() == 0 }
                out.write(0x80 or size.size)
                size.forEach { out.write(it.toInt()) }
            }
            out.write(content)
            return out.toByteArray()
        }
    }
}
