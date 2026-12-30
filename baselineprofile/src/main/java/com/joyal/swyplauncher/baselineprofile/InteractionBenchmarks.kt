package com.joyal.swyplauncher.baselineprofile

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.ExperimentalMetricApi
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.Metric
import androidx.benchmark.macro.TraceSectionMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * How smooth the assistant is in use, and how long a search takes. See [StartupBenchmarks] for how to
 * run them.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class InteractionBenchmarks {

    @get:Rule
    val rule = MacrobenchmarkRule()

    /** The frames of the sheet and the keyboard sliding in, with the app already running. */
    @Test
    fun openWithKeyboard() = benchmark(
        setup = {
            openAssistant() // for the usage access prompt, and so that the process runs
            pressHome()
        }
    ) {
        startAssistant()
        Thread.sleep(SETTLE_MS)
    }

    /** Typing an app's name: `SwypSearch` is the time from the end of the typing delay to the results. */
    @OptIn(ExperimentalMetricApi::class)
    @Test
    fun search() = benchmark(
        TraceSectionMetric("SwypSearch", TraceSectionMetric.Mode.Average),
        TraceSectionMetric("SwypSearch", TraceSectionMetric.Mode.Max),
        setup = { openAssistant() }
    ) {
        val field = waitFor(searchField)
        for (length in 1..QUERY.length) {
            field.text = QUERY.take(length)
            Thread.sleep(PAUSE_BETWEEN_KEYS_MS)
        }
    }

    @Test
    fun scrollApps() = benchmark(setup = { openAssistant() }) {
        val list = waitFor(By.scrollable(true))
        list.setGestureMargin(device.displayWidth / 5) // clear of the system's own edge gestures
        repeat(2) { list.fling(Direction.DOWN) }
        repeat(2) { list.fling(Direction.UP) }
    }

    private fun benchmark(
        vararg metrics: Metric,
        setup: MacrobenchmarkScope.() -> Unit,
        measure: MacrobenchmarkScope.() -> Unit
    ) = rule.measureRepeated(
        packageName = PACKAGE_NAME,
        metrics = listOf(FrameTimingMetric()) + metrics,
        compilationMode = CompilationMode.Partial(BaselineProfileMode.Require),
        iterations = 5,
        setupBlock = {
            pressHome()
            setup()
        },
        measureBlock = measure
    )

    private companion object {
        const val QUERY = "sett"
        // Longer than the delay before a search starts (KeyboardModeScreen), so that each letter gets one
        const val PAUSE_BETWEEN_KEYS_MS = 450L
    }
}
