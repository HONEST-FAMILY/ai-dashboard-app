package com.honestfamily.dashboard.wear.stretch

import com.honestfamily.dashboard.wear.workout.Moment
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StretchPlanTest {
    private val lead = Course.LEAD_MS
    private val course = Course(
        "t", "시험", "",
        listOf(
            Move("털기", null, "shake", 10_000, emptyList()),
            Move("트위스트", null, "twist", 12_000, listOf(Beat(3_000, "오른쪽", "right"), Beat(7_000, "가운데", null)), "준비"),
            Move("런지", "왼쪽", "lunge", 8_000, emptyList()),
        ),
    )

    private fun at(up: Long, boot: Int = 1) = Moment(1_000_000 + up, up, boot)

    @Test
    fun laysTheMovesOutAfterTheLead() {
        assertEquals(listOf(lead, lead + 10_000, lead + 22_000, lead + 30_000), course.starts)
        assertEquals(30_000, course.length)
        assertEquals(
            listOf(lead to "shake", lead + 10_000 to "twist", lead + 13_000 to "right", lead + 17_000 to null, lead + 22_000 to "lunge", lead + 30_000 to null),
            course.marks.map { it.at to it.clip },
        )
        assertEquals(listOf(true, true, false, false, true, true), course.marks.map { it.opens })
        assertEquals(setOf("shake", "twist", "right", "lunge"), course.clips())
    }

    @Test
    fun whatComesNextIsLoadedFirst() {
        assertEquals(listOf("shake", "twist", "right", "lunge"), course.clips(0).toList())
        assertEquals(listOf("right", "lunge", "shake", "twist"), course.clips(lead + 10_000).toList())
        assertEquals(listOf("twist", "right", "lunge", "shake"), course.clips(lead + 10_000 - 1).toList())
        assertEquals(course.clips(), course.clips(course.total))
    }

    @Test
    fun knowsWhatIsOnNow() {
        assertNull(course.scene(1_000))
        assertEquals("털기", course.scene(lead)!!.move.name)
        val twist = course.scene(lead + 14_000)!!
        assertEquals(listOf("트위스트", "오른쪽", "런지"), listOf(twist.move.name, twist.now, twist.next!!.name))
        assertEquals(8_000, twist.left)
        assertEquals("가운데", course.scene(lead + 17_000)!!.now)
        assertEquals("준비", course.scene(lead + 12_000)!!.now)
        assertNull(course.scene(lead + 2_000 + lead)!!.now)
        assertEquals("왼쪽", course.scene(lead + 25_000)!!.now)
        assertNull(course.scene(lead + 25_000)!!.next)
        assertNull(course.scene(lead + 30_000))
    }

    @Test
    fun keepsTheSideInSightWhenTheWordsChange() {
        val one = Course("s", "옆", "", listOf(Move("런지", "왼발 뒤로", "lunge", 20_000, listOf(Beat(5_000, "두 팔 위로", "sky")))))
        assertNull(one.scene(lead + 1_000)!!.beside)
        assertEquals("왼발 뒤로", one.scene(lead + 6_000)!!.beside)
        assertNull(course.scene(lead + 14_000)!!.beside)
    }

    @Test
    fun aJumpIsAlwaysAnnounced() {
        course.marks.filter { it.opens }.drop(1).forEach { mark ->
            val target = course.forward(mark.at - 1)
            assertEquals(mark, course.after(target - 1))
        }
    }

    @Test
    fun everyMarkComesOnceInOrder() {
        var passed = 0L
        val seen = ArrayList<Long>()
        while (true) {
            val mark = course.after(passed) ?: break
            seen += mark.at
            passed = mark.at
        }
        assertEquals(course.marks.map { it.at }, seen)
    }

    @Test
    fun remembersTheLastWords() {
        assertNull(course.said(1_000))
        assertEquals("shake", course.said(lead))
        assertEquals("right", course.said(lead + 16_999))
        assertNull(course.said(lead + 17_000))
        assertEquals("lunge", course.said(lead + 29_000))
    }

    @Test
    fun movesForwardAndBack() {
        assertEquals(lead, course.forward(1_000))
        assertEquals(lead + 10_000, course.forward(lead + 3_000))
        assertEquals(course.total, course.forward(lead + 23_000))
        assertEquals(lead + 10_000, course.backward(lead + 16_000))
        assertEquals(lead, course.backward(lead + 11_000))
        assertEquals(lead, course.backward(lead + 1_000))
        assertEquals(lead, course.backward(0))
    }

    @Test
    fun pausingStopsTheClock() {
        val run = StretchRun.start("t", at(100))
        assertEquals(5_000, run.elapsed(at(5_100)))
        val held = run.hold(at(5_100))
        assertTrue(held.held)
        assertEquals(5_000, held.elapsed(at(99_000)))
        assertEquals(held, held.hold(at(99_000)))
        val on = held.go(at(99_000))
        assertFalse(on.held)
        assertEquals(6_000, on.elapsed(at(100_000)))
        assertEquals(20_000, on.jump(20_000, at(100_000)).elapsed(at(100_000)))
        assertEquals(20_000, held.jump(20_000, at(100_000)).elapsed(at(200_000)))
    }

    @Test
    fun aForgottenPauseIsLetGo() {
        val run = StretchRun.start("t", at(100))
        val held = run.hold(at(5_000))
        assertFalse(run.forgotten(at(9_000_000)))
        assertFalse(held.forgotten(at(5_000 + StretchRun.HOLD_MS)))
        assertTrue(held.forgotten(at(5_001 + StretchRun.HOLD_MS)))
        assertTrue(held.forgotten(Moment(1_000_000 + 5_001 + StretchRun.HOLD_MS, 10, 2)))
        assertFalse(held.go(at(6_000)).forgotten(at(9_000_000)))
    }

    @Test
    fun survivesARestartOfTheWatch() {
        val run = StretchRun.start("t", at(100))
        assertEquals(7_000, run.elapsed(Moment(1_000_000 + 7_100, 30, 2)))
        for (one in listOf(run, run.hold(at(4_000)))) assertEquals(one, StretchRun.of(JSONObject(one.toJson().toString())))
        assertNull(StretchRun.of(null))
    }

    @Test
    fun theRealCoursesAreWhole() {
        val folder = listOf(File("src/main/assets/stretch"), File("wear/src/main/assets/stretch"), File(System.getProperty("stretch") ?: "none")).first { it.isDirectory }
        val courses = Course.list(JSONObject(File(folder, "plan.json").readText()))
        assertEquals(listOf("full" to 600_000L, "light" to 300_000L), courses.map { it.key to it.length })
        for (one in courses) {
            for (clip in one.clips() + "hello" + "bye") assertTrue(clip, File(folder, "$clip.ogg").length() > 500)
            for (move in one.moves) {
                assertTrue(move.name, move.ms >= 4_000)
                assertTrue(move.name, move.beats.zipWithNext().all { (a, b) -> b.at - a.at >= 2_000 })
                assertTrue(move.name, move.beats.all { it.at >= 1_500 && it.at <= move.ms - 1_500 })
            }
        }
    }
}
