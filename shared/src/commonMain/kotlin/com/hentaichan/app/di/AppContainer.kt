package com.hentaichan.app.di

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.size.Precision
import com.hentaichan.app.data.importer.ExternalLibraryImporter
import com.hentaichan.app.data.local.AppDatabase
import com.hentaichan.app.data.local.AppDatabaseMigrations
import com.hentaichan.app.data.preferences.SettingsRepository
import com.hentaichan.app.data.remote.adapter.CatalogClient
import com.hentaichan.app.data.remote.adapter.ConfigLoader
import com.hentaichan.app.data.remote.adapter.ReaderParser
import com.hentaichan.app.data.remote.adapter.SignedUrlCache
import com.hentaichan.app.data.remote.adapter.TagDictionaryParser
import com.hentaichan.app.data.remote.network.BypassConfigProvider
import com.hentaichan.app.data.remote.network.BypassNetworkModule
import com.hentaichan.app.data.remote.network.InMemoryCookieJar
import com.hentaichan.app.data.repository.GalleryRepository
import com.hentaichan.app.data.repository.LibraryRepository
import com.hentaichan.app.data.repository.PendingDeletionCoordinator
import com.hentaichan.app.data.sync.WebDavSyncManager
import com.hentaichan.app.data.translation.CodexGatewayTranslator
import com.hentaichan.app.data.translation.CodexOAuthManager
import com.hentaichan.app.data.translation.CodexVersionManager
import com.hentaichan.app.data.translation.EmbeddedCodexGatewayServer
import com.hentaichan.app.data.translation.LocalModelManager
import com.hentaichan.app.data.translation.MangaTranslationOrchestrator
import com.hentaichan.app.data.translation.TranslatedImageExporter
import com.hentaichan.app.data.update.AppUpdateChecker
import com.hentaichan.app.data.worker.OfflineStorageManager
import com.hentaichan.app.platform.BackgroundWorkScheduler
import com.hentaichan.app.platform.PlatformEnvironment
import com.hentaichan.app.platform.PlatformFileSystem
import com.hentaichan.app.platform.PlatformTranslationFactory
import com.hentaichan.app.platform.PlatformUpdateInstaller
import com.hentaichan.app.presentation.common.SearchSessionStore
import com.hentaichan.app.presentation.detail.DetailViewModel
import com.hentaichan.app.presentation.explore.ExploreViewModel
import com.hentaichan.app.presentation.library.LibraryViewModel
import com.hentaichan.app.presentation.settings.SettingsViewModel
import com.hentaichan.app.presentation.viewer.ViewerViewModel
import com.hentaichan.app.presentation.viewer.VolumeKeyDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import java.io.File
import kotlin.reflect.KClass

