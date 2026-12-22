package com.honestfamily.dashboard.wear

import android.content.Context
import android.content.SharedPreferences

object WatchStore {
    private const val PREFS = "hf_wear"
    private const val KEY_REFUSED = "refused"
    const val KEY_TOKEN = "token"

    fun prefs(context: Context): SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun token(context: Context): String? {
        val t = prefs(context).getString(KEY_TOKEN, null)
        return if (t.isNullOrBlank()) null else t
    }

    fun saveToken(context: Context, token: String) {
        val edit = prefs(context).edit().putString(KEY_TOKEN, token)
        if (refused(context, token)) edit.remove(KEY_REFUSED)
        edit.apply()
    }

    fun saveSynced(context: Context, token: String) {
        if (prefs(context).getString(KEY_REFUSED, null) != token) saveToken(context, token)
    }

    fun refuse(context: Context, token: String) {
        prefs(context).edit().putString(KEY_REFUSED, token).apply()
    }

    fun refused(context: Context, token: String): Boolean = prefs(context).getString(KEY_REFUSED, null) == token
}
