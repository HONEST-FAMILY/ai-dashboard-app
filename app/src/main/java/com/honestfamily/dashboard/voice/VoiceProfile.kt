package com.honestfamily.dashboard.voice

import android.content.Context
import com.honestfamily.dashboard.R
import java.io.File

object VoiceProfile {
    private var read = false
    private var kept: Profile? = null

    fun lines(context: Context): List<String> = context.resources.getStringArray(R.array.voice_learn_lines).toList()

    fun parts(context: Context): List<Lesson.Part> = listOf(Lesson.Part(lines(context).size))

    @Synchronized
    fun of(context: Context): Profile? {
        if (!read) {
            kept = book(context).read()
            read = true
        }
        return kept
    }

    fun learned(context: Context): Boolean = of(context) != null

    @Synchronized
    fun save(context: Context, voices: List<FloatArray>) {
        val profile = Profile(voices.first(), voices.getOrNull(1))
        book(context).save(profile)
        kept = profile
        read = true
    }

    @Synchronized
    fun erase(context: Context) {
        book(context).erase()
        kept = null
        read = true
    }

    private fun book(context: Context) = ProfileBook(File(context.noBackupFilesDir, "voice-profile.json"))
}
