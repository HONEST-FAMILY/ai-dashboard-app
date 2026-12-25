package com.honestfamily.dashboard.act

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class MoveBookTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val first = File("src/main/assets/moves.json").readText()

    private fun book(name: String = "moves.json") = MoveBook(File(folder.root, name)) { first }

    private val songs by lazy { book().now(playing = true, titles = true) }
    private val quiet by lazy { book().now(playing = false) }
    private val ringing by lazy { book().now(playing = false, ringing = true) }

    private fun heard(id: String, among: List<Move>, vararg texts: String) {
        val book = book()
        val wrong = texts.filter { book.match(it, among)?.id != id }.map { "$it -> ${book.match(it, among)?.id}" }
        assertEquals(id, emptyList<String>(), wrong)
    }

    private fun ignored(vararg texts: String) {
        val book = book()
        val all = book.moves.filter { it.id != "clock_stop" }
        val wrong = texts.filter { book.match(it, all) != null }.map { "$it -> ${book.match(it, all)?.id}" }
        assertEquals(emptyList<String>(), wrong)
    }

    @Test
    fun `every written line finds its own move and no other`() {
        val book = book()
        book.moves.forEach { move ->
            move.words.forEach { words ->
                val others = book.moves.filter { it.id != move.id && setOf(it.id, move.id) != setOf("pause", "clock_stop") }
                assertEquals(words, move.id, book.match(words, listOf(move))?.id)
                assertNull(words, book.match(words, others)?.id)
            }
        }
    }

    @Test
    fun `there are enough lines for each move`() {
        assertEquals(listOf("next", "previous", "pause", "play", "louder", "quieter", "playing", "clock_stop"), book().moves.map { it.id })
        book().moves.forEach { assertTrue(it.id, it.words.size >= 20 && it.words.distinct().size == it.words.size) }
    }

    @Test
    fun `the next song`() = heard(
        "next", songs,
        "다음 곡", "다음곡", "다음 노래", "다음 음악", "다음 곡 들려줘", "다음곡 들려 주세요", "다음 노래 틀어줄래?", "다음 노래 좀 틀어 줘", "야 다음 노래", "이제 다음 곡 틀어 봐",
        "그냥 다음 곡 틀어", "헤이 어니스트 다음 곡", "어니스트야 다음 노래 틀어 줘", "다음 곡으로", "다음 곡으로 넘겨", "다음 곡으로 넘어가", "다음 노래로 넘어가 줘", "다음 걸로 넘겨 줘", "다음 거 틀어 줘", "다음 꺼 들려줘",
        "다음 곡 재생", "다음 곡 재생해 줘", "다음 곡 플레이", "다음 음악 틀어 주세요", "넘겨", "넘겨 줘", "넘겨 줘요", "넘겨라", "이거 넘겨", "이 노래 넘겨 줘", "노래 넘겨", "노래 좀 넘겨 줘", "곡 넘겨 줘",
        "노래 바꿔", "노래 좀 바꿔 줘", "이 노래 좀 바꿔 줄래", "딴 노래", "다른 노래", "다른 노래 틀어 줘", "딴 노래로 바꿔 줘", "다른 곡으로 넘겨 줘", "딴 거 틀어", "다른 거 틀어 줘", "다른 걸로 틀어 줘",
        "이거 말고 딴 거", "이거 말고 다른 거", "이거 말고 딴 거 틀어 줘", "이거 말고 다른 노래", "이 노래 말고 다른 노래 틀어 줘", "이 노래 말고 다음 노래", "야 이거 말고 딴 거 좀 틀어 봐", "아니 이거 말고 다음 노래",
        "스킵", "스킵해", "스킵해 줘", "이거 스킵", "이 노래 스킵해 줘", "노래 건너뛰어", "이 곡 건너뛰어 줘", "다음 영상", "다음 동영상 틀어 줘", "다음 영상 보여 줘", "다음 곡 틀어 줄 수 있어?", "다음 곡 부탁해", "다음 곡, 빨리!", "담 노래 틀어 줘", "다음 곡으로 가자", "다음 노래 틀자", "노래 바꾸자",
        "어 다음 곡 들려 줘 봐", "아 다음 노래로 가 줘", "빨리 다음 곡", "다음 곡 지금 바로",
    )

    @Test
    fun `the song before`() = heard(
        "previous", songs,
        "이전 곡", "이전곡 들려줘", "이전 노래", "이전 노래 틀어 줘", "이전 노래 다시 틀어 줘", "이전 곡으로", "이전 곡으로 돌아가", "이전 곡으로 돌아가 줘", "이전 노래로 가 줘", "이전 걸로 돌려 줘", "이전 거 틀어 줘",
        "앞 곡", "앞 노래 틀어 줘", "앞에 노래 틀어 줘", "앞 곡으로 가 줘", "지난 곡 틀어 줘", "아까 그 노래", "아까 그 노래 틀어 줘", "아까 그 곡 다시 틀어 줘", "야 아까 그 노래 좀 틀어 봐", "아까 노래 다시 틀어 줘", "아까 나온 노래 틀어 줘",
        "방금 그 노래 다시 틀어 줘", "방금 전 노래 틀어 줘", "방금 지나간 노래 틀어 줘", "바로 전 노래 틀어 줘", "이전 영상", "이전 영상 틀어 줘", "이제 이전 곡 틀어 주세요", "이전 음악 재생해 줘",
    )

    @Test
    fun `stop the song`() = heard(
        "pause", songs,
        "멈춰", "멈춰 줘", "멈춰라", "좀 멈춰 봐", "정지", "일시정지", "일시 정지 해 줘", "잠깐 멈춰", "잠깐 멈춰 줘", "잠시 멈춰 주세요", "노래 멈춰", "음악 멈춰 줘", "노래 정지", "노래 스톱", "음악 중지해 줘", "이 노래 멈춰 줘",
        "노래 꺼", "노래 꺼 줘", "노래 끄자", "음악 멈추자", "음악 좀 꺼 줘", "이제 노래 꺼 줘", "노래 잠깐 꺼 줘", "노래 그만", "노래 그만 틀어", "그만 들을래", "스톱", "스탑해 줘", "영상 멈춰", "영상 꺼 줘", "유튜브 멈춰 줘", "유튜브 꺼 줘", "지금 나오는 노래 꺼 줘", "재생 멈춰",
    )

    @Test
    fun `go on playing`() = heard(
        "play", quiet,
        "노래 틀어 줘", "노래 틀어", "음악 틀어 줘", "음악 좀 틀어 줄래", "노래 켜 줘", "음악 켜", "노래 들려줘", "노래 다시 틀어 줘", "음악 다시 켜 줘", "다시 틀어 줘", "이어서 틀어 줘", "계속 틀어 줘", "노래 계속 틀어 줘", "재생", "재생해 줘", "다시 재생해 줘",
        "이어서 재생", "듣던 노래 틀어 줘", "듣던 거 이어서 틀어 줘", "아까 듣던 노래 다시 틀어 줘", "아까 듣던 거 틀어", "야 노래 틀어", "이제 노래 좀 틀어 줘", "영상 이어서 틀어 줘", "멈춘 노래 다시 틀어 줘",
    )

    @Test
    fun `louder and quieter`() {
        heard(
            "louder", songs,
            "소리 키워", "소리 키워 줘", "소리 키우자", "노래 좀 키워 줘", "노래 소리 올려 줘", "사운드 업", "소리 좀 키워 줘", "소리 좀 더 키워 줘", "소리 조금만 키워 줘", "소리 더 크게", "소리 크게", "소리 크게 해 줘", "소리를 키워 줘", "소리 높여 줘", "소리 올려 줘", "볼륨 올려", "볼륨 좀 올려 줘", "볼륨 업", "볼륨업", "볼륨 높여 줘",
            "음량 올려 줘", "더 크게", "좀 더 크게 틀어 줘", "크게 틀어 줘", "노래 크게 틀어 줘", "노래 소리 키워 줘", "음악 소리 좀 키워 줘", "음악 크게 해 줘", "영상 소리 키워 줘", "유튜브 소리 키워 줘", "이 노래 크게 틀어 줘", "야 소리 좀 키워 봐",
        )
        heard(
            "quieter", songs,
            "소리 줄여", "소리 줄여 줘", "소리 줄이자", "노래 좀 줄여 줘", "음악 소리 내려 줘", "소리 좀 줄여 줘", "소리 조금만 줄여 줘", "소리 더 줄여 줘", "소리 작게", "소리 작게 해 줘", "소리 낮춰 줘", "소리 내려 줘", "볼륨 내려 줘", "볼륨 다운", "볼륨 낮춰", "볼륨 줄여 줘", "음량 줄여 줘", "더 작게",
            "작게 틀어 줘", "노래 작게 틀어 줘", "노래 소리 줄여 줘", "음악 소리 좀 줄여 줘", "음악 작게 해 줘", "영상 소리 줄여 줘", "유튜브 소리 줄여 줘", "조용하게 틀어 줘",
        )
    }

    @Test
    fun `what is playing`() = heard(
        "playing", songs,
        "이 노래 뭐야", "이 노래 뭐야?", "이 곡 뭐지", "이 노래 뭐예요", "이거 무슨 노래야", "이거 뭔 노래야", "무슨 노래야", "무슨 노래지", "이게 무슨 곡이야", "지금 나오는 노래 뭐야", "지금 나오는 노래가 뭐야", "지금 무슨 노래 나와", "이 노래 제목 뭐야",
        "이 노래 제목이 뭐야", "노래 제목 뭐야", "노래 제목 좀 알려 줘", "이 노래 제목 알려 줄래", "지금 나오는 노래 제목이 뭐야", "누구 노래야", "이거 누구 노래야", "이 노래 누가 불렀어", "이 노래 가수 누구야", "이 노래 가수가 누구야", "이 노래 이름이 뭐야",
        "야 이 노래 뭐야", "근데 이 노래 뭐야",
    )

    @Test
    fun `a ringing clock is stopped first`() {
        heard("clock_stop", ringing, "그만", "꺼 줘", "꺼", "멈춰", "알람 꺼 줘", "알람 좀 꺼 줘", "타이머 꺼 줘", "그만 울려", "알았어", "알았어 그만", "됐어", "시끄러워", "야 좀 꺼 봐", "그만해", "이제 그만", "정지")
        heard("clock_stop", book().now(playing = true, ringing = true), "멈춰", "정지")
        heard("pause", songs, "멈춰", "정지")
        assertTrue(quiet.none { it.id == "clock_stop" })
    }

    @Test
    fun `work and life are not songs`() = ignored(
        "다음 일정 뭐야", "다음 일정", "다음 일정 알려 줘", "다음 주에 뭐 있어", "다음 주 일정 알려 줘", "다음 주 수요일", "다음 달 매출 얼마야", "다음 달 일정", "다음 미팅 언제야", "다음 미팅 어디서 해", "다음 회의 몇 시야", "다음 거", "다음", "다음에 할게", "다음에 뭐 해",
        "다음 운동 뭐야", "다음 이슈 보여 줘", "다음 이슈 뭐야", "다음 고객 누구야", "다음 거 지워 줘", "다음 거 뭐야", "다음 곡 뭐야", "다음 곡은", "다음 곡 제목 알려 줘", "다음 노래 뭐 나와", "다음 노래 틀지 마", "다음 역이 어디야", "다음 단계 알려 줘", "다음 기차 몇 시야",
        "이전 이슈", "이전 이슈 보여 줘", "이전 이슈 닫아 줘", "이전 일정 지워 줘", "이전 대화 보여 줘", "이전", "이전 거", "이전 거 지워 줘", "이전 버전으로 돌려 줘", "이전 견적 얼마였지", "이전 화면으로 가 줘", "이전으로 되돌려 줘", "아까 그 이슈", "아까 그 문자 읽어 줘",
        "아까 그 고객 누구야", "아까 말한 거 취소해", "아까 그거 뭐였지", "아까 그 노래 제목이 뭐였지", "방금 거 되돌려 줘", "방금 온 문자 읽어 줘", "방금 통화한 거 이슈로 분석해 줘", "방금 그거 취소해 줘", "앞에 거 취소해 줘", "지난 달 매출 알려 줘", "지난 주에 뭐 했어",
        "소리 키우는 이슈 만들어", "소리 키우는 이슈 만들어 줘", "소리 줄이는 기능 넣어 줘", "소리 안 난다는 이슈 있어", "소리 키우지 마", "소리 꺼 줘", "소리 켜 줘", "소리가 안 나", "소리 나게 해 줘", "볼륨 버튼 고치라고 해", "볼륨 조절 이슈 만들어 줘", "볼륨 얼마야", "볼륨 50으로 해 줘",
        "알람 소리 키워 줘", "벨소리 키워 줘", "벨소리 줄여 줘", "전화 소리 키워 줘", "알림 소리 줄여 줘", "티비 소리 줄여 줘", "글씨 크게 해 줘", "글씨 키워 줘", "버튼 크게 해 달라고 해", "사진 크게 보여 줘", "키워 줘", "줄여 줘", "올려 줘", "내려 줘", "바로 올려 줘", "운영에 올려 줘",
        "가격 올려 줘", "가격 내려 줘", "이 글 줄여 줘", "마감 늦춰 줘", "중요도 높여 줘", "중요도 낮춰 줘", "예산 줄여 줘",
        "작업 멈춰 줘", "작업 멈춰", "그 이슈 멈춰 줘", "멈춰 있는 작업 알려 줘", "멈춘 이슈 뭐 있어", "멈추지 마", "타이머 멈춰 줘", "운동 멈춰 줘", "광고 꺼 줘", "광고 멈춰 줘", "광고 정지해 줘", "듣기 꺼 줘", "꺼 줘", "꺼", "켜 줘", "불 꺼 줘", "에어컨 꺼 줘", "알람 꺼 줘", "알림 꺼 줘",
        "와이파이 꺼 줘", "블루투스 켜 줘", "티비 켜 줘", "그만", "그만해", "그만둘래", "이제 그만", "잠깐", "잠깐만", "잠시만", "조용히 해", "됐어", "취소", "취소해 줘", "아니야 됐어", "알았어", "고마워",
        "넘겨 준 자료 어디 있어", "지훈이한테 넘겨 줘", "휘균이한테 넘겨", "이 일정 지훈이한테 넘겨 줘", "이슈 넘겨 줘", "일정 넘겨 줘", "내일로 넘겨 줘", "응 넘겨 줘", "네 멈춰 줘", "다음 주로 넘겨 줘", "이거 지훈이 넘겨 줘", "이번 건 넘어가자", "이건 넘어가", "패스", "패스할게", "건너뛰어 줘", "오늘 운동 건너뛰어 줘",
        "이거 말고 딴 이슈", "이거 말고 다른 일정", "이거 말고 다른 거 있어", "딴 거", "딴 거 물어볼게", "다른 거", "다른 거 뭐 있어", "다른 일정 알려 줘", "다른 이슈 보여 줘", "이거 말고", "노래 제목 바꾸는 이슈 만들어 줘", "음악 앱 만드는 프로젝트 있어", "음악 학원 홈페이지 견적", "노래방 앱 이슈",
        "노래 주문 앱 이슈 만들어 줘", "뮤직비디오 외주 일정", "음악 저작권 확인해 줘", "아이유 노래 틀어 줘", "비 오는 날 노래 틀어 줘", "신나는 노래 틀어 줘", "운동할 때 듣는 노래 틀어 줘", "유튜브에서 사바하 틀어 줘", "넷플릭스 사바하 열어 줘", "밤편지 틀어 줘", "전곡 재생", "전곡 틀어 줘", "전곡 반복해 줘",
        "한 곡 반복해 줘", "노래 반복해 줘", "노래 처음부터 틀어 줘", "이 노래 저장해 줘", "이 노래 좋아요 눌러 줘", "이 노래 가사 알려 줘", "노래 틀지 마", "노래 끄지 마", "노래 걸로 해 줘", "영상 걸로 해 줘", "유튜브 걸로 해 줘", "음악 올려 줘", "노래 내려 줘", "영상 올려 줘", "영상 내려 줘", "노래 업데이트", "음악 업로드", "노래 찾아 줘", "음악 앱 열어 줘", "유튜브 열어 줘", "유튜브 켜 줘", "유튜브 틀어 줘", "지니 틀어 줘", "스포티파이 열어 줘",
        "다시 들려 줘", "다시 말해 줘", "다시 읽어 줘", "다시 켜 줘", "계속해 줘", "계속해", "계속 읽어 줘", "이어서 해 줘", "이어서 말해 줘", "틀어 줘", "들려 줘", "보여 줘", "영상 편집 이슈 만들어 줘", "영상 외주 견적 얼마야", "다음 영상 언제 올려", "다음 영상 촬영 일정", "이전 영상 조회수 알려 줘",
        "이 노래 뭐야 그리고 내일 일정 알려 줘", "노래 꺼 줘 그리고 내일 일정 알려 줘", "제목 뭐야", "제목이 뭐야", "이 이슈 제목 뭐야", "이거 뭐야", "이거 누구야", "누구야", "누구 거야", "가수 누구야", "이거 누가 했어", "지금 뭐 해", "지금 몇 시야", "지금 나오는 거 뭐야",
        "3분 타이머", "삼십 분 뒤에 알려 줘", "내일 일곱 시에 깨워 줘", "엄마한테 전화해 줘", "김치찌개 레시피 알려 줘", "오늘 날씨 어때", "서울역까지 길 알려 줘", "정지훈 대표 전화번호", "정지 상태인 광고 알려 줘", "스톱워치 켜 줘", "스킵 버튼 이슈", "크게 상관없어", "작게 만들어 줘", "재생 목록 보여 줘", "재생 버튼 이슈 만들어 줘",
        "", " ", "?", "어", "음", "좀", "헤이 어니스트", "어니스트",
    )

    @Test
    fun `a name alone may go on, a full request does not`() {
        val book = book()
        listOf("다음 곡", "이전 노래", "아까 그 노래", "이거 말고 딴 거", "다음 영상", "다음 곡 좀", "다음 노래 빨리").forEach { assertFalse(it, book.find(it)!!.whole) }
        listOf("다음 곡 틀어 줘", "다음 곡으로", "다음 곡 부탁해", "다음 곡 좀 부탁해", "멈춰 좀", "넘겨", "스킵", "멈춰", "소리 키워", "이 노래 뭐야", "노래 그만").forEach { assertTrue(it, book.find(it)!!.whole) }
    }

    @Test
    fun `what fits depends on the sound`() {
        assertEquals(listOf("next", "previous", "pause", "louder", "quieter", "playing"), songs.map { it.id })
        assertEquals(listOf("play"), quiet.map { it.id })
        assertEquals(listOf("clock_stop", "play"), ringing.map { it.id })
        assertTrue(book().now(playing = true).none { it.id == "playing" })
        assertTrue(songs.all { it.music && it.doing.sound == "done" && it.doing.key == it.id && !it.doing.unlocked })
    }

    @Test
    fun `what the server sends is kept`() {
        val book = book()
        assertEquals("7.0-1", book.version)
        assertFalse(book.keep(null))
        assertFalse(book.keep(JSONObject("""{"same":true}""")))
        assertFalse(book.keep(JSONObject("""{"version":"9","moves":[]}""")))
        assertFalse(book.keep(JSONObject("""{"version":"9","moves":[{"id":"next","words":["다음 곡"],"music":true,"acts":[]}]}""")))
        assertEquals("7.0-1", book.version)
        val row = JSONObject().put("id", "next").put("words", JSONArray(listOf("옆 노래"))).put("music", true)
            .put("acts", JSONArray("""[{"tries":[{"act":"session","do":"next"},{"act":"key","key":"next"}]}]"""))
        assertTrue(book.keep(JSONObject().put("version", "8").put("moves", JSONArray(listOf(row)))))
        listOf(book, book()).forEach {
            assertEquals("8", it.version)
            assertEquals("next", it.match("옆 곡 좀")?.id)
            assertNull(it.match("다음 곡"))
            assertEquals(listOf("session", "key"), it.moves.single().doing.steps.single().tries.map { act -> act.name })
            assertEquals("com.spotify.music", it.apps["spotify"])
        }
    }

    @Test
    fun `a page without limits keeps the first ones`() {
        val moves = JSONObject(first).getJSONArray("moves")
        (0 until moves.length()).forEach { moves.getJSONObject(it).remove("only") }
        val book = book()
        assertTrue(book.keep(JSONObject().put("version", "9").put("moves", moves).put("rules", JSONObject.NULL).put("apps", JSONObject.NULL)))
        assertEquals("9", book.version)
        assertEquals(listOf("play"), book.now(playing = false).map { it.id })
        assertTrue(book.now(playing = true, titles = true).none { it.id == "play" || it.id == "clock_stop" })
        assertEquals(listOf("clock_stop", "play"), book.now(playing = false, ringing = true).map { it.id })
        assertEquals("next", book.match("다음 곡 좀 틀어 줘")?.id)
    }

    @Test
    fun `a broken page is read as the first one`() {
        File(folder.root, "moves.json").writeText("{\"version\":\"8\",\"mov")
        assertEquals("7.0-1", book().version)
        assertEquals("next", book().match("다음 곡")?.id)
    }

    @Test
    fun `long talk is not measured`() {
        val began = System.nanoTime()
        assertNull(book().match("좀 ".repeat(500) + "다음 곡"))
        assertNull(book().match("좀 이제 그냥 ".repeat(6) + "다음"))
        assertTrue((System.nanoTime() - began) / 1_000_000 < 1_500)
    }
}
