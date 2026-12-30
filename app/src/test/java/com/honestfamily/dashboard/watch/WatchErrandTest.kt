package com.honestfamily.dashboard.watch

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class WatchErrandTest {
    private fun asked(method: String = "GET", path: String = "/fitness", token: String = "t", body: String? = null) = WatchErrand.read(
        WatchErrand.pack(
            JSONObject().put("method", method).put("path", path).put("token", token).put("agent", "watch")
                .put("body", body ?: JSONObject.NULL).put("quick", true).toString()
        )
    )

    private fun told(data: ByteArray) = JSONObject(WatchErrand.open(data))

    @Test
    fun carriesWhatTheWatchAsks() {
        val errand = asked("POST", "/fitness/live", "secret", "{\"slot\":\"수영\"}")!!
        assertEquals(listOf("POST", "/fitness/live", "secret", "watch", "{\"slot\":\"수영\"}", true), errand.run { listOf(method, path, token, agent, body, quick) })
        assertNull(asked()!!.body)
    }

    @Test
    fun goesOnlyWhereTheWatchNeeds() {
        for (path in listOf("/fitness", "/fitness/next", "/fitness/live?date=2026-12-30&slot=weekend_swim", "/work/today", "/work/today/texts?ids[]=1&ids[]=2")) assertNotNull(path, asked(path = path))
        for (path in listOf("/users", "/work", "/work/todayx", "/fitnessx", "/fitness/../users", "//evil.example/fitness", "@evil.example/fitness", "/fitness /x", "/fitness#x", "")) assertNull(path, asked(path = path))
        for (method in listOf("DELETE", "PUT", "get", "")) assertNull(method, asked(method = method))
        assertNull(asked(token = " "))
    }

    @Test
    fun brokenRequestIsIgnored() {
        assertNull(WatchErrand.read(ByteArray(0)))
        assertNull(WatchErrand.read("{}".toByteArray()))
        assertNull(WatchErrand.read(WatchErrand.pack("{}")))
    }

    @Test
    fun bringsBackTheAnswer() {
        val text = "{\"data\":{\"title\":\"수영\"}}"
        assertEquals(text, told(WatchErrand.answer(200, text)).getString("body"))
        assertEquals(401, told(WatchErrand.answer(401, null)).getInt("code"))
        assertTrue(told(WatchErrand.answer(401, null)).isNull("body"))
    }

    @Test
    fun answerTooBigForTheLineIsNotSent() {
        val big = Random(1).nextBytes(120_000).joinToString("") { (it.toInt() and 0xFF).toString(36) }
        val answer = WatchErrand.answer(200, big)
        assertTrue(answer.size < 200)
        assertEquals(WatchErrand.NOWHERE, told(answer).getInt("code"))
        assertEquals(200, told(WatchErrand.answer(200, "가".repeat(300_000))).getInt("code"))
    }
}
