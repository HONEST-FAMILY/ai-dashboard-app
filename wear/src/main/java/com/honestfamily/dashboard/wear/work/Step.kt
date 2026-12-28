package com.honestfamily.dashboard.wear.work

enum class Step(val label: String, val words: String? = null) {
    DONE("완료"),
    CHECK("확인"),
    SPEAK("말로 시키기"),
    ANSWER("말로 답하기"),
    MORE("말로 더 시키기"),
    GO_ON("마저 시키기", "마저 해"),
    AGAIN("다시 시키기", "다시 해 줘"),
    HAND("AI에게 시키기"),
    TODAY("오늘로 옮기기"),
    PHONE("폰에서 보기");

    companion object {
        fun of(item: WorkItem, here: Boolean): List<Step> = steps(item, here || item.loose).map { if (item.loose && it == DONE) CHECK else it }

        private fun steps(item: WorkItem, here: Boolean): List<Step> {
            val ai = item.ai
            if (ai?.busy == true) return listOf(MORE, DONE)
            if (ai?.open != true) return listOfNotNull(TODAY.takeIf { !here }, DONE, if (item.issue != null) SPEAK else HAND)
            val asks = ai.todo.isNotEmpty()
            return when (ai.state) {
                Ai.ASK -> listOf(ANSWER, DONE)
                Ai.DONE -> if (asks) listOf(ANSWER, DONE, GO_ON) else listOf(DONE, SPEAK, GO_ON)
                Ai.STUCK -> listOf(PHONE, AGAIN, DONE)
                else -> if (asks) listOf(ANSWER, GO_ON, DONE) else listOf(GO_ON, SPEAK, DONE)
            }
        }
    }
}
