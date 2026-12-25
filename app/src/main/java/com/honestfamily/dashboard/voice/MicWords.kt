package com.honestfamily.dashboard.voice

object MicWords {
    fun of(state: VoiceState, now: Long): String = when {
        state.phase == Phase.OFF -> "켜는 중이에요"
        state.cooking -> "레시피를 읽어 드리고 있어요. 부르지 않아도 “다음”, “다시”라고 하시면 돼요"
        state.phase == Phase.HEARING -> "말씀하세요, 듣고 있어요"
        state.phase == Phase.ANSWERING -> "대답하고 있어요"
        state.phase == Phase.THINKING -> "알아보고 있어요"
        state.phase == Phase.RESTING -> "통화 중이라 쉬고 있어요. 끝나면 다시 들어요"
        state.blocked -> "폰 설정에서 마이크가 꺼져 있어 듣지 못해요"
        state.silenced -> "다른 앱이 마이크를 쓰는 동안 쉬어요"
        state.mute -> "마이크에서 소리가 오지 않아 다시 열어 보고 있어요"
        state.mic == Mic.EARPHONE && state.both -> "${name(state)}${if (buds(state)) "와" else "과"} 폰 마이크로 듣고 있어요"
        state.mic == Mic.EARPHONE -> "${name(state)} 마이크로 듣고 있어요"
        else -> listOfNotNull(phone(state), again(state, now)).joinToString(". ")
    }

    private fun phone(state: VoiceState): String {
        val name = name(state)
        val because = when (state.why) {
            MicWhy.SCREEN -> "화면이 켜져 있어 "
            MicWhy.OTHER_APP -> "다른 앱이 마이크를 쓰고 있어 "
            MicWhy.MEDIA -> "음악이나 영상이 나오는 중이라 "
            MicWhy.WORKOUT -> "운동 타이머를 쓰는 중이라 "
            MicWhy.REFUSED, MicWhy.NO_LINK, MicWhy.MODE, MicWhy.NO_START -> "$name 마이크가 열리지 않아 "
            MicWhy.NO_SOUND, MicWhy.STALLED, MicWhy.WRONG_MIC -> "$name 마이크에서 소리가 오지 않아 "
            MicWhy.WEAK_SOUND -> "$name 마이크에 소리가 거의 안 들어와서 "
            MicWhy.LOST -> "$name 마이크가 끊겨서 "
            MicWhy.CALL, null -> ""
        }
        return "${because}폰 마이크로 듣고 있어요"
    }

    private fun again(state: VoiceState, now: Long): String? {
        if (state.why?.failure != true || state.retryAt <= now) return null
        return "${(state.retryAt - now + 59_999) / 60_000}분 뒤에 다시 해 볼게요"
    }

    private fun name(state: VoiceState): String = if (buds(state)) "버즈" else "이어폰"

    private fun buds(state: VoiceState): Boolean {
        val name = state.earphoneName?.lowercase() ?: return true
        return "buds" in name || "버즈" in name
    }
}
