package com.honestfamily.dashboard.act

class Move(val id: String, val words: List<String>, val music: Boolean, val doing: Doing)

class Caught(val move: Move, val sure: Boolean)

interface MoveEar {
    fun ready()

    fun hear(sound: ShortArray, moves: List<Move>): Caught?

    fun close()
}
