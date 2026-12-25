package com.honestfamily.dashboard.act

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class KoreanMoveEarTest {
    private val move = Move("next", listOf("다음 곡"), true, Doing.parse(JSONObject().put("acts", JSONArray("""[{"tries": [{"act": "key", "key": "next"}]}]""")))!!)
    private val shelf = MoveShelf(File("/dev/null/moves.graph"))
    private val sound = ShortArray(32_000) { ((it * 37) % 2000 - 1000).toShort() }

    private fun silent(ear: KoreanMoveEar) {
        ear.ready()
        assertNull(ear.hear(sound, listOf(move)))
        ear.close()
        ear.close()
        assertNull(ear.hear(sound, listOf(move)))
    }

    @Test
    fun `a missing model means nothing is heard`() = silent(KoreanMoveEar({ throw java.io.IOException(it) }, shelf) { null })

    @Test
    fun `a broken model means nothing is heard`() {
        silent(KoreanMoveEar({ ByteArray(100) }, shelf) { "not json" })
        silent(KoreanMoveEar({ if (it.endsWith(".json")) """{"model": "ear.onnx", "limits": {"sure": {"cost": 9, "share": 1, "gap": 1}, "near": {"cost": 9, "share": 1, "gap": 1}}}""".toByteArray() else ByteArray(100) }, shelf) { """{"moves": []}""" })
    }

    @Test
    fun `the file next to the model says all the ear needs`() {
        val folder = File("src/main/assets/voice/move")
        val meta = JSONObject(File(folder, "meta.json").readText())
        assertTrue(File(folder, meta.getString("model")).length() > 1_000_000)
        assertEquals(true, MoveLimits(meta.getJSONObject("limits")).choose(listOf(0f, -40f), -40f, -80f)?.sure)
        val around = meta.getJSONObject("around")
        val words = listOf("lead", "between", "tail").flatMap { name -> around.getJSONArray(name).let { row -> (0 until row.length()).map { row.getString(it) } } }
        assertEquals(emptyList<String>(), words.filterNot { KoreanSounds.sayable(it) })
        val graph = MoveGraph(listOf(listOf("다음 곡")), null, around)
        assertTrue(graph.size > 100)
    }
}
