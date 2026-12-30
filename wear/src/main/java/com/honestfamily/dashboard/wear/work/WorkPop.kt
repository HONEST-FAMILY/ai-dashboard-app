package com.honestfamily.dashboard.wear.work

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.honestfamily.dashboard.wear.WorkPopActivity

data class Pop(
    val id: Long,
    val project: String?,
    val color: String?,
    val title: String,
    val status: String,
    val tone: Tone,
    val detail: String?,
    val more: Int = 0,
) {
    fun into(intent: Intent): Intent = intent
        .putExtra(WorkReceiver.ITEM, id)
        .putExtra("project", project)
        .putExtra("color", color)
        .putExtra("title", title)
        .putExtra("status", status)
        .putExtra("tone", tone.name)
        .putExtra("detail", detail)
        .putExtra("more", more)

    companion object {
        fun ended(items: List<WorkItem>): Pop? {
            val item = items.firstOrNull() ?: return null
            val ai = item.ai ?: return null
            val status = WorkText.ended(ai)
            return Pop(
                id = item.id,
                project = item.project,
                color = item.color,
                title = item.title,
                status = status.text,
                tone = status.tone,
                detail = ai.todo.firstOrNull() ?: ai.summary,
                more = items.size - 1,
            )
        }

        fun lost(title: String, why: String): Pop = Pop(0, null, null, title, "안 됐어요", Tone.BAD, why)

        fun of(intent: Intent): Pop? {
            val title = intent.getStringExtra("title") ?: return null
            return Pop(
                id = intent.getLongExtra(WorkReceiver.ITEM, 0),
                project = intent.getStringExtra("project"),
                color = intent.getStringExtra("color"),
                title = title,
                status = intent.getStringExtra("status").orEmpty(),
                tone = Tone.entries.find { it.name == intent.getStringExtra("tone") } ?: Tone.PLAIN,
                detail = intent.getStringExtra("detail"),
                more = intent.getIntExtra("more", 0),
            )
        }
    }
}

object WorkPop {
    private const val CODE = 4100

    private fun intent(context: Context, pop: Pop): Intent = pop.into(Intent(context, WorkPopActivity::class.java))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION)

    fun pending(context: Context, pop: Pop): PendingIntent =
        PendingIntent.getActivity(context, CODE, intent(context, pop), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun show(context: Context, pop: Pop) {
        if (!Settings.canDrawOverlays(context)) return
        try {
            context.startActivity(intent(context, pop))
        } catch (e: Exception) {
        }
    }
}
