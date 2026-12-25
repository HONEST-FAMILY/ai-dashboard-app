package com.honestfamily.dashboard.act

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveGraphTest {
    private val rules = JSONObject(
        """{"tail": ["줘", "봐"], "same": [["노래", "곡", "음악"], ["소리", "볼륨"], ["거", "걸", "걸로"], ["틀어", "재생"]], "also": {"거": ["꺼"]}}""",
    )
    private val lines = listOf(
        listOf("다음 곡", "다음 노래 틀어 줘", "다음 곡으로 넘겨 줘", "이거 말고 딴 거"),
        listOf("이전 곡", "아까 그 노래 다시 틀어 줘"),
        listOf("멈춰 줘", "노래 그만"),
        listOf("소리 키워 줘"),
        listOf("멈춰 줘", "그만"),
    )
    private val around = JSONObject(
        """{"lead": ["야", "어", "음"], "between": ["좀", "그냥"], "tail": ["줘", "줘요", "주세요", "봐", "줄래", "해 줘", "좀"], "others": [[["", "노래"], ["끄지", "멈추지"], ["마", "말고"]], [["티비", "불"], ["", "좀"], ["꺼", "틀어"]]]}""",
    )
    private val graph = MoveGraph(lines, rules, around)

    private fun chances(text: String, wrong: Int = 0, faint: IntRange = IntRange.EMPTY): FloatArray {
        val sounds = text.split(' ').flatMap { KoreanSounds.of(it).asList() }
        val steps = 40 + sounds.size * 3
        val out = FloatArray(steps * KoreanSounds.COUNT) { -8f }
        for (step in 0 until steps) out[step * KoreanSounds.COUNT] = -0.0001f
        sounds.forEachIndexed { i, sound ->
            val row = (20 + i * 3) * KoreanSounds.COUNT
            out[row] = -8f
            out[row + if (i < wrong) 1 + sound % (KoreanSounds.COUNT - 1) else sound] = -0.01f
            if (i in faint) {
                out[row] = -0.6f
                out[row + sound] = -0.8f
            }
        }
        return out
    }

    private fun best(text: String, graph: MoveGraph = this.graph): Pair<Int, Float> {
        val costs = graph.costs(chances(text)).each
        return costs.indexOfFirst { it == costs.max() } to costs.max()
    }

    @Test
    fun `every line and its close cousins cost nothing`() {
        val said = mapOf(
            0 to listOf("다음 곡", "다음 노래", "다음 음악 재생", "다음 곡 좀 틀어 줘", "다음 노래를 틀어 봐", "다음 곡으로 넘겨 줘요", "이거 말고 딴 걸로", "이거 말고 딴 꺼", "야 다음 곡", "어 다음 노래 틀어 줄래"),
            1 to listOf("이전 곡", "이전 노래", "아까 그 노래 다시 틀어 줘"),
            2 to listOf("멈춰", "멈춰 주세요", "음악 그만", "노래 좀 그만"),
            3 to listOf("소리 키워", "볼륨 좀 키워 봐", "소리를 키워 줘"),
            4 to listOf("그만", "음 그만"),
        )
        said.forEach { (move, texts) -> texts.forEach { assertEquals(it, move to 0f, best(it)) } }
    }

    @Test
    fun `the call in front costs nothing whole or cut`() {
        listOf("헤이 어니스트 다음 곡", "어니스트 다음 곡", "니스트 다음 곡", "스트 다음 곡").forEach { assertEquals(it, 0 to 0f, best(it)) }
    }

    @Test
    fun `sentences that only hold a line are far away`() {
        listOf("다음 일정 뭐야", "멈추지 마", "소리 키우는 이슈 만들어", "다음 곡 말고 다음 일정 뭐야", "노래 그만 듣고 일정 알려 줘", "이전 이슈 다시 열어", "오늘 다음 곡", "헤이 어니스트").forEach {
            assertTrue("$it ${best(it)}", best(it).second <= -12f)
        }
    }

    @Test
    fun `a move that comes later works without a new model`() {
        val more = MoveGraph(lines + listOf(listOf("처음부터 다시 틀어 줘", "3번 곡")), rules, around)
        assertEquals(5 to 0f, best("처음부터 다시 틀어", more))
        assertEquals(0 to 0f, best("다음 곡", more))
        assertTrue(best("처음부터 다시 틀어").second <= -12f)
    }

    @Test
    fun `a sentence made to look like a line belongs to the others`() {
        listOf("멈추지 마", "노래 끄지 마", "티비 꺼 줘", "불 좀 꺼 주세요", "헤이 어니스트 티비 틀어 줘").forEach {
            val costs = graph.costs(chances(it))
            assertEquals(it, 0f, costs.other)
            assertTrue(it, costs.each.max() <= -6f)
        }
        assertTrue(graph.costs(chances("멈춰 줘")).other <= -6f)
    }

    @Test
    fun `an unknown word in the place of a known one belongs to the others`() {
        val wide = JSONObject(around.toString()).put("others", JSONArray("""[[["*"], ["", "노래"], ["틀어", "꺼"]], [["다음", "이전"], ["*"]]]"""))
        val graph = MoveGraph(lines + listOf(listOf("노래 틀어 줘")), rules, wide)
        listOf("아이유 노래 틀어 줘", "클래식 틀어 줘", "헤이 어니스트 이문세 노래 틀어 줘", "다음 정류장", "비 오는 날 듣는 노래 틀어 줘").forEach {
            val costs = graph.costs(chances(it))
            assertTrue("$it ${costs.other} ${costs.each.max()}", costs.other - costs.each.max() > -5f)
        }
        listOf("노래 틀어 줘", "헤이 어니스트 노래 틀어 줘", "야 음악 틀어 줘", "다음 곡", "이전 노래", "스트 다음 곡").forEach {
            val costs = graph.costs(chances(it))
            assertEquals(it, 0f, costs.each.max())
            assertTrue("$it ${costs.other}", costs.other <= -12f)
        }
        val cheap = MoveGraph(lines, rules, JSONObject(wide.toString()).put("toll", 3))
        assertEquals(-3f, cheap.costs(chances("다음 곡")).other)
    }

    @Test
    fun `a known beginning with unknown sounds behind it belongs to the others`() {
        listOf("소리 이슈", "소리 녹음", "멈춰 있던 이슈", "이전 일정", "다음 곡 제목", "그만 됐어").forEach {
            val costs = graph.costs(chances(it))
            assertTrue("$it ${costs.other} ${costs.each.max()}", costs.other - costs.each.max() > -5f)
        }
        listOf("소리 키워 줘", "멈춰 줘", "이전 노래", "그만").forEach {
            val costs = graph.costs(chances(it))
            assertEquals(it, 0f, costs.each.max())
            assertTrue("$it ${costs.other}", costs.other <= -6f)
        }
    }

    @Test
    fun `faint sounds in front of a line or behind it are noticed`() {
        fun beside(text: String, faint: IntRange): Pair<Float, Float> {
            val costs = graph.costs(chances(text, faint = faint))
            assertEquals(text, 0f, costs.each[0])
            return costs.before[0] to costs.after[0]
        }
        listOf("다음 곡", "헤이 어니스트 다음 곡", "다음 노래 틀어 줘").forEach { assertTrue(it, beside(it, IntRange.EMPTY).toList().max() < -5f) }
        fun sounds(text: String) = text.split(' ').sumOf { KoreanSounds.of(it).size }
        beside("김광석 다음 곡", 0 until sounds("김광석")).let { (before, after) -> assertTrue("$before $after", before > -1f && after < -5f) }
        beside("다음 곡 제목", sounds("다음 곡") until sounds("다음 곡 제목")).let { (before, after) -> assertTrue("$before $after", before < -5f && after > -1f) }
    }

    @Test
    fun `it works without any rules`() {
        val plain = MoveGraph(listOf(listOf("다음 곡"), emptyList()), null, null)
        assertEquals(0 to 0f, best("다음 곡", plain))
        assertTrue(best("다음 노래", plain).second < -5f)
    }

    @Test
    fun `quiet costs nothing to stay quiet and everything to be a move`() {
        val costs = graph.costs(FloatArray(100 * KoreanSounds.COUNT) { if (it % KoreanSounds.COUNT == 0) 0f else -20f })
        assertEquals(0f, costs.silence)
        assertEquals(1, costs.steps)
        assertTrue(costs.each.max() <= -6f)
    }

    @Test
    fun `one sound heard wrong costs a little and only once`() {
        val costs = graph.costs(chances("다음 노래 틀어 줘", wrong = 1)).each
        assertTrue(costs[0] in -12f..-5f)
        assertEquals(costs.max(), costs[0])
    }
}
