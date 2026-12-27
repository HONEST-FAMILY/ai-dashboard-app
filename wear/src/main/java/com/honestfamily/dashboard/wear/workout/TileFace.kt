package com.honestfamily.dashboard.wear.workout

data class TileFace(
    val top: String,
    val title: String,
    val line: String = "",
    val share: Float? = null,
    val button: String = "열기",
    val big: Boolean = share != null,
    val name: String = "",
) {
    companion object {
        fun of(home: Home, today: String): TileFace = when (home) {
            is Home.Work -> TileFace(
                top = "오늘 운동",
                title = home.doc.title,
                line = "남은 ${home.doc.board.left.size}개",
                share = home.doc.board.share,
                button = if (home.doc.started) "이어서 하기" else "시작하기",
            )
            is Home.Done -> TileFace("오늘 운동 끝", "수고하셨어요", upcoming(home.more, today))
            is Home.Rest -> TileFace("오늘은", "쉬는 날", upcoming(home.next, today))
            is Home.Late -> TileFace(Day.near(home.doc.date, today), "못 끝낸 운동이 있어요", button = "보기")
            is Home.Pair -> TileFace("체력훈련", "폰과 연결해 주세요", button = "연결하기")
            Home.NotStarted -> TileFace("체력훈련", "아직 시작 전이에요")
            is Home.Trouble, Home.Loading -> TileFace("체력훈련", "오늘 운동 보기")
        }

        private fun upcoming(next: NextDay?, today: String): String =
            next?.let { "다음 ${Day.near(it.date, today)}\n${it.title}" } ?: ""
    }
}
