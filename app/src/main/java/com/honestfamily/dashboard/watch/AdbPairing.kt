package com.honestfamily.dashboard.watch

import java.io.DataInputStream
import java.io.IOException
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import javax.net.ssl.SSLSocket

class AdbPairing(
    private val key: AdbKey,
    private val owner: String,
    private val channelSecret: (SSLSocket) -> ByteArray?
) {
    fun pair(socket: Socket, code: String): String {
        val secure = try {
            AdbTls.open(socket, key)
        } catch (e: SocketTimeoutException) {
            throw e
        } catch (e: IOException) {
            throw TroubleException(Trouble.WRONG_ADDRESS, "pairing handshake: ${e.message}", e)
        }
        secure.use {
            val bond = channelSecret(it) ?: throw TroubleException(Trouble.UNKNOWN, "no channel secret")
            val input = DataInputStream(it.inputStream)
            val spake = Spake2(true, code.toByteArray(Charsets.US_ASCII) + bond)
            send(it, HELLO, spake.message)
            val material = spake.key(receive(input, HELLO)) ?: throw TroubleException(Trouble.UNKNOWN, "bad pairing message")
            val cipher = PairingCipher(material)
            send(it, CARD, cipher.seal(card()))
            val card = try {
                cipher.open(receive(input, CARD))
            } catch (e: GeneralSecurityException) {
                throw TroubleException(Trouble.WRONG_CODE, "peer card: ${e.javaClass.simpleName}", e)
            } catch (e: SocketTimeoutException) {
                throw e
            } catch (e: TroubleException) {
                throw e
            } catch (e: IOException) {
                throw TroubleException(Trouble.WRONG_CODE, "closed without a card: ${e.message}", e)
            }
            return nameOn(card)
        }
    }

    private fun card(): ByteArray {
        val line = key.line(owner).toByteArray(Charsets.US_ASCII)
        return ByteArray(CARD_SIZE).also { line.copyInto(it, 1) }
    }

    private fun nameOn(card: ByteArray): String {
        if (card.size != CARD_SIZE || card[0].toInt() != WATCH_NAME) throw TroubleException(Trouble.UNKNOWN, "peer card size ${card.size}")
        val end = (1 until card.size).firstOrNull { card[it].toInt() == 0 } ?: card.size
        return String(card, 1, end - 1, Charsets.UTF_8)
    }

    private fun send(socket: SSLSocket, type: Int, content: ByteArray) {
        val packet = ByteBuffer.allocate(6 + content.size).put(VERSION.toByte()).put(type.toByte()).putInt(content.size).put(content)
        socket.outputStream.write(packet.array())
        socket.outputStream.flush()
    }

    private fun receive(input: DataInputStream, type: Int): ByteArray {
        val version = input.readUnsignedByte()
        val kind = input.readUnsignedByte()
        val size = input.readInt()
        if (version != VERSION || kind != type || size !in 1..CARD_SIZE * 2) {
            throw TroubleException(Trouble.UNKNOWN, "pairing packet v$version t$kind s$size")
        }
        return ByteArray(size).also { input.readFully(it) }
    }

    companion object {
        private const val VERSION = 1
        private const val HELLO = 0
        private const val CARD = 1
        private const val CARD_SIZE = 8192
        private const val WATCH_NAME = 1
    }
}
