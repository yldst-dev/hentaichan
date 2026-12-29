package com.hentaichan.app

import android.app.Activity
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.os.Bundle
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.hentaichan.app.data.update.AppUpdateInstaller
import com.hentaichan.app.data.worker.AndroidWorkScheduler
import com.hentaichan.app.data.worker.ExternalImportWorker
import com.hentaichan.app.data.worker.GalleryDownloadWorker
import com.hentaichan.app.data.worker.GalleryPreTranslateWorker
import com.hentaichan.app.data.worker.TagDictionarySyncWorker
import com.hentaichan.app.di.AppContainer
import com.hentaichan.app.domain.translation.CodexLoginState
import com.hentaichan.app.platform.AndroidPlatformEnvironment
import com.hentaichan.app.platform.AndroidPlatformFileSystem
import java.util.concurrent.atomic.AtomicInteger

class HentaiChanApplication : Application(), SingletonImageLoader.Factory, Configuration.Provider {

    lateinit var platformEnvironment: AndroidPlatformEnvironment
        private set

    lateinit var appContainer: AppContainer
        private set

    private val startedActivities = AtomicInteger(0)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(HentaiChanWorkerFactory(appContainer))
            .build()

    override fun onCreate() {
        super.onCreate()
        platformEnvironment = AndroidPlatformEnvironment(
            appContext = this,
            appVersionName = BuildConfig.VERSION_NAME,
            appVersionCode = BuildConfig.VERSION_CODE,
            updateFeedUrl = BuildConfig.UPDATE_FEED_URL,
            mainActivityClass = MainActivity::class.java,
        )
        val fileSystem = AndroidPlatformFileSystem(this)
        appContainer = AppContainer(
            environment = platformEnvironment,
            fileSystem = fileSystem,
            workSchedulerFactory = { AndroidWorkScheduler(this) },
            updateInstallerFactory = { AppUpdateInstaller(platformEnvironment, it.apiOkHttpClient) },
        )

        registerActivityLifecycleCallbacks(
            object : ActivityLifecycleCallbacks {
                override fun onActivityStarted(activity: Activity) {
                    platformEnvironment.attachActivity(activity)
                    startedActivities.incrementAndGet()
                }

                override fun onActivityResumed(activity: Activity) {
                    platformEnvironment.attachActivity(activity)
                }

                override fun onActivityStopped(activity: Activity) {
                    val remaining = startedActivities.decrementAndGet().coerceAtLeast(0)
                    if (remaining == 0 && !activity.isChangingConfigurations) {
                        val loginState = appContainer.codexOAuthManager.loginState.value
                        val oauthInProgress = loginState is CodexLoginState.WaitingForBrowser ||
                            loginState is CodexLoginState.ExchangingToken
                        if (!oauthInProgress) {
                            appContainer.embeddedCodexGatewayServer.stop()
                        }
                    }
                }

                override fun onActivityDestroyed(activity: Activity) {
                    platformEnvironment.detachActivity(activity)
                }

                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
                override fun onActivityPaused(activity: Activity) = Unit
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            },
        )
        appContainer.startBackgroundInit()
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW && ::appContainer.isInitialized) {
            appContainer.translationOrchestrator.releaseMemory()
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return appContainer.buildImageLoader()
    }
}

private class HentaiChanWorkerFactory(
    private val container: AppContainer,
) : WorkerFactory() {
    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters,
    ): ListenableWorker? = when (workerClassName) {
        GalleryDownloadWorker::class.java.name -> GalleryDownloadWorker(
            appContext = appContext,
            workerParams = workerParameters,
            catalogClient = container.catalogClient,
            signedUrlCache = container.signedUrlCache,
            offlineGalleryDao = container.offlineGalleryDao,
            storageManager = container.offlineStorageManager,
            settingsRepository = container.settingsRepository,
            bypassConfigProvider = container.bypassConfigProvider,
            imageOkHttpClient = container.imageOkHttpClient,
            json = container.json,
        )
        GalleryPreTranslateWorker::class.java.name -> GalleryPreTranslateWorker(
            appContext = appContext,
            workerParams = workerParameters,
            galleryRepository = container.galleryRepository,
            orchestrator = container.translationOrchestrator,
            settingsRepository = container.settingsRepository,
        )
        TagDictionarySyncWorker::class.java.name -> TagDictionarySyncWorker(
            appContext = appContext,
            workerParams = workerParameters,
            galleryRepository = container.galleryRepository,
        )
        ExternalImportWorker::class.java.name -> ExternalImportWorker(
            appContext = appContext,
            workerParams = workerParameters,
            importer = container.externalLibraryImporter,
            settingsRepository = container.settingsRepository,
        )
        else -> null
    }
}
