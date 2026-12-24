package com.honestfamily.dashboard.voice

import android.content.Context
import com.honestfamily.dashboard.Api
import org.json.JSONObject

data class VoiceNews(val id: String, val title: String, val text: String?, val url: String?) {
    companion object {
        fun read(body: String): List<VoiceNews> = JSONObject(body).optJSONArray("data").each { row ->
            val id = row.text("id")
            val title = row.text("title")
            if (id == null || title == null) null else VoiceNews(id, title, row.text("text"), row.text("url"))
        }

        fun sync(context: Context, token: String) {
            val body = Api.request("/voice/notices", token).body ?: return
            val news = try {
                read(body)
            } catch (e: Exception) {
                return
            }
            news.filter { !VoicePrefs.newsTold(context, it.id) }.forEach {
                if (VoiceNotices(context).news(it)) VoicePrefs.setNewsTold(context, it.id)
            }
        }
    }
}
