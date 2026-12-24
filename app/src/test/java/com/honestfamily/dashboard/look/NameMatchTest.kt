package com.honestfamily.dashboard.look

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NameMatchTest {
    private fun score(said: String, name: String, nickname: String? = null, company: String? = null): Double =
        NameMatch.score(Called.of(said), Called.of(name), nickname?.let { Called.of(it) }, company?.let { Called.of(it) })

    private fun same(said: String, name: String) = assertEquals("$said / $name", 1.0, score(said, name), 0.0)

    private fun strong(said: String, name: String, nickname: String? = null, company: String? = null) {
        val mark = score(said, name, nickname, company)
        assertTrue("$said / $name = $mark", mark in 0.9..0.99)
    }

    private fun alike(said: String, name: String) {
        val mark = score(said, name)
        assertTrue("$said / $name = $mark", mark in 0.7..0.8901)
    }

    private fun other(said: String, name: String) {
        val mark = score(said, name)
        assertTrue("$said / $name = $mark", mark < 0.7)
    }

    @Test
    fun `the same name is one`() {
        same("김휘균", "김휘균")
        same("김휘균", " 김 휘균 ")
        same("Kim Hana", "kim hana")
        same("엄마", "엄마")
        same("한빛디자인", "한빛 디자인")
        same("김사장님", "김사장")
        same("김휘균", "★김휘균★")
        same("김휘균", "\u1100\u1175\u11b7\u1112\u1171\u1100\u1172\u11ab")
        same("엘지전자", "LG전자")
        same("케이티", "KT")
    }

    @Test
    fun `titles, brackets and company marks do not count`() {
        same("김휘균 대리님", "김휘균")
        same("김휘균", "김휘균 대리")
        same("김휘균", "김휘균대리님")
        same("김휘균 씨", "김휘균(대표)")
        same("김휘균님", "김휘균 [실장]")
        same("김휘균 사장님", "김휘균사장님")
        same("한빛디자인", "(주)한빛디자인")
        same("주식회사 한빛디자인", "㈜한빛디자인")
        same("박보람 센터장", "박보람 센터장님")
        same("김태형", "김태형 과장")
    }

    @Test
    fun `another title is a little less than the same title`() {
        same("김민수 대리", "김민수 대리")
        assertTrue(score("김민수 대리", "김민수 과장") in 0.97..0.99)
        assertTrue(score("김민수 대리", "김민수") > score("김민수 대리", "김민수 과장"))
    }

    @Test
    fun `a company around the name still finds the person`() {
        strong("김휘균", "한빛디자인 김휘균 대리")
        strong("김휘균", "김휘균_한빛디자인")
        strong("김휘균", "김휘균(한빛디자인)")
        strong("김휘균", "한빛김휘균대리")
        strong("한빛디자인 김휘균 대리", "김휘균")
        same("한빛디자인 김휘균", "김휘균 과장(한빛디자인)")
        assertEquals(1.0, score("한빛디자인 김휘균", "김휘균", company = "(주)한빛디자인"), 0.0)
        strong("한빛디자인", "김휘균", company = "주식회사 한빛디자인")
        strong("한빛디자인", "박보람 한빛디자인 팀장")
        strong("신한은행", "신한은행 콜센터")
    }

    @Test
    fun `a name without the surname is found`() {
        strong("휘균", "김휘균")
        strong("휘균", "김휘균 대리")
        strong("휘균", "한빛 김휘균")
        strong("김휘균", "휘균")
        strong("김휘균", "휘균이")
        strong("김휘균", "휘균이형")
        strong("휘균이", "김휘균")
        strong("지영", "남궁지영")
        strong("민수", "민수형")
        strong("보람", "김보람", nickname = null)
    }

    @Test
    fun `nicknames and jobs are looked at`() {
        assertEquals(1.0, score("짱구", "김휘균", nickname = "짱구"), 0.0)
        strong("세무사님", "이영희 세무사")
        strong("원장님", "하나치과 박보람 원장")
        same("큰누나", "큰누나")
    }

    @Test
    fun `names that sound alike are found but never taken as the same`() {
        listOf(
            "김희균" to "김휘균", "김혜진" to "김해진", "최재영" to "최제영", "박병준" to "박평준", "이상훈" to "이상운",
            "정성현" to "정승현", "류지원" to "유지원", "곽민정" to "각민정", "권도윤" to "건도윤", "신동욱" to "신동옥",
            "임하늘" to "임하는", "남궁민" to "남공민", "조은희" to "조은히", "김민재" to "김민제", "강태호" to "강태오",
            "윤서연" to "윤서현", "문채원" to "문재원", "전지현" to "정지현", "안민수" to "한민수", "최민" to "채민",
            "이예림" to "이혜림", "노유진" to "로유진", "김지영" to "김지연", "한빛디자인" to "한빗디자인", "플라워팩토리" to "플라워펙토리",
            "박민수" to "방민수", "백현우" to "배켠우", "선우진" to "서누진", "장류진" to "장뉴진", "신라상사" to "실라상사",
            "희균" to "김휘균", "김희균 대리" to "한빛 김휘균 대리",
        ).forEach { (said, name) ->
            alike(said, name)
            alike(name, said)
        }
    }

    @Test
    fun `other people with close names stay lower`() {
        listOf(
            "김민수" to "김민서", "이정민" to "이정빈", "박지훈" to "박지원", "최수진" to "최수민", "김영희" to "김영호",
            "이민호" to "이민우", "정은지" to "정은주", "김태희" to "김태형", "한지민" to "한지은", "오세훈" to "오세현",
            "김철수" to "김철우", "박서준" to "박서진", "김민수" to "심민수", "김민수" to "이민수", "은행" to "은혜",
            "택배" to "태백산장", "지훈" to "지은", "김보람" to "박보람",
        ).forEach { (said, name) ->
            other(said, name)
            other(name, said)
        }
    }

    @Test
    fun `clearly different names are not sent at all`() {
        listOf(
            "김휘균" to "박보람", "김휘균" to "최은지", "한빛디자인" to "가람인쇄", "엄마" to "아빠", "은행" to "김철수",
            "김휘균" to "", "김휘균" to "010-1234-5678", "이" to "김이박", "최수진" to "최수민",
        ).forEach { (said, name) -> assertEquals("$said / $name", 0.0, score(said, name), 0.0) }
    }

    @Test
    fun `when several people are close the right one comes first`() {
        fun order(said: String, vararg names: String) = names.sortedByDescending { score(said, it) }
        assertEquals("이민호", order("이민호", "이민우", "이민호", "임민호", "이민오").first())
        assertEquals("김지영", order("김지영", "김지연", "김지영", "김지형", "김지은").first())
        assertEquals("김민수 대리", order("김민수 대리", "김민수 과장", "김민수 대리", "김민서 대리").first())
        assertEquals("김휘균", order("김희균", "김민균", "김휘균", "김희선", "박휘균").first())
        assertEquals("한빛디자인 김민수", order("한빛디자인 김민수", "김민수", "한빛디자인 박보람", "한빛디자인 김민수").first())
        assertTrue(score("한빛디자인 김민수", "한빛디자인 박보람") < 0.7)
    }

    private fun family(said: String, name: String, company: String? = null): Double =
        NameMatch.family(Called.of(said), Called.of(name), company?.let { Called.of(it) })

    @Test
    fun `a surname and a title find everyone with both`() {
        listOf(
            "이 대리" to "이준혁 대리", "이 대리" to "한컴 이소민 대리", "이대리님" to "이준혁대리", "이 대리" to "이대리님 가온테크",
            "오 과장" to "오세진 과장(가온)", "김 대리님" to "김민서 대리", "문 팀장님" to "문정아 팀장", "서 대표님" to "꽃집 서동희 대표",
            "서 대표님" to "서동희 대표이사", "강 교수님" to "강만석 교수님 한라대", "강 교수님" to "강만석 부교수", "양 실장님" to "성수 부동산 양실장",
            "김 상무님" to "김철수 상무이사", "박 원장님" to "박보람 대표원장", "이 사장님" to "이민호 사장", "이사장님" to "이민호 사장님",
            "김 부사장님" to "김철수 부사장", "최 PD님" to "최민재 피디", "유 주무관님" to "조달 유세라 주무관", "이 선배" to "이광호 선배",
            "이 대리" to "이솔 대리",
        ).forEach { (said, name) -> assertEquals("$said / $name", 0.96, score(said, name), 0.0) }
        same("이 대리", "이대리님")
        same("이대리", "이 대리")
        same("이사장님", "이 사장")
    }

    @Test
    fun `the title may be written with the company`() {
        assertEquals(0.96, score("이 대리", "이준혁", company = "한컴 대리"), 0.0)
        assertEquals(0.96, score("문 팀장님", "문정아", company = "디자인팀 팀장"), 0.0)
        assertEquals(0.96, score("서 대표님", "서동희", company = "대표이사"), 0.0)
        strong("세무사님", "이정미", company = "세무법인 한결 세무사")
        assertEquals(0.0, score("한 대리", "김철수", company = "한빛샵 대리"), 0.0)
    }

    @Test
    fun `the same surname with another title is only a last resort`() {
        listOf("이 대리" to "이준혁 과장", "이대리" to "이대표", "김 사장님" to "김차장", "이 대리" to "이 과장", "오 과장" to "오세진", "김 대리님" to "박소율 대리", "이 대리" to "김이박").forEach { (said, name) ->
            assertEquals("$said / $name", 0.0, score(said, name), 0.0)
        }
        assertEquals(0.64, family("이 대리", "이준혁 과장"), 0.0)
        assertEquals(0.64, family("오 과장", "오세진"), 0.0)
        assertEquals(0.0, family("김 대리님", "박소율 대리"), 0.0)
        assertEquals(0.0, family("김휘균 대리", "김민수 대리"), 0.0)
        assertEquals(0.0, family("대리님", "김민수 대리"), 0.0)
    }

    @Test
    fun `a surname that sounds alike comes with the same title only`() {
        alike("전 대리님", "정민수 대리")
        alike("신 과장", "심우진 과장")
        alike("최 팀장님", "채은수 팀장")
        assertEquals(0.0, score("전 대리님", "정민수 과장"), 0.0)
    }

    @Test
    fun `the company tells two people with one surname and title apart`() {
        assertEquals(0.96, score("가온테크 이 대리", "이준혁 대리", company = "(주)가온테크"), 0.0)
        assertEquals(0.96, score("가온테크 이대리님", "가온테크 이준혁 대리"), 0.0)
        assertEquals(0.96, score("가온테크 이 대리", "이준혁", company = "가온테크 대리"), 0.0)
        assertEquals(0.9, score("가온테크 이 대리", "이소민 대리"), 0.0)
        assertEquals(0.8, score("가온테크 이 대리", "이소민 대리", company = "새벽유통"), 0.0)
        assertEquals(0.8, score("가온테크 이 대리", "새벽유통 이소민 대리"), 0.0)
        assertEquals(0.66, score("가온테크 이 대리", "김민수 과장", company = "가온테크"), 0.0)
        assertEquals(0.8, family("가온테크 이 대리", "이도연 과장", "가온테크"), 0.0)
        assertEquals(0.0, family("가온테크 이 대리", "이도연 과장", "새벽유통"), 0.0)
    }

    @Test
    fun `a company and a title point at the one with that title`() {
        assertEquals(0.96, score("새벽유통 대표님", "서동희", company = "새벽유통 대표"), 0.0)
        assertEquals(0.96, score("새벽유통 대표님", "새벽유통 서동희 대표"), 0.0)
        assertEquals(0.9, score("새벽유통 대표님", "정민수 과장", company = "새벽유통"), 0.0)
        assertEquals(0.9, score("새벽유통 대표님", "정민수", company = "새벽유통"), 0.0)
        assertEquals(0.96, score("한라대 교수님", "강만석 교수님 한라대"), 0.0)
        assertEquals(0.9, score("한라대 교수님", "고은별 선생님", company = "한라대학교"), 0.0)
        assertEquals(0.96, score("휘균 대리님", "김휘균 대리"), 0.0)
        assertEquals(0.9, score("휘균 대리님", "이휘균 과장"), 0.0)
        same("하나치과 원장님", "하나치과")
        same("최민 대리", "최민")
    }

    @Test
    fun `a full name is not taken for a surname and a title`() {
        same("박보람 이사장님", "박보람 이사장")
        assertTrue(score("이 사장님", "박보람 이사장") <= 0.9)
        assertEquals(0.0, score("박보람 이사장님", "이민호 사장"), 0.0)
        same("김철수 상무이사", "김철수")
        same("김휘균 책임연구원", "김휘균 책임")
    }

    @Test
    fun `someone saved as the owner is close when called the representative`() {
        assertEquals(0.8, family("이 대표님", "이도현 사장님"), 0.0)
        assertEquals(0.8, family("이 사장님", "이도현", "새벽유통 대표이사"), 0.0)
        assertEquals(0.8, family("윤 대표", "한빛설비윤재호사장"), 0.0)
        assertEquals(0.0, score("이 대표님", "이도현 사장님"), 0.0)
        assertEquals(0.64, family("이 대표님", "이도연 과장"), 0.0)
        assertEquals(0.64, family("이 과장님", "이도현 사장님"), 0.0)
        assertEquals(0.0, family("김 대표님", "이도현 사장님"), 0.0)
    }

    @Test
    fun `a company written right before the name does not hide the surname`() {
        for (name in listOf("가온테크김휘균대리", "가온김대리", "가온테크김대리", "한컴김대리", "KT김대리", "가온테크 본사김대리님")) {
            assertEquals(name, 0.96, score("김 대리", name), 0.0)
            assertEquals(name, 0.0, score("박 대리", name), 0.0)
            assertEquals(name, 0.64, family("김 과장", name), 0.0)
        }
        assertEquals(0.96, score("가온테크 김 대리", "가온테크김휘균대리"), 0.0)
        assertEquals(0.96, score("한컴 이 차장님", "한컴이차장"), 0.0)
        assertEquals(0.96, score("이 대리", "한컴이준혁대리"), 0.0)
        assertEquals(0.96, score("오 과장", "태한건설오과장"), 0.0)
        assertEquals(0.0, score("정 과장", "김민정과장"), 0.0)
        assertEquals(0.0, score("우 대리", "가온테크이지우대리"), 0.0)
        assertEquals(0.0, score("한 사장님", "대한건설사장"), 0.0)
        assertEquals(0.0, score("한 사장님", "홍길동 대한건설사장"), 0.0)
        same("한컴이준혁대리", "한컴이준혁대리")
    }

    @Test
    fun `letters and the way they are read are one name`() {
        listOf(
            "KT" to "케이티", "LG" to "엘지", "SK" to "에스케이", "NH" to "엔에이치", "KB" to "케이비", "BC" to "비씨", "CJ" to "씨제이", "GS" to "지에스",
            "IBK" to "아이비케이", "KCC" to "케이씨씨", "SK텔레콤" to "에스케이텔레콤", "BC카드" to "비씨카드",
        ).forEach { (letters, read) ->
            for ((said, name) in listOf(letters to read, read to letters)) {
                same(said, name)
                same(said, "(주)$name")
                same(said, "㈜$name")
                same("주식회사 $said", "$name(주)")
            }
        }
    }

    @Test
    fun `five thousand names are compared quickly`() {
        val first = "김이박최정강조윤장임한오서신권황안송류전"
        val middle = "민지현서준도하은수영재성우진유나태경보혜"
        val last = "수영호진희연우현민아원정훈선규빈람은주찬"
        val names = (0 until 5_000).map { "${first[it % 20]}${middle[it / 20 % 20]}${last[it / 400 % 20]}" + if (it % 3 == 0) " 대리" else "" }
        val took = (1..3).minOf {
            val began = System.nanoTime()
            val found = names.count { score("김휘균", it) >= NameMatch.LEAST }
            assertTrue("$found", found < 50)
            (System.nanoTime() - began) / 1_000_000
        }
        assertTrue("$took ms", took < 1_000)
    }
}
