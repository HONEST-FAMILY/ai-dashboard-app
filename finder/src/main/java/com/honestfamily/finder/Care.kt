package com.honestfamily.finder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

object Care {
    private const val EVERY_MS = 3 * AlarmManager.INTERVAL_DAY

    fun check(context: Context) {
        val notices = Notices(context)
        val left = Needs.left(context)
        when {
            Need.FAMILY in left -> Unit
            left.any { it != Need.KEPT } -> notices.care(R.string.care_title, R.string.care_text)
            Before.waiting(context) -> notices.care(R.string.loud_title, R.string.loud_text)
            Need.KEPT in left -> notices.care(R.string.last_title, R.string.last_text)
            Voice.on(context) && !Voice.allowed(context) -> notices.care(R.string.care_title, R.string.care_voice)
            Voice.on(context) && Voice.fell(context) -> notices.care(R.string.fell_title, R.string.fell_text)
            Voice.on(context) && EarService.running?.deaf != false -> notices.care(R.string.rest_title, R.string.rest_text)
            else -> notices.cared()
        }
    }

    fun plan(context: Context) {
        val turn = PendingIntent.getBroadcast(context, 5, Intent(context, CareReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
            .setInexactRepeating(AlarmManager.RTC, System.currentTimeMillis() + EVERY_MS, EVERY_MS, turn)
    }
}
