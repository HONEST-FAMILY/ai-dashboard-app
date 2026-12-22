package com.honestfamily.dashboard.wear.workout

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveStateTest {

    @Test
    fun laterChangeWinsForEachKey() {
        val server = LiveState(checks = mapOf("a#1" to Check(true, 100), "a#2" to Check(true, 300)))
        val mine = LiveState(checks = mapOf("a#1" to Check(false, 200), "a#2" to Check(false, 200), "a#3" to Check(true, 50)))
        val all = mergeLive(server, mine)
        assertFalse(all.isOn("a#1"))
        assertTrue(all.isOn("a#2"))
        assertTrue(all.isOn("a#3"))
    }

    @Test
    fun sameTimeKeepsTheServerValue() {
        val server = LiveState(weights = mapOf("leg_press" to Weight(105.0, 100)), rating = Note("ok", 5))
        val mine = LiveState(weights = mapOf("leg_press" to Weight(110.0, 100)), rating = Note("hard", 5))
        val all = mergeLive(server, mine)
        assertEquals(105.0, all.weights["leg_press"]!!.v, 0.0)
        assertEquals("ok", all.rating!!.v)
    }

    @Test
    fun mergingTwiceChangesNothing() {
        val server = LiveState(checks = mapOf("a#1" to Check(true, 100)))
        val mine = LiveState(checks = mapOf("a#1" to Check(false, 200)), extra = mapOf("x_aaaa" to Extra("자유형", 2, 30, 0, false, 9)))
        val once = mergeLive(server, mine)
        assertEquals(once, mergeLive(once, mine))
    }

    @Test
    fun readsEmptyGroupsSentAsLists() {
        val state = LiveState.of(JSONObject("""{"checks":[],"weights":{},"extra":[],"rating":null}"""))
        assertTrue(state.empty)
    }

    @Test
    fun keepsEverythingThroughJson() {
        val state = LiveState(
            checks = mapOf("leg_press#1" to Check(true, 1766400000000)),
            weights = mapOf("leg_press" to Weight(107.5, 1766400000001), "row" to Weight(60.0, 3)),
            extra = mapOf("x_k3f9a2" to Extra("자유형 25m 빠르게", 3, 30, 0, false, 7)),
            rating = Note("ok", 4),
            comment = Note("어깨가 뻐근함", 5),
        )
        val text = state.toJson().toString()
        assertEquals(state, LiveState.of(JSONObject(text)))
        assertTrue(text.contains("\"v\":60,") || text.contains("\"v\":60}"))
    }
}
