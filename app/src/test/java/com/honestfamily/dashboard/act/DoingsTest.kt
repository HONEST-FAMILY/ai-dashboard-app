package com.honestfamily.dashboard.act

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DoingsTest {
    private fun doing(vararg acts: String, sound: String? = null): Doing = Doing.parse(
        JSONObject().put("key", "k1").put("when", "now").put("sound", sound ?: JSONObject.NULL)
            .put("acts", JSONArray(acts.map { JSONObject("""{"tries":[$it]}""") }))
    )!!

    private val recipe = """{"act":"recipe","key":"r1","quiet_s":90}"""
    private val end = """{"act":"recipe_end"}"""
    private val key = """{"act":"key","key":"next"}"""
    private val timer = """{"act":"timer","id":"t1","seconds":60,"label":"면"}"""

    @Test
    fun `a recipe says how long to listen`() {
        assertEquals(90_000L, doing(recipe).quietMs)
        assertEquals(180_000L, doing("""{"act":"recipe","key":"r1"}""").quietMs)
        assertEquals(180_000L, doing(timer, """{"act":"recipe","quiet_s":0}""").quietMs)
        assertNull(doing(key).quietMs)
        assertFalse(doing(recipe).cooked)
        assertTrue(doing(end).cooked)
    }

    @Test
    fun `the recipe is left out of what the phone does`() {
        assertNull(doing(recipe).rest())
        assertNull(doing(end).rest())
        val rest = doing(recipe, timer, sound = "done").rest()!!
        assertEquals(listOf("timer"), rest.steps.map { it.tries.single().name })
        assertEquals("k1", rest.key)
        assertEquals("done", rest.sound)
    }

    @Test
    fun `the result keeps the order of what was asked`() {
        val did = doing(timer, recipe, key).whole(listOf(Did(0, "ok", 20), Did(1, "blocked", 40)))
        assertEquals(listOf("ok 20", "ok 0", "blocked 40"), did.map { "${it.result} ${it.ms}" })
        assertEquals(listOf("ok"), doing(recipe).whole(emptyList()).map { it.result })
        assertEquals(listOf("failed"), doing(key, timer).whole(listOf(Did(0, "failed", 0))).map { it.result })
    }

    @Test
    fun `it knows what speaks and what has to happen even after the talk was stopped`() {
        assertTrue(doing("""{"act":"playing"}""").speaks)
        assertTrue(doing(key, """{"act":"say","text":"네"}""").speaks)
        assertFalse(doing(key).speaks)
        assertTrue(doing(timer).kept)
        assertTrue(doing(timer, """{"act":"clock_stop"}""").kept)
        assertFalse(doing(timer, key).kept)
    }
}
