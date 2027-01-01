package com.honestfamily.finder

import android.content.Context
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

object Given {
    const val MARK = 0x68666e64
    private const val KEY = "given"
    private const val END = 22
    private const val END_MARK = 0x06054b50
    private const val LIST_AT = 16
    private const val FOOT = 24
    private const val HEAD = 12
    private const val FOOT_MARK_LOW = 0x20676953204b5041L
    private const val FOOT_MARK_HIGH = 0x3234206b636f6c42L

    fun take(context: Context) {
        val people = try {
            Family.read(letter(File(context.applicationInfo.sourceDir)))
        } catch (e: Exception) {
            emptyList()
        }
        val known = known(context)
        val fresh = people.filter { it.number !in known }
        if (fresh.isEmpty()) return
        fresh.filter { Family.find(context, it.number) == null }.forEach { Family.add(context, it.name, it.number) }
        Shelf.of(context).edit().putStringSet(KEY, known + fresh.map { it.number }).apply()
    }

    fun some(context: Context): Boolean = known(context).isNotEmpty()

    fun letter(apk: File): String? = RandomAccessFile(apk, "r").use { file ->
        val end = piece(file, file.length() - END, END)
        if (end.getInt(0) != END_MARK) return null
        val list = end.getInt(LIST_AT).toLong() and 0xFFFFFFFFL
        val foot = piece(file, list - FOOT, FOOT)
        if (foot.getLong(8) != FOOT_MARK_LOW || foot.getLong(16) != FOOT_MARK_HIGH) return null
        val size = foot.getLong(0)
        val notes = piece(file, list - size, (size - FOOT).toInt())
        while (notes.remaining() >= HEAD) {
            val long = notes.getLong().toInt() - Int.SIZE_BYTES
            if (notes.getInt() == MARK) return String(ByteArray(long).also { notes.get(it) })
            notes.position(notes.position() + long)
        }
        null
    }

    private fun known(context: Context): Set<String> = Shelf.of(context).getStringSet(KEY, null).orEmpty()

    private fun piece(file: RandomAccessFile, at: Long, size: Int): ByteBuffer {
        val bytes = ByteArray(size)
        file.seek(at)
        file.readFully(bytes)
        return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    }
}
