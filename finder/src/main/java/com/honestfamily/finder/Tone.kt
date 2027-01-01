package com.honestfamily.finder

import android.content.Context
import java.nio.ByteBuffer
import java.nio.ByteOrder

object Tone {
    const val RATE = 24_000
    private const val HEADER = 44

    fun read(context: Context): ShortArray = samples(context.resources.openRawResource(R.raw.here).use { it.readBytes() })

    fun samples(wav: ByteArray): ShortArray {
        val body = ByteBuffer.wrap(wav, HEADER, wav.size - HEADER).slice().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        return ShortArray(body.remaining()).also { body.get(it) }
    }
}
