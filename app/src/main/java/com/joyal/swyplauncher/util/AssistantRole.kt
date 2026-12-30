package com.joyal.swyplauncher.util

import android.app.role.RoleManager
import android.content.Context

/** Whether Swyp is the phone's default assistant. */
fun isAssistantRoleHeld(context: Context): Boolean = try {
    context.getSystemService(RoleManager::class.java)
        ?.isRoleHeld(RoleManager.ROLE_ASSISTANT) == true
} catch (_: Exception) {
    false
}
