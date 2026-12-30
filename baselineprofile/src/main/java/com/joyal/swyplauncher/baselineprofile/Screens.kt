package com.joyal.swyplauncher.baselineprofile

import android.content.Intent
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until

internal const val PACKAGE_NAME = "com.joyal.swyplauncher"

/** The search field of keyboard mode. */
internal val searchField: BySelector = By.clazz("android.widget.EditText")

/**
 * Opens the assistant in keyboard mode. By name: the app icon, which a benchmark starts by default,
 * leads to the welcome or settings. The mode stays selected in the app afterwards.
 */
internal fun MacrobenchmarkScope.startAssistant() = startActivityAndWait(
    Intent(Intent.ACTION_ASSIST)
        .setClassName(PACKAGE_NAME, "$PACKAGE_NAME.ui.AssistActivity")
        .putExtra("launcher_mode", "KEYBOARD")
)

internal fun MacrobenchmarkScope.startSettings() = startActivityAndWait(
    Intent(Intent.ACTION_MAIN).setClassName(PACKAGE_NAME, "$PACKAGE_NAME.SettingsActivity")
)

/** [startAssistant], then waits until it can be typed in. Expects the phone to be in English. */
internal fun MacrobenchmarkScope.openAssistant() {
    startAssistant()
    // A new install asks for usage access half a second after it opened, once
    device.wait(Until.findObject(By.text("Not Now")), PROMPT_TIMEOUT_MS)?.click()
    waitFor(searchField)
    Thread.sleep(SETTLE_MS)
}

internal fun MacrobenchmarkScope.waitFor(selector: BySelector): UiObject2 =
    checkNotNull(device.wait(Until.findObject(selector), TIMEOUT_MS)) { "Not on screen: $selector" }

/** Time for the sheet's and the keyboard's animations to end. */
internal const val SETTLE_MS = 1_000L
private const val PROMPT_TIMEOUT_MS = 1_500L
private const val TIMEOUT_MS = 5_000L
