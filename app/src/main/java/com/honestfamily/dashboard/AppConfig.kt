package com.honestfamily.dashboard

import android.content.Context
import android.webkit.CookieManager
import org.json.JSONObject

object AppConfig {
    const val BASE_WEB = BuildConfig.WEB_BASE
    const val BASE_API = BuildConfig.API_BASE

    private const val PREFS = "hf_dashboard"
    private const val KEY_TOKEN = "token"
    private const val KEY_WIDGET_TOKEN = "widget_token"
    private const val KEY_WIDGET_TOKEN_AT = "widget_token_at"
    private const val RENEW_AFTER_MS = 24 * 60 * 60_000L

    private const val SESSION_MAX_AGE = 60 * 60 * 24 * 30 // 30일

    const val EXTRA_OPEN_URL = "open_url"

    fun savedToken(context: Context): String? {
        val t = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_TOKEN, null)
        return if (t.isNullOrBlank()) null else t
    }

    // 위젯·알림은 장수명 토큰을 쓴다. 없으면 세션 토큰으로 폴백한다.
    fun widgetToken(context: Context): String? {
        val w = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_WIDGET_TOKEN, null)
        return if (!w.isNullOrBlank()) w else savedToken(context)
    }

    private fun saveToken(context: Context, token: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_TOKEN, token ?: "").apply()
    }

    private fun saveWidgetToken(context: Context, token: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_WIDGET_TOKEN, token).putLong(KEY_WIDGET_TOKEN_AT, System.currentTimeMillis()).apply()
    }

    fun syncTokenFromCookies(context: Context) {
        val cookie = CookieManager.getInstance().getCookie(BASE_WEB) ?: return
        val token = cookie.split(";")
            .map { it.trim() }
            .firstOrNull { it.startsWith("token=") }
            ?.substringAfter("token=")
        if (!token.isNullOrBlank()) saveToken(context, token)
    }

    fun syncWidgetToken(context: Context) {
        val session = savedToken(context) ?: return
        val token = issued(session) ?: return
        saveWidgetToken(context, token)
        writeSessionCookie(token)
    }

    fun renewWidgetToken(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val token = prefs.getString(KEY_WIDGET_TOKEN, null)
        val age = System.currentTimeMillis() - prefs.getLong(KEY_WIDGET_TOKEN_AT, 0)
        if (token.isNullOrBlank() || age in 0 until RENEW_AFTER_MS) return false
        val fresh = issued(token) ?: return false
        if (prefs.getString(KEY_WIDGET_TOKEN, null) != token) return false
        saveWidgetToken(context, fresh)
        return true
    }

    private fun issued(session: String): String? {
        val body = Api.get("/auth/widget-token", session) ?: return null
        return try {
            JSONObject(body).optJSONObject("data")?.optString("token", "")?.ifBlank { null }
        } catch (e: Exception) {
            null
        }
    }

    // 웹 세션(token 쿠키)이 60분 만에 만료돼 뭘 하려고만 하면 "다시 로그인"하던 것을 막는다.
    // 앱을 열 때마다 장수명 토큰을 쿠키에 심어 30일짜리 세션으로 되살린다.
    fun seedSessionCookie(context: Context) {
        val token = widgetToken(context) ?: return
        writeSessionCookie(token)
    }

    private fun writeSessionCookie(token: String) {
        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        cm.setCookie(BASE_WEB, "token=$token; Path=/; Max-Age=$SESSION_MAX_AGE")
        cm.flush()
    }
}
