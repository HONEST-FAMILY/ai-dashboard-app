package com.honestfamily.dashboard.wear.stretch

import android.annotation.SuppressLint
import android.content.Context
import com.honestfamily.dashboard.wear.workout.Now
import com.honestfamily.dashboard.wear.workout.parseObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class StretchRepo private constructor(private val app: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val store = StretchStore(app)
    private val voice = StretchVoice(app, store)
    private val ticker = StretchTicker(app, voice) { id -> scope.launch(Dispatchers.Main) { ended(id) } }
    private val runState = MutableStateFlow<StretchRun?>(null)
    private val doneState = MutableStateFlow<Course?>(null)

    val courses: List<Course> = Course.list(parseObject(app.assets.open("stretch/plan.json").bufferedReader().use { it.readText() }))
    val run: StateFlow<StretchRun?> get() = runState
    val done: StateFlow<Course?> get() = doneState

    init {
        store.run?.let { kept ->
            val now = Now.moment(app)
            val course = course(kept.course)
            if (course == null || kept.elapsed(now) !in 0 until course.total || kept.forgotten(now)) {
                store.run = null
            } else {
                runState.value = kept
                if (!kept.held) ticker.go(kept, course, StretchTicker.Cue.RESTORE)
                StretchService.start(app)
            }
        }
    }

    fun course(key: String): Course? = courses.find { it.key == key }

    fun tidy() {
        if (runState.value?.forgotten(Now.moment(app)) == true) keep(null)
    }

    fun start(key: String) {
        val course = course(key) ?: return
        doneState.value = null
        keep(StretchRun.start(key, Now.moment(app)))
        ticker.touch()
        ticker.go(runState.value!!, course, StretchTicker.Cue.START)
        StretchService.start(app)
    }

    fun hold() = change { run, _ ->
        ticker.stop()
        ticker.touch()
        run.hold(Now.moment(app))
    }

    fun go() = change { run, course -> run.go(Now.moment(app)).also { ticker.go(it, course, StretchTicker.Cue.RESUME) } }

    fun next() = jump { course, elapsed -> course.forward(elapsed) }

    fun back() = jump { course, elapsed -> course.backward(elapsed) }

    fun stop() {
        ticker.stop()
        ticker.touch()
        keep(null)
    }

    fun seen() {
        doneState.value = null
    }

    fun tryOut() = ticker.tryOut(courses.first().moves.first().clip)

    fun muted(): Boolean = voice.muted()

    private fun jump(to: (Course, Long) -> Long) = change { run, course ->
        val now = Now.moment(app)
        val target = to(course, run.elapsed(now))
        run.go(now).jump(target, now).also { ticker.go(it, course, StretchTicker.Cue.JUMP, target) }
    }

    private fun change(by: (StretchRun, Course) -> StretchRun) {
        val run = runState.value ?: return
        val course = course(run.course) ?: return
        keep(by(run, course))
        StretchService.start(app)
    }

    private fun keep(run: StretchRun?) {
        runState.value = run
        store.run = run
    }

    private fun ended(id: Long) {
        val run = runState.value?.takeIf { it.id == id } ?: return
        doneState.value = course(run.course)
        keep(null)
    }

    companion object {
        @SuppressLint("StaticFieldLeak")
        @Volatile
        private var one: StretchRepo? = null

        val live: StretchRepo? get() = one

        fun get(context: Context): StretchRepo = one ?: synchronized(this) {
            one ?: StretchRepo(context.applicationContext).also { one = it }
        }
    }
}
