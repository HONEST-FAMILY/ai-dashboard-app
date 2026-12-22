package com.honestfamily.dashboard.watch

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509TrustManager
import kotlin.concurrent.thread

class FakeWatch(private val code: String = "123456", private val bond: (SSLSocket) -> ByteArray = { BOND }) : Closeable {
    val known = CopyOnWriteArraySet<String>()
    val asked = CopyOnWriteArrayList<String>()
    val answers = LinkedHashMap<String, String>()
    var installAnswer = "Success\n"
    var stopAfter = Long.MAX_VALUE
    var writesKeyAfter = 0L
    val refused = AtomicInteger()
    var installed = ByteArray(0)
    val pairingPort: Int get() = pairing.localPort
    val connectPort: Int get() = connect.localPort

    private val key = AdbKey.create()
    private val pairing = ServerSocket(0, 5, InetAddress.getLoopbackAddress())
    private val connect = ServerSocket(0, 5, InetAddress.getLoopbackAddress())

    init {
        serve(pairing) { pair(it) }
        serve(connect) { talk(it) }
    }

    fun closePairing() = pairing.close()

    override fun close() {
        pairing.close()
        connect.close()
    }

    private fun serve(server: ServerSocket, work: (Socket) -> Unit) = thread(isDaemon = true) {
        while (!server.isClosed) {
            val socket = try {
                server.accept()
            } catch (e: Exception) {
                break
            }
            thread(isDaemon = true) {
                try {
                    socket.use(work)
                } catch (e: Exception) {
                }
            }
        }
    }

    private fun pair(socket: Socket) {
        val secure = tls(socket) { true }
        val input = DataInputStream(secure.inputStream)
        val spake = Spake2(false, code.toByteArray() + bond(secure))
        write(secure, 0, spake.message)
        val cipher = PairingCipher(spake.key(read(input))!!)
        val card = ByteArray(8192).also { it[0] = 1; NAME.toByteArray().copyInto(it, 1) }
        write(secure, 1, cipher.seal(card))
        val theirs = cipher.open(read(input))
        val line = String(theirs, 1, theirs.drop(1).indexOf(0), Charsets.US_ASCII)
        val name = line.substringBefore(' ')
        if (writesKeyAfter == 0L) known.add(name) else thread(isDaemon = true) {
            Thread.sleep(writesKeyAfter)
            known.add(name)
        }
    }

    private fun knows(guest: X509Certificate): Boolean {
        val name = Base64.getEncoder().encodeToString(AdbKey.watchForm(guest.publicKey as java.security.interfaces.RSAPublicKey))
        return (name in known).also { if (!it) refused.incrementAndGet() }
    }

    private fun talk(plain: Socket) {
        check(AdbMessage.read(plain.inputStream).command == AdbMessage.CNXN)
        AdbMessage(AdbMessage.STLS, 0x01000000, 0).write(plain.outputStream)
        check(AdbMessage.read(plain.inputStream).command == AdbMessage.STLS)
        val secure = tls(plain, ::knows)
        val out = secure.outputStream
        val input = secure.inputStream
        AdbMessage(AdbMessage.CNXN, 0x01000001, 1024 * 1024, "device::ro.product.name=wise;ro.product.model=SM-R960;ro.product.device=wise;features=cmd,shell_v2".toByteArray()).write(out)
        while (true) {
            val open = AdbMessage.read(input)
            if (open.command != AdbMessage.OPEN) continue
            val command = open.text().trimEnd('\u0000').removePrefix("exec:").removePrefix("shell:").replace("'", "")
            asked.add(command)
            val mine = 40 + asked.size
            AdbMessage(AdbMessage.OKAY, mine, open.first).write(out)
            if (command.startsWith("cmd package install")) {
                val size = command.substringAfter("-S ").toLong()
                val got = ByteArrayOutputStream()
                while (got.size() < minOf(size, stopAfter)) {
                    val part = AdbMessage.read(input)
                    if (part.command != AdbMessage.WRTE) continue
                    got.write(part.data)
                    AdbMessage(AdbMessage.OKAY, mine, open.first).write(out)
                }
                installed = got.toByteArray()
                say(out, mine, open.first, installAnswer)
            } else {
                say(out, mine, open.first, answers.entries.firstOrNull { command.startsWith(it.key) }?.value ?: "")
            }
            AdbMessage(AdbMessage.CLSE, mine, open.first).write(out)
        }
    }

    private fun say(out: java.io.OutputStream, mine: Int, theirs: Int, text: String) {
        if (text.isNotEmpty()) AdbMessage(AdbMessage.WRTE, mine, theirs, text.toByteArray()).write(out)
    }

    private fun write(socket: SSLSocket, type: Int, content: ByteArray) {
        socket.outputStream.write(ByteBuffer.allocate(6 + content.size).put(1).put(type.toByte()).putInt(content.size).put(content).array())
    }

    private fun read(input: DataInputStream): ByteArray {
        input.readShort()
        return ByteArray(input.readInt()).also { input.readFully(it) }
    }

    private fun tls(socket: Socket, allowed: (X509Certificate) -> Boolean): SSLSocket {
        val context = SSLContext.getInstance("TLSv1.3")
        context.init(arrayOf(Own(key)), arrayOf(Guests(allowed)), null)
        val secure = context.socketFactory.createSocket(socket, null, socket.port, true) as SSLSocket
        secure.useClientMode = false
        secure.needClientAuth = true
        secure.startHandshake()
        return secure
    }

    private class Own(private val key: AdbKey) : X509ExtendedKeyManager() {
        override fun getClientAliases(type: String?, issuers: Array<out Principal>?): Array<String>? = null
        override fun chooseClientAlias(types: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?): String? = null
        override fun getServerAliases(type: String?, issuers: Array<out Principal>?): Array<String> = arrayOf("watch")
        override fun chooseServerAlias(type: String?, issuers: Array<out Principal>?, socket: Socket?): String = "watch"
        override fun getCertificateChain(alias: String?): Array<X509Certificate> = arrayOf(key.certificate)
        override fun getPrivateKey(alias: String?): PrivateKey = key.privateKey
    }

    private class Guests(private val allowed: (X509Certificate) -> Boolean) : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>, type: String?) {
            if (!allowed(chain[0])) throw CertificateException("unknown phone")
        }

        override fun checkServerTrusted(chain: Array<out X509Certificate>?, type: String?) = Unit
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    companion object {
        const val NAME = "adb-RFAW1234567-AbCdEf"
        val BOND = ByteArray(64) { (it * 7).toByte() }
    }
}
