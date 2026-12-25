package com.honestfamily.dashboard.voice

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.honestfamily.dashboard.AppConfig
import com.honestfamily.dashboard.MainActivity
import com.honestfamily.dashboard.R

class VoiceNotices(private val context: Context) {
    private val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        manager.createNotificationChannel(
            NotificationChannel(LISTENING, "헤이 어니스트 듣는 중", NotificationManager.IMPORTANCE_LOW).apply {
                description = "부르면 대답하려고 듣고 있을 때 보여 줍니다"
                setShowBadge(false)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(RESULT, "대답과 말로 시킨 이슈", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "늦게 찾은 대답, 허락이 필요한 일, 말로 시킨 이슈를 알려 줍니다"
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(TALKING, "부르면 화면에 보여 주기", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "부르면 화면이 꺼져 있거나 잠겨 있어도 대답을 화면에 보여 줍니다"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(NEWS, "AI 잔액과 한도", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "AI 잔액이 적거나 떨어졌을 때, 사용 한도가 찼을 때 알려 줍니다"
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(STOPPED, "헤이 어니스트가 꺼졌을 때", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "폰을 껐다 켜거나 폰이 앱을 꺼서 듣기가 멈추면 알려 줍니다"
                setSound(null, null)
                setShowBadge(false)
            }
        )
    }

    fun listening(state: VoiceState): Notification {
        val words = MicWords.of(state, SystemClock.elapsedRealtime())
        val lead = if (state.cooking) "그만" to service(VoiceService.ACTION_ENOUGH, 31) else "말하기" to screen(VoiceTalkActivity::class.java, 12)
        return base(LISTENING)
            .setContentTitle("헤이 어니스트")
            .setContentText(words)
            .setStyle(NotificationCompat.BigTextStyle().bigText(words))
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(screen(VoiceSettingsActivity::class.java, 11))
            .addAction(0, lead.first, lead.second)
            .addAction(0, "끄기", service(VoiceService.ACTION_OFF, 13))
            .build()
    }

    fun update(state: VoiceState) = notify(LISTENING_ID, listening(state))

    fun talking(lightUp: Boolean) {
        val card = PendingIntent.getActivity(context, 17, VoiceTalkActivity.watching(context, lightUp), FLAGS)
        val notice = base(TALKING)
            .setContentTitle(context.getString(R.string.voice_ready))
            .setContentText("누르면 화면에서 볼 수 있어요")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setTimeoutAfter(TALKING_MS)
            .setContentIntent(card)
        if (lightUp) notice.setFullScreenIntent(card, true)
        notify(TALKING_ID, notice.build())
    }

    fun hideTalking() = manager.cancel(TALKING_ID)

    fun turn(turn: VoiceTurn, spoken: Boolean, cut: Boolean = false) {
        val order = turn.order
        val change = turn.change
        if (turn.kind == "declined" || (change != null && !change.asked)) manager.cancel(QUESTION_ID)
        if (turn.kind == "cancelled" && order == null) manager.cancel(ANSWER_ID)
        if (turn.personal && order != null) VoicePrefs.setPersonal(context, order.id)
        if (order != null) order(order, spoken, cut, turn.told, Need.left(context, turn.needs))
        when {
            turn.question != null -> question(turn, turn.question!!, spoken)
            order != null || turn.kind == "cancelled" -> Unit
            turn.misheard -> if (!spoken && turn.kind == "empty") unreadable()
            turn.failed -> if (!spoken) refused()
            turn.say != null || turn.items.isNotEmpty() || change != null -> answer(turn, spoken)
        }
    }

    private fun answer(turn: VoiceTurn, spoken: Boolean) {
        val words = turn.words ?: turn.items.firstOrNull()?.title ?: "다 했어요"
        val lines = listOf(words) + listed(turn)
        val need = Need.left(context, turn.needs).ifEmpty { null }?.let { Need.together(it) }
        val whole = !turn.covered && turn.items.isEmpty() && turn.draft == null
        val notice = base(RESULT)
            .setContentTitle(title(turn))
            .setContentText(if (turn.covered) context.getString(R.string.voice_locked) else words)
            .setAutoCancel(true)
            .setSilent(spoken)
            .setContentIntent(if (need != null && !need.outside && whole) screen(need, 29) else card(turn, 18))
        if (!turn.covered) notice.setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
        if (need != null) notice.addAction(0, context.getString(need.words), screen(need, 29))
        val change = turn.change
        if (change != null && change.undoable && change.status == "done") {
            notice.addAction(0, context.getString(R.string.voice_undo), change(ChangeReceiver.UNDO, change, 23))
        }
        notify(ANSWER_ID, notice.build())
    }

    private fun title(turn: VoiceTurn): String = when {
        turn.private -> context.getString(R.string.voice_private)
        turn.personal -> context.getString(R.string.voice_title)
        else -> turn.heard ?: context.getString(R.string.voice_title)
    }

    private fun screen(need: Need, code: Int, url: String? = null): PendingIntent =
        PendingIntent.getActivity(context, code, need.screen(context, url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), FLAGS)

    private fun listed(turn: VoiceTurn): List<String> {
        val list = turn.items.take(LINES).map { listOfNotNull(it.title, it.sub).joinToString(" · ") }
        val left = turn.items.size + turn.more - list.size
        val copy = turn.draft?.let { context.getString(R.string.voice_draft_notice) }
        return listOfNotNull(copy) + list.map { "• $it" } + listOfNotNull(if (left > 0) "모두 보려면 누르세요" else null)
    }

    private fun question(turn: VoiceTurn, change: VoiceChange, spoken: Boolean) {
        val ask = change.ask ?: turn.say ?: return
        val notice = base(RESULT)
            .setAutoCancel(true)
            .setSilent(spoken)
            .setTimeoutAfter(maxOf(change.openMs - SPARE_MS, SPARE_MS))
            .setContentIntent(card(turn, 19))
        if (turn.covered) {
            notice.setContentTitle(title(turn)).setContentText(context.getString(R.string.voice_locked))
        } else {
            val press = context.getString(if (VoiceProfile.learned(context)) R.string.voice_press_or_call else R.string.voice_press_only)
            val rows = change.rows.take(LINES).map { listOfNotNull(it.title, it.before, it.next).joinToString(if (it.before == null) " · " else " ") }
            val answer = if (turn.aside) turn.words else turn.lead?.let { "$it $ask" }
            val lines = listOfNotNull(answer) + listed(turn) + rows + press
            val yes = NotificationCompat.Action.Builder(0, change.yes, change(ChangeReceiver.YES, change, 24))
                .setAuthenticationRequired(true)
                .build()
            notice.setContentTitle(if (answer == null) ask else turn.heard ?: "헤이 어니스트")
                .setContentText(answer ?: press)
                .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
                .addAction(yes)
                .addAction(0, change.no, change(ChangeReceiver.NO, change, 25))
        }
        manager.cancel(ANSWER_ID)
        notify(QUESTION_ID, notice.build())
    }

    fun hideQuestion() = manager.cancel(QUESTION_ID)

    fun hideAnswer() = manager.cancel(ANSWER_ID)

    fun leave(order: VoiceOrder, cut: Boolean) = order(order, false, cut)

    fun placed(order: VoiceOrder) = order(order, true, told = order.say)

    fun late(turn: VoiceTurn, cut: Boolean = false) = turn(turn, false, cut)

    fun unreadable() = again("말씀을 알아듣지 못했어요", "저장해 둔 말을 글로 옮기지 못했어요. 누르면 다시 말할 수 있어요")

    private fun refused() = again("하신 말씀을 처리하지 못했어요", "누르면 다시 말할 수 있어요")

    private fun again(title: String, text: String) {
        val notice = base(RESULT)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(screen(VoiceTalkActivity::class.java, 16))
            .build()
        notify(UNREADABLE_ID, notice)
    }

    fun unattached(what: String, url: String?) {
        val name = FILES[what] ?: "파일을"
        val tag = "$name $url"
        val notice = base(RESULT)
            .setContentTitle("$name 이슈에 올리지 못했어요")
            .setContentText("누르면 이슈가 열려요. 거기서 직접 올려 주세요")
            .setAutoCancel(true)
            .setContentIntent(page(url, tag.hashCode()))
            .build()
        notify(UNATTACHED_ID, notice, tag)
    }

    fun limit(limit: Limit, spoken: Boolean) {
        val kind = limit.kind ?: return
        if (VoicePrefs.limitTold(context) == kind) return
        VoicePrefs.setLimitTold(context, kind)
        val need = Need(kind)
        val open = screen(need, 28, limit.url)
        val notice = base(NEWS)
            .setContentTitle(context.getString(if (kind == Limit.CREDIT) R.string.voice_credit else R.string.voice_cap))
            .setContentText(limit.words)
            .setStyle(NotificationCompat.BigTextStyle().bigText(limit.words))
            .setAutoCancel(true)
            .setSilent(spoken)
            .setContentIntent(open)
            .addAction(0, context.getString(need.words), open)
            .build()
        notify(LIMIT_ID, notice)
    }

    fun hideLimit() = manager.cancel(LIMIT_ID)

    fun news(news: VoiceNews): Boolean {
        if (!manager.areNotificationsEnabled()) return false
        val outside = news.url?.takeIf { it.startsWith("https://") && !it.startsWith(AppConfig.BASE_WEB) }
        val code = news.id.hashCode()
        val open = if (outside == null) {
            page(news.url, code)
        } else {
            PendingIntent.getActivity(context, code, Intent(Intent.ACTION_VIEW, Uri.parse(outside)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), FLAGS)
        }
        val notice = base(NEWS)
            .setContentTitle(news.title)
            .setContentText(news.text)
            .setAutoCancel(true)
            .setContentIntent(open)
        if (news.text != null) notice.setStyle(NotificationCompat.BigTextStyle().bigText(news.text))
        notify(NEWS_ID, notice.build(), news.id)
        return true
    }

    fun hideResult() = manager.cancel(RESULT_ID)

    fun off(why: String? = null) {
        val notice = base(STOPPED)
            .setContentTitle("헤이 어니스트가 꺼졌어요")
            .setContentText(listOfNotNull(why, "누르면 다시 켜져요").joinToString(" "))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(screen(VoiceWakeUpActivity::class.java, 14))
            .build()
        notify(OFF_ID, notice)
    }

    fun clearOff() = manager.cancel(OFF_ID)

    private fun order(order: VoiceOrder, spoken: Boolean, cut: Boolean = false, told: String? = null, needs: List<Need> = emptyList()) {
        if (order.cancelled) manager.cancel(RESULT_ID)
        if (order.cancelled || !order.made) return
        val now = System.currentTimeMillis()
        val made = context.getString(if (cut) R.string.voice_cut else R.string.voice_made)
        val hidden = VoicePrefs.personal(context, order.id)
        val where = when {
            hidden -> context.getString(R.string.voice_locked)
            else -> told ?: listOfNotNull(made, order.project, order.begins(now)).joinToString(" · ")
        }
        val builder = base(RESULT)
            .setContentTitle(order.title?.takeIf { !hidden } ?: made)
            .setContentText(where)
            .setAutoCancel(true)
            .setSilent(spoken)
            .setContentIntent(page(order.issueUrl))
        if (!spoken && (order.status == "created" || order.status == "need_project")) {
            builder.addAction(0, "바로 시작", order(OrderReceiver.ACTION_START, order.id, 21))
        }
        val left = order.cancelMs(now)
        if (left > 0) {
            builder.addAction(
                NotificationCompat.Action.Builder(0, context.getString(R.string.voice_cancel), order(OrderReceiver.ACTION_CANCEL, order.id, 22))
                    .setAuthenticationRequired(true)
                    .build()
            )
            closeCancelIn(left, order.id)
        }
        if (needs.isNotEmpty()) Need.together(needs).let { builder.addAction(0, context.getString(it.words), screen(it, 30)) }
        order.transcript?.takeIf { !hidden }?.let { builder.setStyle(NotificationCompat.BigTextStyle().bigText("$where\n“$it”")) }
        notify(RESULT_ID, builder.build())
    }

    private fun closeCancelIn(ms: Long, id: Long) {
        val app = context.applicationContext
        later.removeCallbacksAndMessages(null)
        later.postDelayed({ VoiceNotices(app).closeCancel() }, ms)
        val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val at = SystemClock.elapsedRealtime() + ms
        val wake = order(OrderReceiver.ACTION_LATE, id, 26)
        if (Build.VERSION.SDK_INT >= 31 && !alarms.canScheduleExactAlarms()) {
            alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, wake)
        } else {
            alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, wake)
        }
    }

    fun closeCancel() {
        val shown = manager.activeNotifications.firstOrNull { it.id == RESULT_ID }?.notification ?: return
        val cancel = context.getString(R.string.voice_cancel)
        val left = shown.actions.orEmpty().filter { it.title.toString() != cancel }
        if (left.size == shown.actions.orEmpty().size) return
        shown.actions = null
        notify(RESULT_ID, Notification.Builder.recoverBuilder(context, shown).setActions(*left.toTypedArray()).setOnlyAlertOnce(true).build())
    }

    private fun base(channel: String): NotificationCompat.Builder = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_stat_voice)
        .setColor(ContextCompat.getColor(context, R.color.ic_launcher_bg))
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)

    private fun notify(id: Int, notice: Notification, tag: String? = null) {
        try {
            manager.notify(tag, id, notice)
        } catch (e: SecurityException) {
        }
    }

    private fun page(url: String?, code: Int = 15): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(AppConfig.EXTRA_OPEN_URL, url ?: AppConfig.BASE_WEB)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(context, code, intent, FLAGS)
    }

    private fun screen(activity: Class<*>, code: Int): PendingIntent = PendingIntent.getActivity(
        context,
        code,
        Intent(context, activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        FLAGS
    )

    private fun card(turn: VoiceTurn, code: Int): PendingIntent =
        PendingIntent.getActivity(context, code, VoiceTalkActivity.kept(context, turn.id), FLAGS)

    private fun service(action: String, code: Int): PendingIntent =
        PendingIntent.getService(context, code, Intent(context, VoiceService::class.java).setAction(action), FLAGS)

    private fun order(action: String, id: Long, code: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        code,
        Intent(context, OrderReceiver::class.java).setAction(action).putExtra(OrderReceiver.EXTRA_ID, id),
        FLAGS
    )

    private fun change(action: String, change: VoiceChange, code: Int): PendingIntent =
        PendingIntent.getBroadcast(context, code, ChangeReceiver.intent(context, action, change), FLAGS)

    companion object {
        private val later = Handler(Looper.getMainLooper())
        const val LISTENING_ID = 2930
        private const val RESULT_ID = 2931
        private const val OFF_ID = 2932
        private const val UNREADABLE_ID = 2933
        private const val TALKING_ID = 2934
        private const val ANSWER_ID = 2935
        private const val QUESTION_ID = 2936
        private const val UNATTACHED_ID = 2937
        private const val LIMIT_ID = 2938
        private const val NEWS_ID = 2939
        private const val LISTENING = "voice_listening"
        private const val RESULT = "voice_result"
        private const val TALKING = "voice_talking"
        private const val STOPPED = "voice_stopped"
        private const val NEWS = "voice_news"
        private const val LINES = 4
        private const val TALKING_MS = 90_000L
        private const val SPARE_MS = 30_000L
        private val FILES = mapOf("recording" to "통화 녹음을", "picture" to "사진을", "photo" to "사진을")
        private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    }
}
