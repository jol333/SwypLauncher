package com.joyal.swyplauncher.util

import android.content.Context
import com.google.mlkit.common.MlKit

/**
 * Sets up ML Kit on first use. Its own init ContentProvider is removed in the manifest: it ran on
 * the main thread in every process start (also background ones that never touch handwriting) and
 * showed up in ANR traces from low-end phones. Call [ensureInitialized] off the main thread before
 * using any ML Kit API.
 */
object MlKitInitializer {
    private var initialized = false

    // MlKit.initialize() throws when called a second time, hence the flag
    @Synchronized
    fun ensureInitialized(context: Context) {
        if (initialized) return
        MlKit.initialize(context)
        initialized = true
    }
}
