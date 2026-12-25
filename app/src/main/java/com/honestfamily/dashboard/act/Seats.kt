package com.honestfamily.dashboard.act

import android.content.Context
import android.content.Intent
import com.honestfamily.dashboard.voice.VoiceSettingsActivity
import org.json.JSONObject

interface MoveShelf {
    val version: String

    fun now(playing: Boolean): List<Move>

    fun keep(data: JSONObject?): Boolean
}

object Seats {
    fun doer(context: Context): Doer = Acts.of(context)

    fun can(context: Context): String = ActAccess.can(context)

    fun switches(context: Context): Intent = Intent(context, VoiceSettingsActivity::class.java).putExtra(VoiceSettingsActivity.EXTRA_ACTS, true)

    fun ear(context: Context): MoveEar = KoreanMoveEar.of(context)

    fun shelf(context: Context): MoveShelf = object : MoveShelf {
        private val app = context.applicationContext
        private val book = MoveBook.of(app)

        override val version: String get() = book.version

        override fun now(playing: Boolean): List<Move> = book.now(playing, Clocks.ringing(app).isNotEmpty(), ActAccess.titles(app))

        override fun keep(data: JSONObject?): Boolean = book.keep(data)
    }
}
