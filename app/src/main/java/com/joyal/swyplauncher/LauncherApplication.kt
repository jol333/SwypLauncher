package com.joyal.swyplauncher

import android.app.Application
import android.content.ComponentCallbacks2
import androidx.work.Configuration
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import com.joyal.swyplauncher.data.repository.AppUsageRepository
import com.joyal.swyplauncher.domain.model.AppChangeEvent
import com.joyal.swyplauncher.domain.repository.AppRepository
import com.joyal.swyplauncher.domain.repository.IconPackRepository
import com.joyal.swyplauncher.domain.repository.MLKitRepository
import com.joyal.swyplauncher.domain.usecase.DownloadHandwritingModelUseCase
import com.joyal.swyplauncher.ui.util.AppIconFetcher
import com.joyal.swyplauncher.ui.util.AppIconPreviewFetcher
import com.joyal.swyplauncher.ui.util.AppIconPreviewKeyer
import com.joyal.swyplauncher.ui.util.AppIconRenderer
import com.joyal.swyplauncher.ui.util.IconPackIconFetcher
import com.joyal.swyplauncher.ui.util.IconPackIconKeyer
import com.joyal.swyplauncher.util.AppWorkerFactory
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okio.Path.Companion.toOkioPath
import kotlin.concurrent.thread

@HiltAndroidApp
class LauncherApplication : Application(), SingletonImageLoader.Factory, Configuration.Provider {

    // All Lazy: Hilt fills these fields on the main thread before onCreate() runs, and building the
    // repositories behind them there (receivers, DataStore, prefs) is paid on every process start,
    // including the background ones low-end phones report as ANRs. The background work below
    // creates them instead.
    @Inject
    lateinit var downloadHandwritingModelUseCase: Lazy<DownloadHandwritingModelUseCase>

    @Inject
    lateinit var mlKitRepository: Lazy<MLKitRepository>

    @Inject
    lateinit var appRepository: Lazy<AppRepository>

    @Inject
    lateinit var appUsageRepository: Lazy<AppUsageRepository>

    @Inject
    lateinit var iconPackRepository: Lazy<IconPackRepository>

    // Process-lifetime scope for fire-and-forget startup work (lives as long as the process).
    private val appScope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.IO) }

    override fun onCreate() {
        super.onCreate()
        // A plain thread, so that not even loading the coroutine classes holds up the main thread
        thread(name = "app-init") {
            prewarmAppListInBackground()
            downloadHandwritingModelInBackground()
            keepIconPacksInSync()
        }
    }

    // Icon packs are ordinary apps: when one is updated or removed, whatever was cached from it
    // is stale. And whenever icons may look different, bump the Compose-visible version that is
    // part of every app icon's request, so icons on screen reload.
    private fun keepIconPacksInSync() {
        appScope.launch {
            appRepository.get().observeAppChanges().collect { event ->
                val packageName = when (event) {
                    is AppChangeEvent.AppInstalled -> event.packageName
                    is AppChangeEvent.AppUninstalled -> event.packageName
                }
                iconPackRepository.get().onPackageChanged(packageName)
            }
        }
        appScope.launch {
            iconPackRepository.get().iconVersion.collect { AppIconFetcher.iconVersion = it }
        }
    }

    // The assistant overlay is usually the first thing shown by a new process. Get the persisted
    // app list and the usage ranking into memory while the activity is still being created, so
    // its first frame can already contain the apps. Both are cheap and best-effort.
    private fun prewarmAppListInBackground() {
        appScope.launch {
            try {
                appRepository.get().restoreCachedApps()
            } catch (e: Exception) {
                // The assistant falls back to its normal loading path.
            }
        }
        appScope.launch {
            try {
                appUsageRepository.get().prewarm()
            } catch (e: Exception) {
                // Computed on demand instead.
            }
        }
    }

    // Download handwriting model in background on first launch
    private fun downloadHandwritingModelInBackground() {
        appScope.launch {
            try {
                downloadHandwritingModelUseCase.get()()
            } catch (e: Exception) {
                // Silently fail - user will be prompted to download when they use handwriting mode
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Once our UI is hidden (or the process is a background LRU candidate), release the
        // ML Kit recognizers' native model buffers. The model stays on disk, so the next
        // handwriting/voice use re-creates the client locally — no re-download.
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            mlKitRepository.get().cleanup()
            // Parsed icon packs and their open APKs; re-read when an icon next needs rendering
            iconPackRepository.get().trimMemory()
        }
    }

    // WorkManager only runs the widget's Glance jobs and the one-time handwriting model download, yet
    // its startup initializer opened its database and reconciled jobs on every process start,
    // competing for disk with the assistant's cold start (seen in ANR traces on low-end phones). Its
    // initializer is removed in the manifest, so it is created from this configuration the first time
    // the widget (or a scheduled job) asks for it.
    override fun getWorkManagerConfiguration(): Configuration =
        Configuration.Builder().setWorkerFactory(AppWorkerFactory()).build()

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.30) // Increased to 30% for better icon caching
                    .strongReferencesEnabled(true) // Keep strong references to prevent GC during scrolling
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache").toOkioPath())
                    .maxSizeBytes(100 * 1024 * 1024) // Increased to 100MB for persistent cache
                    .build()
            }
            .components {
                val iconPacks = iconPackRepository.get()
                val renderer = AppIconRenderer(context, iconPacks)
                add(AppIconFetcher.Factory(context, renderer, iconPacks))
                // Icon pack previews and the icons inside a pack
                add(AppIconPreviewKeyer)
                add(AppIconPreviewFetcher.Factory(renderer))
                add(IconPackIconKeyer)
                add(IconPackIconFetcher.Factory(renderer))
            }
            .build()
    }
}
