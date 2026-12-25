package com.honestfamily.dashboard.voice

import java.io.ByteArrayOutputStream
import java.io.InputStream

class TalkStream(private val from: InputStream) {
    private val part = ByteArray(4_096)
    private var at = 0
    private var filled = 0

    fun line(): String {
        val words = ByteArrayOutputStream()
        while (at < filled || fill()) {
            val end = (at until filled).firstOrNull { part[it] == NEW_LINE }
            words.write(part, at, (end ?: filled) - at)
            at = if (end == null) filled else end + 1
            if (end != null) break
        }
        return words.toString("UTF-8")
    }

    fun pour(into: SpeechFeed) {
        var whole = false
        try {
            while (!into.left) {
                if (at == filled && !fill()) {
                    whole = true
                    break
                }
                into.put(if (at == 0) part else part.copyOfRange(at, filled), filled - at)
                at = filled
            }
        } finally {
            into.end(whole)
        }
    }

    private fun fill(): Boolean {
        at = 0
        filled = maxOf(0, from.read(part))
        return filled > 0
    }

    companion object {
        const val TYPE = "application/x-hf-talk"
        private const val NEW_LINE = '\n'.code.toByte()
    }
}
