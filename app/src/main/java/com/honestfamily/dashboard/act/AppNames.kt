package com.honestfamily.dashboard.act

object AppNames {
    fun pick(names: List<String>, shown: List<Pair<String, String>>): String? {
        val wanted = names.map { plain(it) }.filter { it.isNotEmpty() }.distinct()
        val labels = shown.map { (app, label) -> app to plain(label) }.filter { it.second.isNotEmpty() }
        for (name in wanted) labels.firstOrNull { it.second == name }?.let { return it.first }
        for (name in wanted) labels.firstOrNull { bare(it.second) == bare(name) }?.let { return it.first }
        for (name in wanted.filter { long(it) }) labels.filter { name in it.second }.map { it.first }.distinct().singleOrNull()?.let { return it }
        return null
    }

    fun plain(name: String): String {
        val text = MoveRules.compact(name)
        val whole = APP.fold(text) { left, word -> left.removeSuffix(word).ifEmpty { left } }
        return SAME.fold(whole) { left, (heard, written) -> left.replace(heard, written) }
    }

    private fun bare(name: String): String = MAKERS.fold(name) { left, maker -> left.removePrefix(maker).ifEmpty { left } }

    private fun long(name: String): Boolean = name.length >= if (name.any { it in '가'..'힣' }) 2 else 4

    private val APP = listOf("어플리케이션", "애플리케이션", "어플", "앱", "app")
    private val MAKERS = listOf("samsung", "google")
    private val SAME = listOf(
        "유튜브" to "youtube",
        "유투브" to "youtube",
        "ytmusic" to "youtubemusic",
        "지니뮤직" to "genie",
        "geniemusic" to "genie",
        "지니" to "genie",
        "스포티파이" to "spotify",
        "넷플릭스" to "netflix",
        "인스타그램" to "instagram",
        "인스타" to "instagram",
        "페이스북" to "facebook",
        "카카오톡" to "kakaotalk",
        "카톡" to "kakaotalk",
        "카카오" to "kakao",
        "텔레그램" to "telegram",
        "네이버" to "naver",
        "구글" to "google",
        "삼성" to "samsung",
        "크롬" to "chrome",
        "티맵" to "tmap",
        "지도" to "map",
        "maps" to "map",
        "맵" to "map",
        "캘린더" to "calendar",
        "달력" to "calendar",
        "갤러리" to "gallery",
        "카메라" to "camera",
        "지메일" to "gmail",
        "이메일" to "email",
        "메일" to "mail",
        "노션" to "notion",
        "슬랙" to "slack",
        "티빙" to "tving",
        "웨이브" to "wavve",
        "왓챠" to "watcha",
        "디즈니플러스" to "disney",
        "disneyplus" to "disney",
        "디즈니" to "disney",
        "쿠팡" to "coupang",
        "플레이" to "play",
        "페이" to "pay",
        "멜론" to "melon",
        "벅스" to "bugs",
        "바이브" to "vibe",
        "뮤직" to "music",
        "음악" to "music",
        "노트" to "note",
        "notes" to "note",
        "계산기" to "calculator",
        "시계" to "clock",
        "날씨" to "weather",
        "설정" to "setting",
        "settings" to "setting",
        "메시지" to "message",
        "문자" to "message",
        "messages" to "message",
        "전화" to "phone",
        "연락처" to "contact",
        "contacts" to "contact",
        "인터넷" to "internet",
        "브라우저" to "browser",
    )
}
