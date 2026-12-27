package com.hentaichan.app

import android.app.Application
import android.content.ComponentCallbacks2
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.hentaichan.app.data.preferences.SettingsRepository
import com.hentaichan.app.data.remote.network.BypassConfigProvider
import com.hentaichan.app.data.remote.network.ImageOkHttpClient
import com.hentaichan.app.data.repository.GalleryRepository
import com.hentaichan.app.data.repository.LibraryRepository
import com.hentaichan.app.data.translation.MangaTranslationOrchestrator
import com.hentaichan.app.data.worker.OfflineStorageManager
import com.hentaichan.app.presentation.common.SearchSessionStore
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import javax.inject.Inject

@HiltAndroidApp
class HentaiChanApplication : Application(), SingletonImageLoader.Factory, Configuration.Provider {

    @Inject
    @ImageOkHttpClient
    lateinit var imageOkHttpClient: OkHttpClient

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var bypassConfigProvider: BypassConfigProvider

    @Inject
    lateinit var searchSessionStore: SearchSessionStore

    @Inject
    lateinit var galleryRepository: GalleryRepository

    @Inject
    lateinit var libraryRepository: LibraryRepository

    @Inject
    lateinit var offlineStorageManager: OfflineStorageManager

    @Inject
    lateinit var translationOrchestrator: MangaTranslationOrchestrator

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            settingsRepository.syncBypassConfigOnStartup()
            searchSessionStore.restoreFromPersistence()
            libraryRepository.ensureDefaultFolder()
            galleryRepository.ensureTagDictionarySeeded()
            offlineStorageManager.offlineRootDir()
        }
        appScope.launch {
            bypassConfigProvider.config.collect { config ->
                val maxConcurrent = config.maxConcurrentImageDownloads.coerceIn(1, 12)
                imageOkHttpClient.dispatcher.maxRequestsPerHost = maxConcurrent
                imageOkHttpClient.dispatcher.maxRequests = maxConcurrent * 2
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            if (::translationOrchestrator.isInitialized) {
                translationOrchestrator.releaseMemory()
            }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { imageOkHttpClient }))
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_image_cache").toOkioPath())
                    .maxSizeBytes(256L * 1024L * 1024L)
                    .build()
            }
            .build()
    }
}
