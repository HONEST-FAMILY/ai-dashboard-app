package com.honestfamily.dashboard.voice

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.widget.Toast

class Press(val act: Act, val id: Long, val code: String? = null) {
    enum class Act(val path: String) { YES("approve"), NO("decline"), UNDO("undo"), CANCEL("cancel") }

    companion object {
        fun needsUnlock(context: Context): Boolean {
            val guard = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            if (Build.VERSION.SDK_INT >= 31 || !guard.isKeyguardLocked) return false
            Toast.makeText(context, "잠금을 푼 뒤에 눌러 주세요", Toast.LENGTH_LONG).show()
            return true
        }
    }
}
