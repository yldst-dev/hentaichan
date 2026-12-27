package com.hentaichan.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.hentaichan.app.data.remote.network.BypassConfigProvider
import com.hentaichan.app.domain.model.DohProvider
import com.hentaichan.app.domain.model.MasterFilterPreset
import com.hentaichan.app.domain.model.NetworkBypassConfig
import com.hentaichan.app.domain.model.PrivacySettings
import com.hentaichan.app.domain.model.ProxyMode
import com.hentaichan.app.domain.model.ReadMode
import com.hentaichan.app.domain.model.ReaderSettings
import com.hentaichan.app.domain.model.SavedExploreQuery
import com.hentaichan.app.domain.model.SavedExploreQueryCodec
import com.hentaichan.app.domain.security.PinHasher
import com.hentaichan.app.domain.translation.HardwareAccelerationMode
import com.hentaichan.app.domain.translation.LocalModelProfile
import com.hentaichan.app.domain.translation.LocalTranslationSettings
import com.hentaichan.app.domain.update.AppUpdateSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "hentaichan_settings")

@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val bypassConfigProvider: BypassConfigProvider,
) {
    private object Keys {
        val DOH_PROVIDER = stringPreferencesKey("doh_provider")
        val SNI_FRAGMENT_ENABLED = booleanPreferencesKey("sni_fragment_enabled")
        val SNI_FRAGMENT_SIZE = intPreferencesKey("sni_fragment_size")
        val SNI_FRAGMENT_DELAY = longPreferencesKey("sni_fragment_delay")
        val PROXY_MODE = stringPreferencesKey("proxy_mode")
        val PROXY_HOST = stringPreferencesKey("proxy_host")
        val PROXY_PORT = intPreferencesKey("proxy_port")
        val MAX_CONCURRENT_IMAGES = intPreferencesKey("max_concurrent_images")

        val READ_MODE = stringPreferencesKey("read_mode")
        val VOLUME_KEY_NAV = booleanPreferencesKey("volume_key_nav")
        val INVERT_TAP_ZONES = booleanPreferencesKey("invert_tap_zones")
        val AUTO_CROP_MARGINS = booleanPreferencesKey("auto_crop_margins")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val AUTO_DOUBLE_PAGE_ON_UNFOLD = booleanPreferencesKey("auto_double_page_on_unfold")

        val FLAG_SECURE = booleanPreferencesKey("flag_secure")
        val INCOGNITO_MODE = booleanPreferencesKey("incognito_mode")
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")

        val EXPLORE_QUERY_JSON = stringPreferencesKey("explore_query_json")
        val LAST_MAIN_TAB = stringPreferencesKey("last_main_tab")
        val LAST_LIBRARY_TAB = stringPreferencesKey("last_library_tab")
        val LAST_LIBRARY_FOLDER_ID = longPreferencesKey("last_library_folder_id")

        val AUTO_UPDATE_CHECK = booleanPreferencesKey("auto_update_check")
        val UPDATE_LAST_CHECKED_AT = longPreferencesKey("update_last_checked_at")
        val UPDATE_SKIPPED_VERSION = stringPreferencesKey("update_skipped_version")

        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val ENABLED_MASTER_FILTERS = stringSetPreferencesKey("enabled_master_filters")
        val TAG_SEED_VERSION = intPreferencesKey("tag_seed_version")

        val TRANSLATION_MODEL_PROFILE = stringPreferencesKey("translation_model_profile")
        val TRANSLATION_ACCELERATION_MODE = stringPreferencesKey("translation_acceleration_mode")
        val TRANSLATION_CUSTOM_MODEL_NAME = stringPreferencesKey("translation_custom_model_name")
        val TRANSLATION_CUSTOM_MODEL_FILE = stringPreferencesKey("translation_custom_model_file")
        val TRANSLATION_AUTO_PREFETCH = booleanPreferencesKey("translation_auto_prefetch")
        val TRANSLATION_CONFIDENCE = floatPreferencesKey("translation_confidence")
        val TRANSLATION_THREADS = intPreferencesKey("translation_threads")
    }

    val bypassConfig: Flow<NetworkBypassConfig> = context.settingsDataStore.data.map { prefs ->
        val config = NetworkBypassConfig(
            dohProvider = prefs[Keys.DOH_PROVIDER]?.let { name ->
                DohProvider.entries.firstOrNull { it.name == name }
            } ?: DohProvider.CLOUDFLARE,
            sniFragmentationEnabled = prefs[Keys.SNI_FRAGMENT_ENABLED] ?: true,
            sniFragmentSizeBytes = prefs[Keys.SNI_FRAGMENT_SIZE]
                ?: NetworkBypassConfig.DEFAULT_FRAGMENT_SIZE_BYTES,
            sniFragmentDelayMillis = prefs[Keys.SNI_FRAGMENT_DELAY]
                ?: NetworkBypassConfig.DEFAULT_FRAGMENT_DELAY_MILLIS,
            proxyMode = prefs[Keys.PROXY_MODE]?.let { name ->
                ProxyMode.entries.firstOrNull { it.name == name }
            } ?: ProxyMode.NONE,
            proxyHost = prefs[Keys.PROXY_HOST].orEmpty(),
            proxyPort = prefs[Keys.PROXY_PORT] ?: 0,
            maxConcurrentImageDownloads = prefs[Keys.MAX_CONCURRENT_IMAGES]
                ?: NetworkBypassConfig.DEFAULT_MAX_CONCURRENT_IMAGES,
        )
        bypassConfigProvider.update(config)
        config
    }

    val readerSettings: Flow<ReaderSettings> = context.settingsDataStore.data.map { prefs ->
        ReaderSettings(
            defaultReadMode = prefs[Keys.READ_MODE]?.let { name ->
                ReadMode.entries.firstOrNull { it.name == name }
            } ?: ReadMode.RTL,
            volumeKeyNavigation = prefs[Keys.VOLUME_KEY_NAV] ?: true,
            invertTapZones = prefs[Keys.INVERT_TAP_ZONES] ?: false,
            autoCropMargins = prefs[Keys.AUTO_CROP_MARGINS] ?: false,
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
            autoDoublePageOnUnfold = prefs[Keys.AUTO_DOUBLE_PAGE_ON_UNFOLD] ?: true,
        )
    }

    private val persistenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val privacyWriteMutex = Mutex()
    private val privacyRevision = AtomicLong(0L)
    @Volatile
    private var isPrivacyHydrated = false
    private val _privacySettings = MutableStateFlow(PrivacySettings())

    init {
        persistenceScope.launch {
            context.settingsDataStore.data.collect { prefs ->
                val diskState = PrivacySettings(
                    flagSecureEnabled = prefs[Keys.FLAG_SECURE] ?: true,
                    incognitoMode = prefs[Keys.INCOGNITO_MODE] ?: false,
                    biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK] ?: false,
                    hasPinConfigured = !prefs[Keys.PIN_HASH].isNullOrBlank() && !prefs[Keys.PIN_SALT].isNullOrBlank(),
                )
                if (privacyRevision.get() == 0L || _privacySettings.value == diskState) {
                    _privacySettings.value = diskState
                    isPrivacyHydrated = true
                }
            }
        }
    }

    val privacySettings: StateFlow<PrivacySettings> = _privacySettings.asStateFlow()

    val updateSettings: Flow<AppUpdateSettings> = context.settingsDataStore.data.map { prefs ->
        AppUpdateSettings(
            autoCheckEnabled = prefs[Keys.AUTO_UPDATE_CHECK] ?: true,
            lastCheckedAtMillis = prefs[Keys.UPDATE_LAST_CHECKED_AT] ?: 0L,
            skippedVersion = prefs[Keys.UPDATE_SKIPPED_VERSION].orEmpty(),
        )
    }

    val hapticsEnabled: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.HAPTICS_ENABLED] ?: true
    }

    val enabledMasterFilters: Flow<Set<MasterFilterPreset>> = context.settingsDataStore.data.map { prefs ->
        val rawNames = prefs[Keys.ENABLED_MASTER_FILTERS].orEmpty()
        rawNames.mapNotNull { name -> MasterFilterPreset.entries.firstOrNull { it.name == name } }.toSet()
    }

    val localTranslationSettings: Flow<LocalTranslationSettings> = context.settingsDataStore.data.map { prefs ->
        val rawProfile = prefs[Keys.TRANSLATION_MODEL_PROFILE]
        val profile = when (rawProfile) {
            "QWEN3_1_7B", "QWEN3_4B" -> LocalModelProfile.QWEN3_1_7B_BALANCED
            "CUSTOM_GGUF" -> LocalModelProfile.CUSTOM_LOCAL
            else -> rawProfile?.let { name ->
                LocalModelProfile.entries.firstOrNull { it.name == name }
            } ?: LocalModelProfile.QWEN3_0_6B_FAST
        }
        val accelMode = prefs[Keys.TRANSLATION_ACCELERATION_MODE]?.let { name ->
            HardwareAccelerationMode.entries.firstOrNull { it.name == name }
        } ?: HardwareAccelerationMode.AUTO

        LocalTranslationSettings(
            selectedProfile = profile,
            accelerationMode = accelMode,
            customModelDisplayName = prefs[Keys.TRANSLATION_CUSTOM_MODEL_NAME].orEmpty(),
            customModelFileName = prefs[Keys.TRANSLATION_CUSTOM_MODEL_FILE].orEmpty(),
            autoPrefetchNextPages = prefs[Keys.TRANSLATION_AUTO_PREFETCH] ?: true,
            confidenceThreshold = (prefs[Keys.TRANSLATION_CONFIDENCE] ?: 0.28f).coerceIn(0.15f, 0.70f),
            threadCount = (prefs[Keys.TRANSLATION_THREADS] ?: 4).coerceIn(2, 8),
        )
    }

    suspend fun syncBypassConfigOnStartup() {
        bypassConfig.first()
    }

    suspend fun updateBypassConfig(transform: (NetworkBypassConfig) -> NetworkBypassConfig) {
        val current = bypassConfig.first()
        val updated = transform(current)
        bypassConfigProvider.update(updated)
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.DOH_PROVIDER] = updated.dohProvider.name
            prefs[Keys.SNI_FRAGMENT_ENABLED] = updated.sniFragmentationEnabled
            prefs[Keys.SNI_FRAGMENT_SIZE] = updated.sniFragmentSizeBytes.coerceIn(5, 256)
            prefs[Keys.SNI_FRAGMENT_DELAY] = updated.sniFragmentDelayMillis.coerceIn(0L, 100L)
            prefs[Keys.PROXY_MODE] = updated.proxyMode.name
            prefs[Keys.PROXY_HOST] = updated.proxyHost.trim()
            prefs[Keys.PROXY_PORT] = updated.proxyPort.coerceIn(0, 65535)
            prefs[Keys.MAX_CONCURRENT_IMAGES] = updated.maxConcurrentImageDownloads.coerceIn(2, 16)
        }
    }

    suspend fun updateReaderSettings(transform: (ReaderSettings) -> ReaderSettings) {
        val current = readerSettings.first()
        val updated = transform(current)
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.READ_MODE] = updated.defaultReadMode.name
            prefs[Keys.VOLUME_KEY_NAV] = updated.volumeKeyNavigation
            prefs[Keys.INVERT_TAP_ZONES] = updated.invertTapZones
            prefs[Keys.AUTO_CROP_MARGINS] = updated.autoCropMargins
            prefs[Keys.KEEP_SCREEN_ON] = updated.keepScreenOn
            prefs[Keys.AUTO_DOUBLE_PAGE_ON_UNFOLD] = updated.autoDoublePageOnUnfold
        }
    }

    fun setFlagSecure(enabled: Boolean) {
        updatePrivacyOptimistic { it.copy(flagSecureEnabled = enabled) }
        persistPrivacyAsync { it[Keys.FLAG_SECURE] = enabled }
    }

    fun setIncognitoMode(enabled: Boolean) {
        updatePrivacyOptimistic { it.copy(incognitoMode = enabled) }
        persistPrivacyAsync { it[Keys.INCOGNITO_MODE] = enabled }
    }

    fun toggleQuickPrivacyMode(): Boolean {
        val nextIncognito = !_privacySettings.value.incognitoMode
        updatePrivacyOptimistic { current ->
            current.copy(
                incognitoMode = nextIncognito,
                flagSecureEnabled = if (nextIncognito) true else current.flagSecureEnabled,
            )
        }
        persistPrivacyAsync { prefs ->
            prefs[Keys.INCOGNITO_MODE] = nextIncognito
            if (nextIncognito) {
                prefs[Keys.FLAG_SECURE] = true
            }
        }
        return nextIncognito
    }

    fun setBiometricLock(enabled: Boolean) {
        updatePrivacyOptimistic { it.copy(biometricLockEnabled = enabled) }
        persistPrivacyAsync { it[Keys.BIOMETRIC_LOCK] = enabled }
    }

    suspend fun setPin(pin: String) {
        val hashed = PinHasher.hashPin(pin)
        updatePrivacyOptimistic { it.copy(hasPinConfigured = true) }
        privacyWriteMutex.withLock {
            context.settingsDataStore.edit {
                it[Keys.PIN_HASH] = hashed.hashBase64
                it[Keys.PIN_SALT] = hashed.saltBase64
            }
        }
    }

    suspend fun clearPin() {
        updatePrivacyOptimistic { it.copy(hasPinConfigured = false, biometricLockEnabled = false) }
        privacyWriteMutex.withLock {
            context.settingsDataStore.edit {
                it.remove(Keys.PIN_HASH)
                it.remove(Keys.PIN_SALT)
                it[Keys.BIOMETRIC_LOCK] = false
            }
        }
    }

    suspend fun verifyPin(pin: String): Boolean {
        val prefs = context.settingsDataStore.data.first()
        val hash = prefs[Keys.PIN_HASH] ?: return false
        val salt = prefs[Keys.PIN_SALT] ?: return false
        return PinHasher.verifyPin(pin, hash, salt)
    }

    suspend fun isIncognitoEnabled(): Boolean {
        if (isPrivacyHydrated || privacyRevision.get() > 0L) {
            return _privacySettings.value.incognitoMode
        }
        return context.settingsDataStore.data.first()[Keys.INCOGNITO_MODE] ?: false
    }

    private fun updatePrivacyOptimistic(transform: (PrivacySettings) -> PrivacySettings) {
        privacyRevision.incrementAndGet()
        isPrivacyHydrated = true
        _privacySettings.update(transform)
    }

    private fun persistPrivacyAsync(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        persistenceScope.launch {
            privacyWriteMutex.withLock {
                context.settingsDataStore.edit(block)
            }
        }
    }

    suspend fun loadExploreQuery(): SavedExploreQuery? {
        val raw = context.settingsDataStore.data.first()[Keys.EXPLORE_QUERY_JSON]
        return SavedExploreQueryCodec.decodeOrNull(raw)
    }

    suspend fun saveExploreQuery(query: SavedExploreQuery) {
        val encoded = SavedExploreQueryCodec.encode(query)
        context.settingsDataStore.edit { it[Keys.EXPLORE_QUERY_JSON] = encoded }
    }

    suspend fun loadLastMainTab(): String? {
        return context.settingsDataStore.data.first()[Keys.LAST_MAIN_TAB]
    }

    suspend fun setLastMainTab(tabName: String) {
        context.settingsDataStore.edit { it[Keys.LAST_MAIN_TAB] = tabName }
    }

    suspend fun loadLastLibraryTab(): String? {
        return context.settingsDataStore.data.first()[Keys.LAST_LIBRARY_TAB]
    }

    suspend fun setLastLibraryTab(tabName: String) {
        context.settingsDataStore.edit { it[Keys.LAST_LIBRARY_TAB] = tabName }
    }

    suspend fun loadLastLibraryFolderId(): Long? {
        return context.settingsDataStore.data.first()[Keys.LAST_LIBRARY_FOLDER_ID]
    }

    suspend fun setLastLibraryFolderId(folderId: Long?) {
        context.settingsDataStore.edit { prefs ->
            if (folderId == null) {
                prefs.remove(Keys.LAST_LIBRARY_FOLDER_ID)
            } else {
                prefs[Keys.LAST_LIBRARY_FOLDER_ID] = folderId
            }
        }
    }

    suspend fun setAutoUpdateCheck(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_UPDATE_CHECK] = enabled }
    }

    suspend fun recordUpdateCheckedAt(timestampMillis: Long) {
        context.settingsDataStore.edit { it[Keys.UPDATE_LAST_CHECKED_AT] = timestampMillis }
    }

    suspend fun setSkippedUpdateVersion(version: String) {
        context.settingsDataStore.edit { it[Keys.UPDATE_SKIPPED_VERSION] = version.trim() }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun toggleMasterFilter(preset: MasterFilterPreset) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.ENABLED_MASTER_FILTERS].orEmpty()
            val updated = if (preset.name in current) current - preset.name else current + preset.name
            prefs[Keys.ENABLED_MASTER_FILTERS] = updated
        }
    }

    suspend fun setAllMasterFilters(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.ENABLED_MASTER_FILTERS] = if (enabled) {
                MasterFilterPreset.entries.map { it.name }.toSet()
            } else {
                emptySet()
            }
        }
    }

    suspend fun loadTagSeedVersion(): Int {
        return context.settingsDataStore.data.first()[Keys.TAG_SEED_VERSION] ?: 0
    }

    suspend fun setTagSeedVersion(version: Int) {
        context.settingsDataStore.edit { it[Keys.TAG_SEED_VERSION] = version }
    }

    suspend fun updateLocalTranslationSettings(
        transform: (LocalTranslationSettings) -> LocalTranslationSettings,
    ) {
        val current = localTranslationSettings.first()
        val updated = transform(current)
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.TRANSLATION_MODEL_PROFILE] = updated.selectedProfile.name
            prefs[Keys.TRANSLATION_ACCELERATION_MODE] = updated.accelerationMode.name
            prefs[Keys.TRANSLATION_CUSTOM_MODEL_NAME] = updated.customModelDisplayName.trim()
            prefs[Keys.TRANSLATION_CUSTOM_MODEL_FILE] = updated.customModelFileName.trim()
            prefs[Keys.TRANSLATION_AUTO_PREFETCH] = updated.autoPrefetchNextPages
            prefs[Keys.TRANSLATION_CONFIDENCE] = updated.confidenceThreshold.coerceIn(0.15f, 0.70f)
            prefs[Keys.TRANSLATION_THREADS] = updated.threadCount.coerceIn(2, 8)
        }
    }
}
