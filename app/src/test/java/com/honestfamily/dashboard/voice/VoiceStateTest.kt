package com.honestfamily.dashboard.voice

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceStateTest {
    @Test
    fun `the finished talk stays on the card when listening ends`() {
        val turn = VoiceTurn.parse(JSONObject("""{"id": 7, "status": "done", "kind": "change", "say": "옮길까요?", "change": {"id": 3, "status": "asked"}}"""))
        val talking = VoiceState(
            phase = Phase.HEARING,
            mic = Mic.PHONE,
            both = true,
            why = MicWhy.WEAK_SOUND,
            retryAt = 9,
            earphoneName = "Buds",
            silenced = true,
            mute = true,
            speaking = true,
            asking = true,
            pressing = true,
            turn = turn,
            clip = VoiceTalk.KEPT,
            note = "말",
            limit = Limit("말", Limit.CREDIT),
            cooking = true,
            did = "다음 곡",
        )
        assertEquals(VoiceState(turn = turn, clip = VoiceTalk.KEPT, note = "말", limit = Limit("말", Limit.CREDIT), did = "다음 곡"), talking.over())
        assertEquals(VoiceState(gone = true), talking.copy(turn = null, clip = null, note = null, limit = null, gone = true, did = null).over())
        assertEquals(VoiceState(), VoiceState(phase = Phase.WAITING, mic = Mic.PHONE).over())
    }
}
