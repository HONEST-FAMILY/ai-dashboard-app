package com.honestfamily.dashboard.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LaneTest {
    private val lane = Lane<String>()

    @Test
    fun `말이 끝나면 보내 둔 것을 돌려준다`() {
        assertTrue(lane.put(lane.round, "가"))
        assertTrue(lane.end())
        assertEquals("가", lane.take())
        assertNull(lane.take())
    }

    @Test
    fun `말이 이어지면 보내 둔 것을 버리게 돌려주고 다음 것은 새로 보낸다`() {
        val first = lane.round
        lane.put(first, "가")
        assertEquals("가", lane.next())
        assertNull(lane.next())
        assertTrue(lane.put(lane.round, "나"))
        assertEquals("나", lane.take())
    }

    @Test
    fun `준비하는 사이에 말이 이어졌으면 보내지 않는다`() {
        val first = lane.round
        lane.next()
        assertFalse(lane.put(first, "가"))
        assertNull(lane.take())
    }

    @Test
    fun `말이 끝난 뒤에는 보내지 않는다`() {
        val first = lane.round
        lane.end()
        assertFalse(lane.put(first, "가"))
        assertNull(lane.take())
    }

    @Test
    fun `폰이 스스로 했으면 그 뒤로는 아무것도 보내지 않는다`() {
        val first = lane.round
        var moved = false
        assertTrue(lane.end(first) { moved = true })
        assertTrue(moved)
        assertFalse(lane.put(first, "가"))
        assertFalse(lane.end())
        assertNull(lane.take())
    }

    @Test
    fun `먼저 보내 둔 것이 있으면 폰이 스스로 할 때 버리게 돌려준다`() {
        val first = lane.round
        lane.put(first, "가")
        assertTrue(lane.end(first))
        assertEquals("가", lane.take())
    }

    @Test
    fun `말이 끝났거나 이어진 뒤에는 폰이 스스로 하지 않는다`() {
        val first = lane.round
        lane.next()
        var moved = false
        assertFalse(lane.end(first) { moved = true })
        lane.end()
        assertFalse(lane.end(lane.round) { moved = true })
        assertFalse(moved)
    }
}
