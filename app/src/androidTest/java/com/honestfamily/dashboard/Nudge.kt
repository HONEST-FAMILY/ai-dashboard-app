package com.honestfamily.dashboard

import android.app.Activity
import android.app.Instrumentation
import android.os.Bundle
import android.util.Log
import com.honestfamily.dashboard.watch.WatchCall

class Nudge : Instrumentation() {
    private var times = 1

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        times = arguments?.getString("times")?.toIntOrNull() ?: 1
        start()
    }

    override fun onStart() {
        Log.i("Nudge", "now")
        repeat(times) { WatchCall.changed(targetContext) }
        Thread.sleep(7_000)
        finish(Activity.RESULT_OK, Bundle())
    }
}
