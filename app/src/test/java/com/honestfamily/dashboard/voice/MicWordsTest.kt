package com.honestfamily.dashboard.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MicWordsTest {
    private val now = 5_000_000L
    private val waiting = VoiceState(phase = Phase.WAITING, mic = Mic.PHONE, earphoneName = "민수의 Buds3 Pro")

    private fun words(state: VoiceState) = MicWords.of(state, now)

    @Test
    fun `says which microphone is listening`() {
        assertEquals("폰 마이크로 듣고 있어요", words(waiting))
        assertEquals("버즈와 폰 마이크로 듣고 있어요", words(waiting.copy(mic = Mic.EARPHONE, both = true)))
        assertEquals("버즈 마이크로 듣고 있어요", words(waiting.copy(mic = Mic.EARPHONE)))
        assertEquals("이어폰과 폰 마이크로 듣고 있어요", words(waiting.copy(mic = Mic.EARPHONE, both = true, earphoneName = "WH-1000XM5")))
    }

    @Test
    fun `says why the earphones are not used`() {
        assertEquals("음악이나 영상이 나오는 중이라 폰 마이크로 듣고 있어요", words(waiting.copy(why = MicWhy.MEDIA)))
        assertEquals("화면이 켜져 있어 폰 마이크로 듣고 있어요", words(waiting.copy(why = MicWhy.SCREEN)))
        assertEquals(
            "버즈 마이크가 열리지 않아 폰 마이크로 듣고 있어요. 10분 뒤에 다시 해 볼게요",
            words(waiting.copy(why = MicWhy.NO_LINK, retryAt = now + 10 * 60_000L))
        )
        assertEquals(
            "버즈 마이크에 소리가 거의 안 들어와서 폰 마이크로 듣고 있어요. 3분 뒤에 다시 해 볼게요",
            words(waiting.copy(why = MicWhy.WEAK_SOUND, retryAt = now + 2 * 60_000L + 1))
        )
    }

    @Test
    fun `every reason has plain words`() {
        MicWhy.entries.forEach {
            val text = words(waiting.copy(why = it, retryAt = now + 60_000L))
            assertTrue(text, text.contains("폰 마이크로 듣고 있어요"))
            assertEquals(it.failure, text.contains("다시 해 볼게요"))
        }
    }

    @Test
    fun `talking and calls come first`() {
        assertEquals("말씀하세요, 듣고 있어요", words(waiting.copy(phase = Phase.HEARING)))
        assertEquals("알아보고 있어요", words(waiting.copy(phase = Phase.THINKING)))
        assertEquals("통화 중이라 쉬고 있어요. 끝나면 다시 들어요", words(waiting.copy(phase = Phase.RESTING, mic = Mic.OFF)))
        assertEquals("다른 앱이 마이크를 쓰는 동안 쉬어요", words(waiting.copy(silenced = true)))
    }

    @Test
    fun `while a recipe is read the words stay the same`() {
        val cooking = waiting.copy(cooking = true)
        val said = listOf(Phase.HEARING, Phase.THINKING, Phase.ANSWERING).map { words(cooking.copy(phase = it, speaking = it == Phase.ANSWERING)) }
        assertEquals(1, said.distinct().size)
        assertTrue(said.first().contains("레시피"))
        assertEquals("켜는 중이에요", words(cooking.copy(phase = Phase.OFF)))
    }

    @Test
    fun `a microphone without sound is not called listening`() {
        assertEquals("폰 설정에서 마이크가 꺼져 있어 듣지 못해요", words(waiting.copy(silenced = true, blocked = true)))
        assertEquals("마이크에서 소리가 오지 않아 다시 열어 보고 있어요", words(waiting.copy(mute = true)))
        assertEquals("말씀하세요, 듣고 있어요", words(waiting.copy(phase = Phase.HEARING, mute = true)))
    }
}
