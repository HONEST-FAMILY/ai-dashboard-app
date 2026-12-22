package com.honestfamily.dashboard.watch

import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class AdbMessage(val command: Int, val first: Int, val second: Int, val data: ByteArray = ByteArray(0)) {
    fun write(out: OutputStream) {
        val whole = ByteBuffer.allocate(HEADER + data.size).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(command)
            .putInt(first)
            .putInt(second)
            .putInt(data.size)
            .putInt(data.sumOf { it.toInt() and 0xff })
            .putInt(command.inv())
            .put(data)
        out.write(whole.array())
        out.flush()
    }

    fun text(): String = String(data, Charsets.UTF_8)

    companion object {
        const val CNXN = 0x4e584e43
        const val STLS = 0x534c5453
        const val AUTH = 0x48545541
        const val OPEN = 0x4e45504f
        const val OKAY = 0x59414b4f
        const val WRTE = 0x45545257
        const val CLSE = 0x45534c43

        private const val HEADER = 24
        private const val LARGEST = 4 * 1024 * 1024

        fun read(input: InputStream): AdbMessage {
            val source = DataInputStream(input)
            val header = ByteBuffer.wrap(ByteArray(HEADER).also { source.readFully(it) }).order(ByteOrder.LITTLE_ENDIAN)
            val command = header.int
            val first = header.int
            val second = header.int
            val size = header.int
            header.int
            if (header.int != command.inv() || size !in 0..LARGEST) throw IOException("not an adb message")
            return AdbMessage(command, first, second, ByteArray(size).also { source.readFully(it) })
        }
    }
}
