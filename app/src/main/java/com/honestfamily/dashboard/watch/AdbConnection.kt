package com.honestfamily.dashboard.watch

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.Socket
import java.net.SocketTimeoutException

class AdbConnection private constructor(private val socket: Socket, hello: AdbMessage) : Closeable {
    private val about = hello.text().substringAfter("::", "").split(';')
        .mapNotNull { part -> part.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1].trimEnd('\u0000') } }
        .toMap()
    private val piece = hello.second.coerceIn(SMALLEST_PIECE, LARGEST_PIECE)
    private var lastId = 0

    val model: String = about["ro.product.model"].orEmpty()

    fun run(command: String, wait: Int = SHORT_WAIT): String {
        val stream = Stream(command, wait)
        stream.finish()
        return stream.said()
    }

    fun send(command: String, size: Long, content: InputStream, sent: (Long) -> Unit): String {
        val stream = Stream(command, SEND_WAIT)
        val buffer = ByteArray(piece)
        var total = 0L
        while (total < size) {
            val count = content.read(buffer, 0, minOf(piece.toLong(), size - total).toInt())
            if (count < 0) throw EOFException("file shorter than $size")
            if (!stream.write(buffer.copyOf(count))) return stream.said()
            total += count
            sent(total)
        }
        socket.soTimeout = LONG_WAIT
        stream.finish()
        return stream.said()
    }

    override fun close() = end(socket)

    private inner class Stream(command: String, wait: Int) {
        private val mine = ++lastId
        private val output = ByteArrayOutputStream()
        private var theirs = 0
        private var ready = false
        private var open = true

        init {
            socket.soTimeout = wait
            AdbMessage(AdbMessage.OPEN, mine, 0, "exec:$command\u0000".toByteArray()).write(socket.outputStream)
            while (open && !ready) next()
        }

        fun said(): String = String(output.toByteArray(), Charsets.UTF_8).trim()

        fun finish() {
            while (open) next()
        }

        fun write(content: ByteArray): Boolean {
            while (open && !ready) next()
            if (!open) return false
            ready = false
            AdbMessage(AdbMessage.WRTE, mine, theirs, content).write(socket.outputStream)
            return true
        }

        private fun next() {
            val message = AdbMessage.read(socket.inputStream)
            if (message.second != mine) return
            when (message.command) {
                AdbMessage.OKAY -> {
                    theirs = message.first
                    ready = true
                }
                AdbMessage.WRTE -> {
                    output.write(message.data)
                    AdbMessage(AdbMessage.OKAY, mine, message.first).write(socket.outputStream)
                }
                AdbMessage.CLSE -> {
                    open = false
                    AdbMessage(AdbMessage.CLSE, mine, message.first).write(socket.outputStream)
                }
            }
        }
    }

    companion object {
        private const val VERSION = 0x01000001
        private const val TLS_VERSION = 0x01000000
        private const val LARGEST_MESSAGE = 1024 * 1024
        private const val SMALLEST_PIECE = 4 * 1024
        private const val LARGEST_PIECE = 128 * 1024
        private const val SHORT_WAIT = 20_000
        private const val SEND_WAIT = 30_000
        private const val LONG_WAIT = 300_000
        private const val KNOWN_SOON = 400L

        fun open(key: AdbKey, patience: Long, connect: () -> Socket): AdbConnection {
            val start = System.nanoTime()
            while (true) {
                try {
                    return open(connect(), key)
                } catch (e: TroubleException) {
                    if (e.trouble != Trouble.FORGOTTEN || (System.nanoTime() - start) / 1_000_000 >= patience) throw e
                    Thread.sleep(KNOWN_SOON)
                }
            }
        }

        fun open(socket: Socket, key: AdbKey): AdbConnection = try {
            greet(socket, key)
        } catch (e: Exception) {
            end(socket)
            throw e
        }

        private fun end(socket: Socket) {
            try {
                socket.close()
            } catch (e: IOException) {
            }
        }

        private fun greet(socket: Socket, key: AdbKey): AdbConnection {
            knock(socket)
            AdbMessage(AdbMessage.STLS, TLS_VERSION, 0).write(socket.outputStream)
            val hello = try {
                val secure = AdbTls.open(socket, key)
                secure to AdbMessage.read(secure.inputStream)
            } catch (e: SocketTimeoutException) {
                throw e
            } catch (e: IOException) {
                throw TroubleException(Trouble.FORGOTTEN, "key refused: ${e.message}", e)
            }
            if (hello.second.command != AdbMessage.CNXN) {
                throw TroubleException(Trouble.UNKNOWN, "hello ${Integer.toHexString(hello.second.command)}")
            }
            return AdbConnection(hello.first, hello.second)
        }

        fun answers(socket: Socket): Boolean = try {
            socket.use { knock(it) }
            true
        } catch (e: IOException) {
            false
        }

        private fun knock(socket: Socket) {
            AdbMessage(AdbMessage.CNXN, VERSION, LARGEST_MESSAGE, "host::features=cmd".toByteArray()).write(socket.outputStream)
            val answer = try {
                AdbMessage.read(socket.inputStream)
            } catch (e: SocketTimeoutException) {
                throw e
            } catch (e: IOException) {
                throw TroubleException(Trouble.WRONG_ADDRESS, "first answer: ${e.message}", e)
            }
            if (answer.command != AdbMessage.STLS) {
                throw TroubleException(Trouble.WRONG_ADDRESS, "first answer ${Integer.toHexString(answer.command)}")
            }
        }
    }
}
