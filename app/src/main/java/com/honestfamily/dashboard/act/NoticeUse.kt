package com.honestfamily.dashboard.act

import android.content.Context
import com.honestfamily.dashboard.ConversationCollector

object NoticeUse {
    private const val PREFS = "act"
    private const val TITLES_ONLY = "titles_only"

    fun mayRead(context: Context): Boolean = mayRead(ConversationCollector.isNotificationsEnabled(context), prefs(context).getBoolean(TITLES_ONLY, false))

    fun mayRead(collecting: Boolean, titlesOnly: Boolean): Boolean = collecting || !titlesOnly

    fun forTitles(context: Context) = prefs(context).edit().putBoolean(TITLES_ONLY, true).apply()

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
