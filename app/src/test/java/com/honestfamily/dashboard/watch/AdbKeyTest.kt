package com.honestfamily.dashboard.watch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.math.BigInteger
import java.security.Key
import java.security.KeyFactory
import java.security.KeyFactorySpi
import java.security.PrivateKey
import java.security.Provider
import java.security.PublicKey
import java.security.Security
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.KeySpec
import java.security.spec.RSAPublicKeySpec
import java.util.Base64

class AdbKeyTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun publicKeyIsWrittenTheWayAdbWritesIt() {
        val key = KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(BigInteger(MODULUS, 16), BigInteger.valueOf(65537))) as RSAPublicKey
        assertEquals(ADB_LINE, Base64.getEncoder().encodeToString(AdbKey.watchForm(key)))
    }

    @Test
    fun certificateIsSignedByItsOwnKey() {
        val key = AdbKey.create()
        key.certificate.verify(key.publicKey)
        assertEquals(key.publicKey, key.certificate.publicKey)
        key.certificate.checkValidity()
    }

    @Test
    fun keyIsMadeOnceAndSurvivesABrokenFile() {
        val home = folder.newFolder("watch")
        val first = AdbKey.load(home)
        assertEquals(first.publicKey, AdbKey.load(home).publicKey)
        home.listFiles()!!.single().writeBytes(ByteArray(10))
        val second = AdbKey.load(home)
        assertTrue(first.publicKey != second.publicKey)
        assertEquals(second.publicKey, AdbKey.load(home).publicKey)
    }

    @Test
    fun savedKeyIsReadOnPhonesThatGiveAPlainerKey() {
        val home = folder.newFolder("watch")
        val first = AdbKey.load(home)
        Security.insertProviderAt(PlainerProvider(), 1)
        try {
            val again = AdbKey.load(home)
            assertEquals(first.publicKey, again.publicKey)
            again.certificate.verify(first.publicKey)
        } finally {
            Security.removeProvider("Plainer")
        }
    }

    @Test
    fun ownerNameHasNoSpaces() {
        assertEquals("AI-Dashboard@Galaxy-Z-Fold", AdbKey.create().line("AI-Dashboard@Galaxy Z Fold").substringAfter(' '))
    }

    class PlainerProvider : Provider("Plainer", 1.0, "") {
        init {
            put("KeyFactory.RSA", PlainerKeys::class.java.name)
        }
    }

    class PlainerKeys : KeyFactorySpi() {
        private val real = KeyFactory.getInstance("RSA", "SunRsaSign")

        override fun engineGeneratePublic(spec: KeySpec): PublicKey = real.generatePublic(spec)
        override fun engineGeneratePrivate(spec: KeySpec): PrivateKey = PlainerKey(real.generatePrivate(spec) as RSAPrivateKey)
        override fun <T : KeySpec> engineGetKeySpec(key: Key, type: Class<T>): T = real.getKeySpec(key, type)
        override fun engineTranslateKey(key: Key): Key = real.translateKey(key)
    }

    private class PlainerKey(key: RSAPrivateKey) : RSAPrivateKey by key

    companion object {
        private const val MODULUS =
            "C504E044AF927A7C918E30FA9A16D4F98B8029C29F508DF31B49B63A0A3B4EE26703B576936422E8E5114F39D43CA5369D153E12C74E5265B8FD12B84A522F4A16B30FC00D24561CB55499F94C992242995AB479D226D1D568194F8C42E4EC06383FE06AFD93A55B9DD63EE45F1656D9E7E4B0A871FD0CA295CDE1548F6C6853B1C92D68C744ECDA381F1E5C39A2D72934C5E2A723A3AF872E171DDFB1BB15424D34430B495EA7671C838616071DBB5C50D51D611FB206708C01883F1A2F69C67DB773F3BDCFEEE465DE14F78B6DF6866C74700D4175432DF696C922A4618CCA3911FBD701A203D3EDED569812ED5523B8372BE30F326F342649A9A2775A0F61"
        private const val ADB_LINE =
            "QAAAAF8rX+BhD1p3oqlJJjRvMg/jKze4I1XtEphW7e3TA6IB1/sROcqMYaQiyZb2LUN1QQ1wdGyG9m2L9xTeZeTuz73zc7d9xmkvGj+IAYxwBrIfYR3VUFy7HQcWhoMcZ6deSQtDNE1CFbux3x0XLoevoyOn4sU0KdeiOVweHzja7ETHaC3JsVNobI9U4c2Vogz9caiw5OfZVhZf5D7WnVulk/1q4D84BuzkQoxPGWjV0SbSebRamUIimUz5mVS1HFYkDcAPsxZKL1JKuBL9uGVSTscSPhWdNqU81DlPEeXoImSTdrUDZ+JOOwo6tkkb841Qn8IpgIv51Baa+jCOkXx6kq9E4ATF7j6fBXz7Cqia4Y/w3KqFw5VcGUpc0AYnKbBJph4XFXSXfi2JPrVgTe/IxfgTdPTxoTJi/D4nRXXIO8ALgpnsJPu6qshBlUmohd9UClFG01RpmHzwfUzVTDuk8imuSD1x97rN5hgAmGE1iOtLmJvjO31746UdkAPDtJfYcJkFt+q/+lD6S3w+uV9O23ZSnKllHhMbD83ImJB6Pn+minC+qhrOub7oq73leYA/VN74Ee8CYRHnRGYAZ4EtgXjcxumkrlxv0Xcf0lMmb8EH5VZcLdhGq6iZmazHww8G/iAIKjKernwMZGYInEdQfPwLk0nTSP3X9R1ARYB90keuMa41rgEAAQA="
    }
}
