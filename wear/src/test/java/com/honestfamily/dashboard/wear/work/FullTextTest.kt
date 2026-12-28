package com.honestfamily.dashboard.wear.work

import com.honestfamily.dashboard.wear.work.TextLine.Kind
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FullTextTest {
    private fun full(id: Long, rev: String) = FullText(id, rev, "본문 $id", null, null, false)

    @Test
    fun asksOnlyForWhatChanged() {
        val board = board(work(1, rev = "a"), work(2, rev = "b"), work(3), work(-4, rev = "d"), done = listOf(DoneItem(9, "끝", null, at(9), rev = "z")))
        val none = WorkTexts()
        assertEquals(listOf(1L, 2L), none.missing(board, emptySet()))
        assertEquals(listOf(9L, 2L, 1L), none.missing(board, setOf(2, 9)))
        val some = none.with(listOf(full(1, "a"), full(2, "old"), full(77, "x")), board)
        assertEquals(setOf(1L, 2L), some.all.keys)
        assertEquals(listOf(2L), some.missing(board, emptySet()))
    }

    @Test
    fun forgetsTheTextOfRowsThatAreGone() {
        val some = WorkTexts().with(listOf(full(1, "a"), full(2, "b")), board(work(1, rev = "a"), work(2, rev = "b")))
        assertEquals(setOf(2L, 3L), some.with(listOf(full(3, "c")), board(work(2, rev = "b"), work(3, rev = "c"))).all.keys)
    }

    @Test
    fun comesBackFromTheDisk() {
        val one = FullText(1, "a", "# 제목\n- 줄", "보고", 1_700_000_000_000, true)
        val two = FullText(2, "b", null, null, null, false)
        val board = board(work(1), work(2))
        assertEquals(WorkTexts().with(listOf(one, two), board), WorkTexts.of(JSONObject(WorkTexts().with(listOf(one, two), board).toJson().toString())))
        assertEquals(WorkTexts(), WorkTexts.of(null))
        assertNull(FullText.of(JSONObject("{\"id\":3}")))
    }

    @Test
    fun readsHeadsAndLists() {
        assertEquals(
            listOf(
                TextLine(Kind.HEAD, "할 일"),
                TextLine(Kind.ITEM, "사진 넣기", "•"),
                TextLine(Kind.ITEM, "보내기", "2."),
                TextLine(Kind.ITEM, "답장", "3)"),
                TextLine(Kind.ITEM, "남은 것", "☐"),
                TextLine(Kind.ITEM, "한 것", "☑"),
                TextLine(Kind.PLAIN, "2026. 끝"),
                TextLine(Kind.PLAIN, "-붙은 글"),
            ),
            TextLine.of("# 할 일\n- 사진 넣기\n\n2. 보내기\n3) 답장\n☐ 남은 것\n☑ 한 것\n2026. 끝\n-붙은 글"),
        )
        assertEquals(emptyList<TextLine>(), TextLine.of(null))
    }

    @Test
    fun countsPicturesInsteadOfShowingMarks() {
        assertEquals(
            listOf(TextLine(Kind.PLAIN, "글"), TextLine(Kind.PICTURE, "사진 4장은 폰에서 보여요", "4"), TextLine(Kind.PLAIN, "끝 [사진]")),
            TextLine.of("글\n[사진]\n- [사진]\n[사진] [사진]\n끝 [사진]"),
        )
    }

    @Test
    fun breaksLongTextAtSentenceEnds() {
        val sentence = "가".repeat(36) + "다."
        val lines = TextLine.of("- $sentence $sentence $sentence")
        assertEquals(listOf(77, 38), lines.map { it.text.length })
        assertEquals(listOf("•", ""), lines.map { it.mark })
        assertTrue(lines.all { it.kind == Kind.ITEM })
        val wall = "나".repeat(900)
        assertEquals(wall, TextLine.of(wall).joinToString("") { it.text })
        assertTrue(TextLine.of(wall).all { it.text.length <= 160 })
        val spaced = List(200) { "말${it}" }.joinToString(" ")
        assertEquals(spaced, TextLine.of(spaced).joinToString(" ") { it.text })
    }

    @Test
    fun readsOtherJobsAheadToo() {
        val board = board(work(1, rev = "a"), others = listOf(other(900, ended(at(13))).copy(rev = "b")))
        assertEquals(listOf(900L, 1L), WorkTexts().missing(board, setOf(900)))
        val kept = WorkTexts().with(listOf(FullText(900, "b", "글", null, null, false), FullText(7, "x", "글", null, null, false)), board)
        assertEquals(setOf(900L), kept.all.keys)
        assertEquals(listOf(1L), kept.missing(board, emptySet()))
    }

    @Test
    fun keepsTheProjectOfFinishedWork() {
        val op = WorkOp("k", at(14), WorkOp.DONE, 1)
        val board = board(work(1, rev = "a"))
        val done = board.with(op).done.first()
        assertEquals(listOf("가나다", "#2563EB", "a"), listOf(done.project, done.color, done.rev))
        val line = Lineup.of(board.with(op), emptyMap(), emptyMap(), at(14))
        assertEquals(Sheet("일 1", "가나다", "#2563EB", null, "a"), line.sheet(1))
        assertNull(line.sheet(5))
        assertEquals(done, DoneItem.of(JSONObject(done.toJson().toString()))?.copy(was = done.was))
    }

    @Test
    fun everyProjectColourCanBeReadOnTheCard() {
        val used = listOf("#9333EA", "#C026D3", "#EA580C", "#059669", "#16A34A", "#2563EB", "#DC2626", "#E11D48", "#0D9488", "#4F46E5", "#64748B", "#CA8A04", "#DB2777", "#7C3AED", "#65A30D", "#0891B2", "#000000")
        for (hex in used) assertTrue(hex, Tint.contrast(Tint.of(hex)!!) >= 7.0)
        assertEquals(used.size, used.map { Tint.of(it) }.toSet().size)
        assertEquals(0xFFFFFF, Tint.of("#ffffff"))
        assertNull(Tint.of(null))
        assertNull(Tint.of("blue"))
    }
}
