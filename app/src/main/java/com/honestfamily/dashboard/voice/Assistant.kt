package com.honestfamily.dashboard.voice

import android.app.role.RoleManager
import android.content.Context
import android.os.Build

object Assistant {
    fun chosen(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 29) return false
        val roles = context.getSystemService(RoleManager::class.java) ?: return false
        return roles.isRoleAvailable(RoleManager.ROLE_ASSISTANT) && roles.isRoleHeld(RoleManager.ROLE_ASSISTANT)
    }
}
