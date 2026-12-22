package com.joyal.swyplauncher.util

import android.annotation.SuppressLint
import android.content.Context
import androidx.glance.session.SessionWorker
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import com.google.mlkit.vision.digitalink.recognition.downloading.DigitalInkRecognitionFileDependencyManager
import kotlinx.coroutines.Dispatchers

/**
 * Creates the two library workers that need something WorkManager's reflective default can't give
 * them. Returning null falls back to that default.
 */
class AppWorkerFactory : WorkerFactory() {

    // Glance's composition expects to be confined to one thread at a time, like on Main
    private val glanceDispatcher = Dispatchers.Default.limitedParallelism(1)

    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters
    ): ListenableWorker? = try {
        when (workerClassName) {
            SessionWorker::class.java.name -> createGlanceWorker(appContext, workerParameters)
            DigitalInkRecognitionFileDependencyManager.DownloadWorker::class.java.name -> {
                // A model download resumed in a new process: nothing else has set up ML Kit there
                MlKitInitializer.ensureInitialized(appContext)
                null
            }
            else -> null
        }
    } catch (_: Exception) {
        // Glance's keep-alive work has no session key, which its constructor rejects. An exception
        // from here would crash the process; the default path fails just that job.
        null
    }

    // By default Glance composes the widget and translates all 16 of its sizes to RemoteViews on
    // the main thread, which caused ANRs on low-end phones. The dispatcher parameter is the only
    // way to change that; it is library-restricted API, so re-check it when updating Glance.
    @SuppressLint("RestrictedApi")
    private fun createGlanceWorker(appContext: Context, params: WorkerParameters): ListenableWorker =
        SessionWorker(appContext, params, coroutineContext = glanceDispatcher)
}
