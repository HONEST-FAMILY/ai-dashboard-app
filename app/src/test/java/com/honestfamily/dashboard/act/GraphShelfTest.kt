package com.honestfamily.dashboard.act

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class GraphShelfTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val lines = listOf(listOf("다음 곡", "다음 노래"), listOf("이전 곡"))
    private val rules = JSONObject("""{"same": [["곡", "음악"]]}""")
    private val around = JSONObject("""{"lead": ["야"], "between": ["좀"], "tail": ["줘"]}""")

    private fun file() = File(folder.root, "deep/moves.graph")

    private fun graph(lines: List<List<String>> = this.lines) = GraphShelf(file()).graph(lines, rules, around)

    @Test
    fun `a graph read back is the graph that was made`() {
        val made = graph()
        val kept = file().readBytes()
        val again = graph()
        assertArrayEquals(MoveGraph(lines, rules, around).saved(), again.saved())
        assertArrayEquals(kept, file().readBytes())
        val quiet = FloatArray(50 * KoreanSounds.COUNT) { if (it % 7 == 0) -0.3f else -4f }
        assertArrayEquals(made.costs(quiet).each, again.costs(quiet).each, 0f)
        assertEquals(1, file().parentFile!!.list()!!.size)
    }

    @Test
    fun `other lines make another graph`() {
        val before = graph().size
        val more = lines + listOf(listOf("소리 키워 줘"))
        assertArrayEquals(MoveGraph(more, rules, around).saved(), graph(more).saved())
        assertEquals(before, graph().size)
    }

    @Test
    fun `a broken file is made again`() {
        val right = graph().saved()
        val whole = file().readBytes()
        listOf(ByteArray(0), ByteArray(10), whole.copyOf(whole.size / 2), whole.also { it[whole.size / 2] = (it[whole.size / 2] + 1).toByte() }).forEach {
            file().writeBytes(it)
            assertArrayEquals(right, graph().saved())
        }
    }

    @Test
    fun `a place that cannot be written still gives the graph`() {
        assertArrayEquals(graph().saved(), GraphShelf(File("/dev/null/moves.graph")).graph(lines, rules, around).saved())
    }
}
