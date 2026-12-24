package com.honestfamily.dashboard.look

import android.annotation.SuppressLint
import android.app.Notification
import android.content.Context
import android.content.res.Resources
import android.net.Uri
import android.provider.Telephony
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import com.honestfamily.dashboard.ChatNotificationListener
import com.honestfamily.dashboard.MessageFilters
import com.honestfamily.dashboard.PhoneNumbers

object Notices {
    private const val PLATFORM_CUT = 1_024
    private val MESSENGERS = setOf("com.samsung.android.messaging", "com.google.android.apps.messaging")
    private val HIDDEN = Regex("민감한 알림.*숨|sensitive notification content hidden", RegexOption.IGNORE_CASE)

    fun letters(context: Context, people: People): List<Letter> = try {
        val packages = MESSENGERS + listOfNotNull(Telephony.Sms.getDefaultSmsPackage(context))
        ChatNotificationListener.running?.activeNotifications.orEmpty().filter { it.packageName in packages }.flatMap { letters(it, people) }
    } catch (e: Exception) {
        emptyList()
    }

    private fun letters(shown: StatusBarNotification, people: People): List<Letter> {
        val notification = shown.notification ?: return emptyList()
        val flags = notification.flags
        if (flags and Notification.FLAG_GROUP_SUMMARY != 0 || flags and Notification.FLAG_ONGOING_EVENT != 0) return emptyList()
        val extras = notification.extras ?: return emptyList()
        val ref = "notice:" + Integer.toHexString(shown.key.hashCode())
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (hidden(text)) return listOf(Letter("$ref-0", "notice", false, shown.postTime, "", "", hidden = true))
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val lines = style?.messages.orEmpty().filter { line -> line.person?.let { !mine(it, style!!.user) } == true }
        if (lines.isEmpty()) return listOfNotNull(letter("$ref-0", shown.postTime, title, null, text, people))
        return lines.mapIndexedNotNull { at, line ->
            val phone = line.person?.uri?.takeIf { it.startsWith("tel:") }?.let { Uri.decode(it.removePrefix("tel:")) }
            val name = line.person?.name?.toString()?.trim().orEmpty().ifEmpty { title }
            letter("$ref-$at", line.timestamp.takeIf { it > 0 } ?: shown.postTime, name, phone, line.text?.toString().orEmpty(), people)
        }
    }

    private fun mine(person: Person, user: Person): Boolean =
        if (person.key != null && user.key != null) person.key == user.key else person.name != null && person.name == user.name

    private fun letter(ref: String, at: Long, name: String, phone: String?, text: String, people: People): Letter? {
        if (hidden(text)) return Letter(ref, "notice", false, at, "", "", hidden = true)
        if (text.isBlank() || MessageFilters.isPlaceholder(text)) return null
        val number = Letters.number(phone ?: name.takeIf { PhoneNumbers.looksLikePhone(it) } ?: people.phones(name).firstOrNull())
        return Letter(ref, "notice", false, at, number, text, cut = text.length >= PLATFORM_CUT, name = name.ifEmpty { null })
    }

    private fun hidden(text: String): Boolean = text.isNotEmpty() && (text == redacted || HIDDEN.containsMatchIn(text))

    private val redacted: String?
        @SuppressLint("DiscouragedApi")
        get() {
            val system = Resources.getSystem()
            val id = system.getIdentifier("redacted_notification_message", "string", "android")
            return if (id == 0) null else system.getString(id)
        }
}
