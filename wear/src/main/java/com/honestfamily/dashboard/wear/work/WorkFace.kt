package com.honestfamily.dashboard.wear.work

import com.honestfamily.dashboard.wear.workout.TileFace

object WorkFace {
    private const val NAME = "업무"

    fun of(home: WorkHome): TileFace = when (home) {
        is WorkHome.Ready -> of(home.lineup, home.now)
        is WorkHome.Pair -> TileFace(NAME, "폰과 연결해 주세요", button = "연결하기")
        is WorkHome.Trouble, WorkHome.Loading -> TileFace(NAME, "오늘 할 일 보기")
    }

    private fun of(line: Lineup, now: Long): TileFace {
        val first = line.mine.firstOrNull()
        val busy = if (line.busy.isEmpty()) null else "AI가 ${line.busy.size}개 하는 중"
        if (first != null) {
            return TileFace(
                top = "$NAME 남은 ${line.left}개",
                title = first.title,
                line = WorkText.brief(first, now, first.id in line.fresh) ?: busy ?: "",
                share = line.share,
                big = false,
                name = first.project.orEmpty(),
            )
        }
        if (busy != null) return TileFace(NAME, "지금 할 일은 없어요", busy, line.share, big = false)
        val next = if (line.tomorrow.isEmpty()) "" else "내일 할 일 ${line.tomorrow.size}개"
        return TileFace(NAME, if (line.done.isEmpty()) "오늘 할 일이 없어요" else "오늘 할 일을 다 했어요", next)
    }
}
