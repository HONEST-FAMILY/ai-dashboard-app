package com.honestfamily.dashboard.wear.work

import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class WorkReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val id = intent.getLongExtra(ITEM, 0)
        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(TEXT)?.toString()?.trim()
        val wait = goAsync()
        CoroutineScope(Dispatchers.Main).launch {
            val repo = WorkRepo.get(app)
            try {
                withTimeoutOrNull(WAIT_MS) {
                    repo.awaitReady()
                    when (intent.action) {
                        DONE -> repo.done(id)
                        ORDER -> if (!text.isNullOrEmpty()) repo.order(id, text)
                    }
                    if (id != 0L) {
                        WorkNotices.clear(app, id)
                        repo.hush(waiting = false)
                    }
                    if (intent.action == LOOK) repo.check() else repo.sync(false)
                }
            } finally {
                repo.arm()
                wait.finish()
            }
        }
    }

    companion object {
        const val LOOK = "com.honestfamily.dashboard.work.LOOK"
        const val DONE = "com.honestfamily.dashboard.work.DONE"
        const val ORDER = "com.honestfamily.dashboard.work.ORDER"
        const val ITEM = "item"
        const val TEXT = "text"
        private const val WAIT_MS = 9_500L
    }
}
