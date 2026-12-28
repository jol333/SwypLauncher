package com.joyal.swyplauncher.ui.welcome

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.MotionEvent
import android.view.Window
import android.view.WindowInsets
import androidx.annotation.StringRes
import com.joyal.swyplauncher.R
import com.joyal.swyplauncher.ui.AssistActivity

/** A gesture that opens the default assistant. */
internal enum class AssistCall(
    @param:StringRes val label: Int, @param:StringRes val instruction: Int, @param:StringRes val caption: Int
) {
    CORNER(R.string.welcome_call_corner, R.string.welcome_call_corner_do, R.string.welcome_open_corner),
    SIDE(R.string.welcome_call_side, R.string.welcome_call_side, R.string.welcome_open_side),
    POWER(R.string.welcome_call_power, R.string.welcome_call_power, R.string.welcome_open_power);

    /** A key on the phone's side, which may be set to open something else. */
    val isKey get() = this == SIDE || this == POWER

    companion object {
        val isSamsung = Build.MANUFACTURER.equals("samsung", ignoreCase = true)

        /**
         * What to teach on this phone, the likeliest first. On a Samsung it is the side key whatever
         * the navigation: it has no corner swipe. With navigation buttons it is the power button: holding
         * Home starts Circle to Search where that is on, and Android doesn't let apps read whether it is.
         */
        fun forPhone(hasButtons: Boolean): List<AssistCall> = when {
            isSamsung -> listOf(SIDE)
            hasButtons -> listOf(POWER)
            else -> listOf(CORNER, POWER)
        }
    }
}

/** Opens the first of [actions] this phone has. */
private fun Context.openFirst(vararg actions: String): Boolean = actions.any { action ->
    runCatching { startActivity(Intent(action)) }.isSuccess
}

/**
 * Whether the assistant's page is the list of apps to pick from, as of Android 17. Before, it is a page
 * whose first entry leads to that list.
 */
internal fun Context.opensAssistantList(): Boolean = runCatching {
    packageManager.resolveActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS), 0)
        ?.activityInfo?.packageName?.contains("permissioncontroller") == true
}.getOrDefault(false)

/** Whether this window has the system's back, home and recents buttons beside or below it. */
internal fun Context.hasNavigationButtons(): Boolean {
    var context = this
    while (context !is Activity) context = (context as? ContextWrapper)?.baseContext ?: return false
    val insets = context.window.decorView.rootWindowInsets?.getInsets(WindowInsets.Type.tappableElement()) ?: return false
    return insets.bottom > 0 || insets.left > 0 || insets.right > 0
}

internal fun Context.openAssistantSettings() =
    openFirst(Settings.ACTION_VOICE_INPUT_SETTINGS, Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, Settings.ACTION_SETTINGS)

// Android's own "Press and hold power button" page: exported, but its action is not in the SDK
private const val ACTION_POWER_MENU_SETTINGS = "android.settings.ACTION_POWER_MENU_SETTINGS"

/** Whether the setting for holding the power button can be opened directly. Most brands moved it. */
internal fun Context.hasPowerButtonPage(): Boolean = !AssistCall.isSamsung &&
    runCatching { packageManager.resolveActivity(Intent(ACTION_POWER_MENU_SETTINGS), 0)?.activityInfo?.exported == true }
        .getOrDefault(false)

internal fun Context.openPowerButtonSettings() = if (hasPowerButtonPage()) {
    openFirst(ACTION_POWER_MENU_SETTINGS, Settings.ACTION_SETTINGS)
} else {
    openFirst(Settings.ACTION_SETTINGS)
}

/**
 * Notices when the person's own gesture opens the assistant during practice. Lets them see it, then
 * closes it the way a tap beside the sheet does, unless they have started to use it.
 */
internal class AssistWatcher(private val onOpened: () -> Unit) : Application.ActivityLifecycleCallbacks {
    private var seen: Activity? = null

    override fun onActivityResumed(activity: Activity) {
        if (activity !is AssistActivity || !AssistPractice.isActive || activity === seen) return
        seen = activity
        onOpened()

        val window = activity.window
        val callback = window.callback ?: return
        var isTouched = false
        window.callback = object : Window.Callback by callback {
            override fun dispatchTouchEvent(event: MotionEvent?): Boolean {
                isTouched = true
                return callback.dispatchTouchEvent(event)
            }
        }
        window.decorView.postDelayed({
            if (isTouched || activity.isFinishing || activity.isDestroyed) return@postDelayed
            val now = SystemClock.uptimeMillis()
            val x = window.decorView.width / 2f
            val y = window.decorView.height * 0.12f
            for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                val event = MotionEvent.obtain(now, now, action, x, y, 0)
                callback.dispatchTouchEvent(event)
                event.recycle()
            }
        }, 1_800)
    }

    override fun onActivityDestroyed(activity: Activity) {
        if (activity === seen) seen = null
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
}