class AppContainer(
    val environment: PlatformEnvironment,
    val fileSystem: PlatformFileSystem,
    workSchedulerFactory: (AppContainer) -> BackgroundWorkScheduler,
    updateInstallerFactory: (AppContainer) -> PlatformUpdateInstaller,
) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val json = BypassNetworkModule.provideJson()
    val bypassConfigProvider = BypassConfigProvider()
    val trustManager = BypassNetworkModule.provideTrustManager()
    val dns = BypassNetworkModule.provideRoutingDns(bypassConfigProvider)
    val proxySelector = BypassNetworkModule.provideDynamicProxySelector(bypassConfigProvider)
    val cookieJar = InMemoryCookieJar()

    val apiOkHttpClient: OkHttpClient = BypassNetworkModule.provideApiOkHttpClient(
        configProvider = bypassConfigProvider,
        dns = dns,
        proxySelector = proxySelector,
        cookieJar = cookieJar,
        trustManager = trustManager,
    )

    val plainOkHttpClient: OkHttpClient = BypassNetworkModule.providePlainOkHttpClient(
        dns = dns,
        proxySelector = proxySelector,
        trustManager = trustManager,
    )

    val retrofit = BypassNetworkModule.provideRetrofit(apiOkHttpClient, json)
    val khentaiApi = BypassNetworkModule.provideKhentaiApi(retrofit)

    val configLoader = ConfigLoader(khentaiApi, json)
    val readerParser = ReaderParser(json)
    val catalogClient = CatalogClient(khentaiApi, configLoader, readerParser)
    val signedUrlCache = SignedUrlCache(catalogClient)
    val tagDictionaryParser = TagDictionaryParser(json)

    val imageOkHttpClient: OkHttpClient = BypassNetworkModule.provideImageOkHttpClient(
        configProvider = bypassConfigProvider,
        dns = dns,
        proxySelector = proxySelector,
        trustManager = trustManager,
        signedUrlCache = signedUrlCache,
    )

    val database: AppDatabase = environment.createDatabaseBuilder()
        .addMigrations(AppDatabaseMigrations.MIGRATION_1_2, AppDatabaseMigrations.MIGRATION_2_3)
        .build()

    val bookmarkDao = database.bookmarkDao()
    val historyDao = database.historyDao()
    val blacklistDao = database.blacklistDao()
    val offlineGalleryDao = database.offlineGalleryDao()
    val tagDictionaryDao = database.tagDictionaryDao()
    val pageTranslationDao = database.pageTranslationDao()
    val galleryGlossaryDao = database.galleryGlossaryDao()
    val pageBookmarkDao = database.pageBookmarkDao()

    val dataStore = PreferenceDataStoreFactory.createWithPath(
        produceFile = { environment.dataStoreFile().toOkioPath() },
    )

    val settingsRepository = SettingsRepository(
        dataStore = dataStore,
        bypassConfigProvider = bypassConfigProvider,
    )

    val localModelManager = LocalModelManager(
        environment = environment,
        fileSystem = fileSystem,
        settingsRepository = settingsRepository,
        dns = dns,
        proxySelector = proxySelector,
    )

    val workScheduler: BackgroundWorkScheduler by lazy { workSchedulerFactory(this) }

    val offlineStorageManager: OfflineStorageManager by lazy {
        OfflineStorageManager(
            environment = environment,
            workScheduler = workScheduler,
            offlineGalleryDao = offlineGalleryDao,
            pageTranslationDao = pageTranslationDao,
            settingsRepository = settingsRepository,
            modelManager = localModelManager,
        )
    }

    val galleryRepository: GalleryRepository by lazy {
        GalleryRepository(
            environment = environment,
            catalogClient = catalogClient,
            signedUrlCache = signedUrlCache,
            tagDictionaryDao = tagDictionaryDao,
            tagDictionaryParser = tagDictionaryParser,
            offlineGalleryDao = offlineGalleryDao,
            settingsRepository = settingsRepository,
            api = khentaiApi,
            json = json,
        )
    }

    val libraryRepository: LibraryRepository by lazy {
        LibraryRepository(
            database = database,
            bookmarkDao = bookmarkDao,
            historyDao = historyDao,
            blacklistDao = blacklistDao,
            offlineGalleryDao = offlineGalleryDao,
            galleryGlossaryDao = galleryGlossaryDao,
            pageBookmarkDao = pageBookmarkDao,
            settingsRepository = settingsRepository,
        )
    }

    val pendingDeletionCoordinator: PendingDeletionCoordinator by lazy {
        PendingDeletionCoordinator(
            libraryRepository = libraryRepository,
            offlineStorageManager = offlineStorageManager,
        )
    }

    val searchSessionStore: SearchSessionStore by lazy {
        SearchSessionStore(settingsRepository = settingsRepository)
    }

    val externalLibraryImporter: ExternalLibraryImporter by lazy {
        ExternalLibraryImporter(
            environment = environment,
            fileSystem = fileSystem,
            database = database,
            bookmarkDao = bookmarkDao,
            offlineGalleryDao = offlineGalleryDao,
            offlineStorageManager = offlineStorageManager,
            galleryRepository = galleryRepository,
            libraryRepository = libraryRepository,
        )
    }

    val codexOAuthManager: CodexOAuthManager by lazy {
        CodexOAuthManager(
            environment = environment,
            fileSystem = fileSystem,
            settingsRepository = settingsRepository,
            dns = dns,
            proxySelector = proxySelector,
        )
    }

    val codexVersionManager: CodexVersionManager by lazy {
        CodexVersionManager(
            settingsRepository = settingsRepository,
            dns = dns,
            proxySelector = proxySelector,
        )
    }

    val embeddedCodexGatewayServer: EmbeddedCodexGatewayServer by lazy {
        EmbeddedCodexGatewayServer(
            codexOAuthManager = codexOAuthManager,
            codexVersionManager = codexVersionManager,
            dns = dns,
            proxySelector = proxySelector,
        )
    }

    val visionBubbleTranslator by lazy {
        CodexGatewayTranslator(
            dns = dns,
            proxySelector = proxySelector,
        )
    }

    val bubbleDetectorEngine by lazy { PlatformTranslationFactory.createBubbleDetector() }
    val mangaOcrEngine by lazy { PlatformTranslationFactory.createMangaOcr() }
    val localLlmEngine by lazy { PlatformTranslationFactory.createLocalLlm(environment) }

    val translationOrchestrator: MangaTranslationOrchestrator by lazy {
        MangaTranslationOrchestrator(
            environment = environment,
            modelManager = localModelManager,
            detectorEngine = bubbleDetectorEngine,
            ocrEngine = mangaOcrEngine,
            llmEngine = localLlmEngine,
            visionBubbleTranslator = visionBubbleTranslator,
            embeddedCodexGatewayServer = embeddedCodexGatewayServer,
            pageTranslationDao = pageTranslationDao,
            galleryGlossaryDao = galleryGlossaryDao,
            settingsRepository = settingsRepository,
            json = json,
        )
    }

    val translatedImageExporter: TranslatedImageExporter by lazy {
        TranslatedImageExporter(
            environment = environment,
            fileSystem = fileSystem,
            offlineGalleryDao = offlineGalleryDao,
            orchestrator = translationOrchestrator,
            settingsRepository = settingsRepository,
            json = json,
        )
    }

    val webDavSyncManager: WebDavSyncManager by lazy {
        WebDavSyncManager(
            okHttpClient = plainOkHttpClient,
            settingsRepository = settingsRepository,
            libraryRepository = libraryRepository,
        )
    }

    val updateInstaller: PlatformUpdateInstaller by lazy { updateInstallerFactory(this) }

    val appUpdateChecker: AppUpdateChecker by lazy {
        AppUpdateChecker(
            okHttpClient = apiOkHttpClient,
            settingsRepository = settingsRepository,
            platformEnvironment = environment,
            updateInstaller = updateInstaller,
        )
    }

    val volumeKeyDispatcher = VolumeKeyDispatcher()

    fun startBackgroundInit() {
        appScope.launch {
            settingsRepository.syncBypassConfigOnStartup()
            searchSessionStore.restoreFromPersistence()
            libraryRepository.ensureDefaultFolder()
            galleryRepository.ensureTagDictionarySeeded()
            offlineStorageManager.offlineRootDir()
            runCatching {
                val config = galleryRepository.getServerConfig()
                config.thumbServerUrl.toHttpUrlOrNull()?.host?.let { host ->
                    dns.lookup(host)
                }
            }
            runCatching {
                val dav = settingsRepository.webDavConfig.first()
                if (dav.autoSyncOnStart && dav.isConfigured) {
                    webDavSyncManager.syncNow(dav)
                }
            }
        }
        appScope.launch {
            bypassConfigProvider.config.collect { config ->
                val maxConcurrent = config.maxConcurrentImageDownloads.coerceIn(2, 16)
                imageOkHttpClient.dispatcher.maxRequestsPerHost = maxConcurrent
                imageOkHttpClient.dispatcher.maxRequests = maxOf(maxConcurrent * 4, 48)
            }
        }
    }

    fun buildImageLoader(): ImageLoader {
        return ImageLoader.Builder(environment.coilPlatformContext)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { imageOkHttpClient }))
            }
            .precision(Precision.INEXACT)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(environment.coilPlatformContext, 0.30)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(environment.appCacheDir, "coil_image_cache").toOkioPath())
                    .maxSizeBytes(512L * 1024L * 1024L)
                    .build()
            }
            .build()
    }

    fun createExploreViewModel(): ExploreViewModel = ExploreViewModel(
        galleryRepository = galleryRepository,
        libraryRepository = libraryRepository,
        settingsRepository = settingsRepository,
        searchSessionStore = searchSessionStore,
    )

    fun createDetailViewModel(savedStateHandle: SavedStateHandle): DetailViewModel = DetailViewModel(
        savedStateHandle = savedStateHandle,
        galleryRepository = galleryRepository,
        libraryRepository = libraryRepository,
        settingsRepository = settingsRepository,
        offlineStorageManager = offlineStorageManager,
        pendingDeletionCoordinator = pendingDeletionCoordinator,
        searchSessionStore = searchSessionStore,
        localModelManager = localModelManager,
    )

    fun createLibraryViewModel(): LibraryViewModel = LibraryViewModel(
        galleryRepository = galleryRepository,
        libraryRepository = libraryRepository,
        settingsRepository = settingsRepository,
        offlineStorageManager = offlineStorageManager,
        translatedImageExporter = translatedImageExporter,
        pendingDeletionCoordinator = pendingDeletionCoordinator,
        searchSessionStore = searchSessionStore,
        externalLibraryImporter = externalLibraryImporter,
        localModelManager = localModelManager,
    )

    fun createViewerViewModel(savedStateHandle: SavedStateHandle): ViewerViewModel = ViewerViewModel(
        savedStateHandle = savedStateHandle,
        galleryRepository = galleryRepository,
        libraryRepository = libraryRepository,
        settingsRepository = settingsRepository,
        localModelManager = localModelManager,
        translationOrchestrator = translationOrchestrator,
        translatedImageExporter = translatedImageExporter,
        embeddedCodexGatewayServer = embeddedCodexGatewayServer,
        codexOAuthManager = codexOAuthManager,
        volumeKeyDispatcher = volumeKeyDispatcher,
    )

    fun createSettingsViewModel(): SettingsViewModel = SettingsViewModel(
        environment = environment,
        fileSystem = fileSystem,
        settingsRepository = settingsRepository,
        galleryRepository = galleryRepository,
        libraryRepository = libraryRepository,
        offlineStorageManager = offlineStorageManager,
        webDavSyncManager = webDavSyncManager,
        appUpdateChecker = appUpdateChecker,
        localModelManager = localModelManager,
        translationOrchestrator = translationOrchestrator,
        embeddedCodexGatewayServer = embeddedCodexGatewayServer,
        codexOAuthManager = codexOAuthManager,
        codexVersionManager = codexVersionManager,
        externalLibraryImporter = externalLibraryImporter,
    )

    suspend fun clearAllHistoryAndCache(): HistoryCacheClearSummary {
        libraryRepository.clearReadingHistory()
        libraryRepository.clearSearchHistory()
        settingsRepository.clearTransientHistory()
        searchSessionStore.clearAllSearchState()
        val (freedBytes, clearedTranslations) = offlineStorageManager.clearAllCaches()
        signedUrlCache.clear()
        cookieJar.clear()
        runCatching { translationOrchestrator.releaseMemory() }
        return HistoryCacheClearSummary(
            freedBytes = freedBytes,
            clearedTranslationPages = clearedTranslations,
        )
    }

    fun shutdown() {
        runCatching { embeddedCodexGatewayServer.stop() }
        runCatching { translationOrchestrator.releaseMemory() }
    }
}

data class HistoryCacheClearSummary(
    val freedBytes: Long,
    val clearedTranslationPages: Int,
)

val LocalAppContainer = staticCompositionLocalOf<AppContainer> {
    error("AppContainer is not provided")
}

@Composable
inline fun <reified VM : ViewModel> appViewModel(
    key: String? = null,
    crossinline creator: (AppContainer, SavedStateHandle) -> VM,
): VM {
    val container = LocalAppContainer.current
    val factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: KClass<T>, extras: CreationExtras): T {
            val savedStateHandle = extras.createSavedStateHandle()
            return creator(container, savedStateHandle) as T
        }
    }
    return viewModel(modelClass = VM::class, key = key, factory = factory)
}
