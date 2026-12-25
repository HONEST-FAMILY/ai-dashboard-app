package com.honestfamily.dashboard.act

import android.content.Context
import org.json.JSONObject

interface MoveShelf {
    val version: String

    fun now(playing: Boolean): List<Move>

    fun keep(data: JSONObject?): Boolean
}

object Seats {
    fun doer(context: Context): Doer = object : Doer {
        override fun run(turnId: Long?, doing: Doing, say: (String) -> Unit, done: (List<Did>) -> Unit) =
            done(doing.steps.map { Did(0, "failed", 0) })

        override fun able(): Map<String, String> = emptyMap()
    }

    fun ear(context: Context): MoveEar = object : MoveEar {
        override fun ready() = Unit

        override fun hear(sound: ShortArray, moves: List<Move>): Caught? = null

        override fun close() = Unit
    }

    fun shelf(context: Context): MoveShelf = object : MoveShelf {
        override val version = ""

        override fun now(playing: Boolean): List<Move> = emptyList()

        override fun keep(data: JSONObject?): Boolean = false
    }
}
