package com.honestfamily.finder

import android.app.NotificationManager.INTERRUPTION_FILTER_ALARMS
import android.app.NotificationManager.INTERRUPTION_FILTER_ALL
import android.app.NotificationManager.INTERRUPTION_FILTER_NONE
import android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY
import android.app.NotificationManager.INTERRUPTION_FILTER_UNKNOWN
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuietTest {
    @Test
    fun `a phone that can be heard is left alone`() {
        assertFalse(Quiet.quiet(true, INTERRUPTION_FILTER_ALL, 15, 15))
        assertFalse(Quiet.quiet(true, INTERRUPTION_FILTER_ALL, 5, 15))
        assertFalse(Quiet.quiet(true, INTERRUPTION_FILTER_UNKNOWN, 10, 15))
    }

    @Test
    fun `silent, do not disturb and a ringtone turned almost off are all quiet`() {
        assertTrue(Quiet.quiet(false, INTERRUPTION_FILTER_ALL, 15, 15))
        listOf(INTERRUPTION_FILTER_PRIORITY, INTERRUPTION_FILTER_ALARMS, INTERRUPTION_FILTER_NONE).forEach { assertTrue(Quiet.quiet(true, it, 15, 15)) }
        assertTrue(Quiet.quiet(true, INTERRUPTION_FILTER_ALL, 4, 15))
        assertTrue(Quiet.quiet(true, INTERRUPTION_FILTER_ALL, 0, 15))
    }
}
