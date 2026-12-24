package com.honestfamily.dashboard.voice

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettleTest {
    private class Server(
        private val finds: List<VoiceApi.Reply?> = emptyList(),
        private val agains: List<VoiceTurn?> = emptyList(),
        private val findMs: Long = 500,
        private val quitAt: Long = Long.MAX_VALUE,
    ) {
        val log = mutableListOf<String>()
        val looked = mutableListOf<Long>()
        var now = 0L
        private var found = 0
        private var asked = 0

        fun settle(first: VoiceApi.Reply, limitMs: Long = 180_000): VoiceApi.Reply = Settle(
            { now },
            { now += it },
            { log.add("again $it"); agains.getOrNull(asked++) },
            { now += findMs; log.add("find ${it.look?.optString("key")}"); finds[found++] },
            { now >= quitAt },
            { looked.add(now) },
        ).run(first, limitMs)
    }

    private fun turn(status: String, key: String? = null, say: String? = null): VoiceTurn = VoiceTurn.parse(
        JSONObject().put("id", 51).put("status", status).put("kind", if (say == null) JSONObject.NULL else "answer").put("say", say)
            .put("look", key?.let { JSONObject().put("key", it).put("asks", emptyList<String>()) })
    )!!

    private fun reply(turn: VoiceTurn?, code: Int = 200) = VoiceApi.Reply(code, turn)

    private val done = turn("done", say = "은행 문자는 없어요.")

    @Test
    fun `an answer that is ready is not touched`() {
        val server = Server()
        assertEquals(done, server.settle(reply(done)).turn)
        assertTrue(server.settle(reply(null, -1)).offline)
        assertEquals(emptyList<String>(), server.log)
    }

    @Test
    fun `it looks in the phone once and gets the answer`() {
        val server = Server(listOf(reply(done)))
        assertEquals("은행 문자는 없어요.", server.settle(reply(turn("look", "k1"))).turn!!.say)
        assertEquals(listOf("find k1"), server.log)
        assertEquals(listOf(0L), server.looked)
    }

    @Test
    fun `it waits while the server thinks and looks again`() {
        val server = Server(listOf(reply(turn("thinking")), reply(done)), listOf(null, turn("thinking"), turn("look", "k2")))
        assertEquals(done, server.settle(reply(turn("look", "k1"))).turn)
        assertEquals(listOf("find k1", "again 51", "again 51", "again 51", "find k2"), server.log)
        assertEquals(listOf(0L, 5_000L), server.looked)
    }

    @Test
    fun `it looks four times and no more`() {
        val looks = (2..6).map { reply(turn("look", "k$it")) }
        val server = Server(looks)
        val last = server.settle(reply(turn("look", "k1"))).turn!!
        assertEquals(listOf("find k1", "find k2", "find k3", "find k4"), server.log)
        assertTrue(last.failed)
        assertFalse(last.pending)
        assertEquals("failed", last.clip)
        val four = Server(looks.take(3) + reply(done))
        assertEquals(done, four.settle(reply(turn("look", "k1"))).turn)
    }

    @Test
    fun `a look the server gave up on is asked about once`() {
        val gone = reply(null, 409)
        val late = Server(listOf(gone), listOf(done))
        assertEquals(done, late.settle(reply(turn("look", "k1"))).turn)
        assertEquals(listOf("find k1", "again 51"), late.log)
        listOf(turn("look", "k1"), turn("failed"), null).forEach { left ->
            val nothing = Server(listOf(gone), listOf(left)).settle(reply(turn("look", "k1")))
            assertNull(nothing.turn)
            assertEquals(409, nothing.code)
            assertFalse(nothing.offline)
        }
    }

    @Test
    fun `a broken line or an empty balance while looking ends it`() {
        assertTrue(Server(listOf(reply(null, -1))).settle(reply(turn("look", "k1"))).offline)
        val empty = Server(listOf(VoiceApi.Reply(503, null, Limit("잔액이 없어요.", "credit")))).settle(reply(turn("look", "k1")))
        assertEquals("credit", empty.limit!!.kind)
    }

    @Test
    fun `nothing is looked for after the talk was given up`() {
        val before = Server(listOf(reply(done)), quitAt = 0)
        assertTrue(before.settle(reply(turn("look", "k1"))).turn!!.looking)
        assertEquals(emptyList<String>(), before.log)
        val during = Server(listOf(null, reply(done)), quitAt = 500)
        assertTrue(during.settle(reply(turn("look", "k1"))).turn!!.pending)
        assertEquals(listOf("find k1"), during.log)
        val waiting = Server(listOf(reply(turn("thinking")), reply(done)), listOf(turn("look", "k2")), quitAt = 2_000)
        assertTrue(waiting.settle(reply(turn("look", "k1"))).turn!!.looking)
        assertEquals(listOf("find k1", "again 51"), waiting.log)
    }

    @Test
    fun `it stops asking after its time`() {
        val server = Server(agains = emptyList())
        assertTrue(server.settle(reply(turn("thinking")), 4_000).turn!!.thinking)
        assertEquals(3, server.log.size)
    }

    @Test
    fun `the wait starts again when the phone is looked in but never passes fifteen seconds`() {
        val patience = Patience(7_000)
        assertFalse(patience.over(6_999))
        assertTrue(patience.over(7_000))
        patience.looked(3_000)
        assertFalse(patience.over(9_999))
        assertTrue(patience.over(10_000))
        patience.looked(9_500)
        assertFalse(patience.over(14_999))
        assertTrue(patience.over(15_000))
    }

    @Test
    fun `a reply to a question is never waited for shorter than before`() {
        val patience = Patience(12_000)
        patience.looked(2_000)
        assertFalse(patience.over(11_999))
        assertTrue(patience.over(12_000))
        patience.looked(11_000)
        assertFalse(patience.over(14_999))
        assertTrue(patience.over(15_000))
    }
}
