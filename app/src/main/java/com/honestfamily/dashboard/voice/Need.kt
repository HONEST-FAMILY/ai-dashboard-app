package com.honestfamily.dashboard.voice

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.honestfamily.dashboard.R
import com.honestfamily.dashboard.act.Seats
import com.honestfamily.dashboard.look.LookPermissions
import com.honestfamily.dashboard.look.PhoneLook

data class Need(val key: String, val kinds: List<String> = emptyList()) {
    val outside: Boolean get() = key == Limit.CREDIT || key == Limit.CAP

    val words: Int
        get() = when (key) {
            "contacts" -> R.string.voice_need_contacts
            "messages" -> R.string.voice_need_messages
            "calls" -> R.string.voice_need_calls
            "recordings" -> R.string.voice_need_recordings
            "photos" -> R.string.voice_need_photos
            "files" -> R.string.voice_need_files
            VOICE -> R.string.voice_learn_title
            Limit.CREDIT -> R.string.voice_need_credit
            Limit.CAP -> R.string.voice_need_cap
            OVERLAY -> R.string.voice_need_overlay
            TITLES -> R.string.voice_need_titles
            DIAL -> R.string.voice_need_dial
            ALARMS -> R.string.voice_need_alarms
            else -> R.string.voice_need_phone
        }

    fun screen(context: Context, url: String? = null): Intent = when {
        outside -> Intent(Intent.ACTION_VIEW, Uri.parse(Limit.url(key, url)))
        key == VOICE -> Intent(context, VoiceLearnActivity::class.java)
        key == ALARMS -> Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.fromParts("package", context.packageName, null))
        key in ACTS -> Seats.switches(context)
        else -> LookPermissions.screen(context, kinds)
    }

    companion object {
        const val VOICE = "voice"
        const val PHONE = "phone"
        const val OVERLAY = "overlay"
        const val TITLES = "titles"
        const val DIAL = "dial"
        const val ALARMS = "alarms"
        private const val CALLS = "calls"
        private const val MOST = 3
        private val ACTS = listOf(OVERLAY, TITLES, DIAL, ALARMS)
        private val OTHERS = listOf(VOICE, Limit.CREDIT, Limit.CAP) + ACTS

        fun act(name: String): String = if (name == CALLS) DIAL else name

        fun of(names: List<String>, done: (String) -> Boolean): List<Need> {
            val left = names.distinct().filter { (it in LookPermissions.ALL || it in OTHERS) && !done(it) }
            val looks = left.filter { it in LookPermissions.ALL }
            if (left.size <= MOST) return left.map { Need(it, looks.filter { look -> look == it }) }
            return (listOf(Need(PHONE, looks)) + (left - looks.toSet()).map { Need(it) }).take(MOST)
        }

        fun together(needs: List<Need>): Need {
            val first = needs.first()
            val kinds = needs.flatMap { it.kinds }
            return if (first.kinds.isEmpty() || first.kinds == kinds) first else Need(PHONE, kinds)
        }

        fun left(context: Context, names: List<String>): List<Need> {
            if (names.isEmpty()) return emptyList()
            val seen = try {
                PhoneLook.field(context).split(",")
            } catch (e: Exception) {
                emptyList()
            }
            val can = if (names.any { it in ACTS }) Seats.can(context).split(",").map(::act) else emptyList()
            return of(names) {
                when (it) {
                    VOICE -> VoiceProfile.learned(context)
                    in ACTS -> it in can
                    else -> it in seen
                }
            }
        }
    }
}
