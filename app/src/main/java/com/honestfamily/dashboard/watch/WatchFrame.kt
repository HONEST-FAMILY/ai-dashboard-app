package com.honestfamily.dashboard.watch

class WatchRow(
    val text: String?,
    val on: Boolean? = null,
    val below: String? = null,
    val icon: Icon? = null,
    val aim: Boolean = false,
    val taps: Int = 1
) {
    enum class Icon { TIP, INFO, CODE, PLUS, WIFI }
}

class WatchFrame(
    val title: String? = null,
    val top: Float = 130f,
    val cards: List<List<WatchRow>> = emptyList(),
    val footer: String? = null,
    val toast: String? = null,
    val kind: Kind = Kind.LIST
) {
    enum class Kind { LIST, ALLOW, CODE, ADDRESS, APP, READY }

    val length: Long get() = if (cards.flatten().any { it.taps > 1 }) 5_200L else 3_400L

    companion object {
        private val BLANK = WatchRow(null)

        val CONNECTIONS = WatchFrame("연결", 130f, listOf(listOf(BLANK, WatchRow("Wi-Fi", aim = true))))
        val WIFI = WatchFrame(
            "Wi-Fi", 130f,
            listOf(listOf(WatchRow("사용 중", on = true), WatchRow("우리집 와이파이", below = "연결됨", icon = WatchRow.Icon.WIFI, aim = true)))
        )
        val ABOUT = WatchFrame(
            null, 26f,
            listOf(listOf(BLANK, WatchRow("팁과 사용 방법", icon = WatchRow.Icon.TIP), WatchRow("워치 정보", icon = WatchRow.Icon.INFO, aim = true)))
        )
        val SOFTWARE = WatchFrame("워치 정보", 130f, listOf(listOf(BLANK, WatchRow("소프트웨어 정보", aim = true), BLANK)))
        val VERSION = WatchFrame(
            "소프트웨어 정보", 130f,
            listOf(listOf(WatchRow("소프트웨어 버전", aim = true, taps = 7), BLANK)),
            toast = "개발자 모드를 켰어요."
        )
        val OPTIONS = WatchFrame(
            null, 26f,
            listOf(listOf(BLANK, WatchRow("워치 정보", icon = WatchRow.Icon.INFO), WatchRow("개발자 옵션", icon = WatchRow.Icon.CODE, aim = true)))
        )
        val DEBUGGING = WatchFrame(null, 45f, listOf(listOf(WatchRow(null, on = false), WatchRow("ADB 디버깅", on = true, aim = true), WatchRow(null, on = false))))
        val KEEP_WIFI = WatchFrame(null, 45f, listOf(listOf(WatchRow(null, on = false), WatchRow("자동 Wi-Fi 끄기", on = true, aim = true), WatchRow(null, on = true))))
        val WIRELESS = WatchFrame(
            null, 26f,
            listOf(listOf(WatchRow("블루투스로 디버깅", on = false)), listOf(WatchRow("무선 디버깅", aim = true), BLANK))
        )
        val WIRELESS_ON = WatchFrame(
            "무선 디버깅", 130f,
            listOf(listOf(WatchRow("무선 디버깅", on = true, aim = true)), listOf(WatchRow("기기 이름", below = "Galaxy Watch")))
        )
        val ALLOW = WatchFrame(kind = Kind.ALLOW)
        val REGISTER = WatchFrame(
            null, 48f,
            listOf(listOf(WatchRow("IP 주소 및 포트", below = "192.168.0.12:40799"), WatchRow("새 기기 등록", icon = WatchRow.Icon.PLUS, aim = true))),
            footer = "등록된 기기"
        )
        val CODE = WatchFrame(kind = Kind.CODE)
        val CODE_ADDRESS = WatchFrame(kind = Kind.ADDRESS)
        val ADDRESS = WatchFrame(
            "무선 디버깅", 130f,
            listOf(listOf(WatchRow("기기 이름", below = "Galaxy Watch"), WatchRow("IP 주소 및 포트", below = "192.168.0.12:40799", aim = true)))
        )
        val APP = WatchFrame(kind = Kind.APP)
        val READY = WatchFrame(kind = Kind.READY)
    }
}
