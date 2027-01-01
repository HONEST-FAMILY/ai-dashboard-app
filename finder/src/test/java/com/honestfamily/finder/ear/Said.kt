package com.honestfamily.finder.ear

import org.json.JSONObject
import java.io.File

object Said {
    private const val STEADY = 3
    private const val SURE = -0.02f
    private const val NEVER = -12f

    val book = JSONObject(File("src/main/assets/ear/call.json").readText())
    val rules: JSONObject = book.getJSONObject("score")
    val phrases = CallGraph(book.getJSONArray("phrases"))
    val others = CallGraph(book.getJSONArray("others"))

    fun chances(text: String, quiet: Int = 12): FloatArray {
        val steps = ArrayList<Int>()
        repeat(quiet) { steps.add(0) }
        for (sound in KoreanSounds.of(text)) {
            steps.add(sound)
            repeat(STEADY) { steps.add(0) }
        }
        repeat(quiet) { steps.add(0) }
        val out = FloatArray(steps.size * KoreanSounds.COUNT) { NEVER }
        steps.forEachIndexed { at, sound -> out[at * KoreanSounds.COUNT + sound] = SURE }
        return out
    }
}
