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

    @Test
    fun `five thousand names are compared quickly`() {
        val first = "김이박최정강조윤장임한오서신권황안송류전"
        val middle = "민지현서준도하은수영재성우진유나태경보혜"
        val last = "수영호진희연우현민아원정훈선규빈람은주찬"
        val names = (0 until 5_000).map { "${first[it % 20]}${middle[it / 20 % 20]}${last[it / 400 % 20]}" + if (it % 3 == 0) " 대리" else "" }
        val began = System.nanoTime()
        val found = names.count { score("김휘균", it) >= NameMatch.LEAST }
        val took = (System.nanoTime() - began) / 1_000_000
        assertTrue("$found", found < 50)
        assertTrue("$took ms", took < 1_000)
    }
}
