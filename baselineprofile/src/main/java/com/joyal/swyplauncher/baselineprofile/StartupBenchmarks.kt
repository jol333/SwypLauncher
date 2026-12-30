package com.joyal.swyplauncher.baselineprofile

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * How long the assistant takes to open in a new process, with different compilation modes to verify
 * the effectiveness of the baseline profile, and how long settings take.
 *
 * To run the benchmarks without losing the app's settings on the phone (Gradle's
 * `connectedBenchmarkReleaseAndroidTest` uninstalls the app when it is done):
 *
 *     ./gradlew :app:assembleBenchmarkRelease :baselineprofile:assembleBenchmarkRelease
 *     adb install -r app/build/outputs/apk/benchmarkRelease/app-benchmarkRelease.apk
 *     adb install -r baselineprofile/build/outputs/apk/benchmarkRelease/baselineprofile-benchmarkRelease.apk
 *     adb shell am instrument -w \
 *         -e class com.joyal.swyplauncher.baselineprofile.InteractionBenchmarks#search \
 *         com.joyal.swyplauncher.baselineprofile/androidx.test.runner.AndroidJUnitRunner
 *
 * An emulator also needs `-e androidx.benchmark.suppressErrors EMULATOR`; its numbers are only good for
 * comparing two builds on it.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class StartupBenchmarks {

    @get:Rule
    val rule = MacrobenchmarkRule()

    /** Without any compilation (worst case). */
    @Test
    fun assistantCompilationNone() = benchmark(CompilationMode.None()) { startAssistant() }

    /** With the baseline profile: what users have after installing the app from the Play Store. */
    @Test
    fun assistantCompilationBaselineProfile() = benchmark(BASELINE_PROFILE) { startAssistant() }

    /** With everything compiled (best case). */
    @Test
    fun assistantCompilationFull() = benchmark(CompilationMode.Full()) { startAssistant() }

    @Test
    fun settings() = benchmark(BASELINE_PROFILE) { startSettings() }

    private fun benchmark(compilationMode: CompilationMode, start: MacrobenchmarkScope.() -> Unit) {
        rule.measureRepeated(
            packageName = PACKAGE_NAME,
            metrics = listOf(StartupTimingMetric()),
            compilationMode = compilationMode,
            startupMode = StartupMode.COLD,
            iterations = 5,
            setupBlock = { pressHome() },
            measureBlock = start
        )
    }

    private companion object {
        val BASELINE_PROFILE = CompilationMode.Partial(BaselineProfileMode.Require)
    }
}
