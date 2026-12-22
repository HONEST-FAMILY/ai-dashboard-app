package com.honestfamily.dashboard.wear.workout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardTest {

    private fun keys(rows: List<WorkoutRow>) = rows.map { it.key }

    @Test
    fun checkedRowsLeaveTheListInOrder() {
        val board = Board(Sample.strength, Sample.checks("warmup#1" to 1, "leg_press#1" to 2))
        assertEquals("leg_press#2", board.next!!.key)
        assertEquals(Sample.strength.size - 2, board.left.size)
        assertEquals(listOf("leg_press#1", "warmup#1"), keys(board.done))
        assertEquals(Sample.strength.size, board.total)
    }

    @Test
    fun staysOnTheMachineHeSkippedAheadTo() {
        val board = Board(Sample.strength, Sample.checks("warmup#1" to 1, "chest_press#1" to 2))
        assertEquals(listOf("chest_press#2", "chest_press#3", "leg_press#1"), keys(board.left).take(3))
    }

    @Test
    fun goesBackToTheSkippedMachineAfterwards() {
        val board = Board(
            Sample.strength,
            Sample.checks("warmup#1" to 1, "chest_press#1" to 2, "chest_press#2" to 3, "chest_press#3" to 4),
        )
        assertEquals("leg_press#1", board.next!!.key)
    }

    @Test
    fun uncheckedRowComesBackToItsPlace() {
        val live = LiveState(checks = mapOf("warmup#1" to Check(true, 1), "leg_press#1" to Check(false, 9)))
        assertEquals(listOf("leg_press#1", "leg_press#2"), keys(Board(Sample.strength, live).left).take(2))
    }

    @Test
    fun ownRowsComeAtTheEndAndDisappearWhenRemoved() {
        val extra = Extra("자유형 25m 빠르게", 3, 30, 0, false, 5)
        val board = Board(Sample.strength, LiveState(extra = mapOf("x_abcd" to extra)))
        assertEquals(listOf("x_abcd#1", "x_abcd#2", "x_abcd#3"), keys(board.all).takeLast(3))
        assertEquals(30, board.all.last().restSec)
        val gone = Board(board.all, LiveState(extra = mapOf("x_abcd" to extra.copy(off = true, at = 6))))
        assertEquals(Sample.strength.size, gone.total)
    }

    @Test
    fun ownRowsAlreadyInTheServerListAreNotDoubled() {
        val extra = Extra("스쿼트", 2, 60, 0, false, 5)
        val rows = Sample.strength + Board.extraRows("x_abcd", extra)
        assertEquals(rows.size, Board(rows, LiveState(extra = mapOf("x_abcd" to extra))).total)
    }

    @Test
    fun changedWeightShowsOnEveryRowOfThatExercise() {
        val board = Board(Sample.strength, LiveState(weights = mapOf("leg_press" to Weight(110.0, 1))))
        assertEquals(listOf("110kg × 10회"), board.all.filter { it.block == "leg_press" }.map { it.amount }.distinct())
        assertEquals("60kg × 10회", board.row("chest_press#1")!!.amount)
    }

    @Test
    fun chainedPhasesFollowEachOther() {
        val rows = Sample.phases(
            "interval",
            Triple("워밍업", 480, false), Triple("강하게 1/2", 240, true), Triple("가볍게 1/2", 180, false), Triple("정리", 300, false),
        )
        val board = Board(rows, Sample.checks("interval#1" to 1))
        assertEquals("interval#2", board.chained(rows[0])!!.key)
        assertEquals("interval#4", Board(rows, Sample.checks("interval#3" to 1)).chained(rows[1])!!.key)
        assertNull(board.chained(rows[3]))
    }

    @Test
    fun finishedOnlyWhenNothingIsLeft() {
        val rows = Sample.swim("free", "자유형 25m", 2, 30)
        assertFalse(Board(rows, Sample.checks("free#1" to 1)).finished)
        assertTrue(Board(rows, Sample.checks("free#1" to 1, "free#2" to 2)).finished)
        assertFalse(Board(emptyList(), LiveState()).finished)
    }
}
