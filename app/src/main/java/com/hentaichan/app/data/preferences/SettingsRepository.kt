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
import com.hentaichan.app.domain.model.AppThemeMode
import com.hentaichan.app.domain.model.DohProvider
import com.hentaichan.app.domain.model.ImageScaleMode
import com.hentaichan.app.domain.model.MasterFilterPreset
import com.hentaichan.app.domain.model.NetworkBypassConfig
import com.hentaichan.app.domain.model.PinLockoutState
import com.hentaichan.app.domain.model.PrivacySettings
import com.hentaichan.app.domain.model.ProxyMode
import com.hentaichan.app.domain.model.ReadMode
import com.hentaichan.app.domain.model.ReaderColorFilter
import com.hentaichan.app.domain.model.ReaderOrientationLock
import com.hentaichan.app.domain.model.ReaderSettings
import com.hentaichan.app.domain.model.SavedExploreQuery
import com.hentaichan.app.domain.model.SavedExploreQueryCodec
import com.hentaichan.app.domain.model.SavedSearchPreset
import com.hentaichan.app.domain.model.ViewerBackground
import com.hentaichan.app.domain.model.WebDavConfig
import com.hentaichan.app.domain.security.PinHasher
import com.hentaichan.app.domain.security.SecretBox
import com.hentaichan.app.domain.translation.CodexAuthCodec
import com.hentaichan.app.domain.translation.CodexGatewaySource
import com.hentaichan.app.domain.translation.CodexOAuthTokens
import com.hentaichan.app.domain.translation.CodexWireApi
import com.hentaichan.app.domain.translation.HardwareAccelerationMode
import com.hentaichan.app.domain.translation.LocalModelProfile
import com.hentaichan.app.domain.translation.LocalTranslationSettings
import com.hentaichan.app.domain.translation.OverlayFontStyle
import com.hentaichan.app.domain.translation.TranslationBackendMode
import com.hentaichan.app.domain.translation.TranslationTone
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
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "hentaichan_settings")

@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val bypassConfigProvider: BypassConfigProvider,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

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
        val INVERT_VOLUME_KEYS = booleanPreferencesKey("invert_volume_keys")
        val INVERT_TAP_ZONES = booleanPreferencesKey("invert_tap_zones")
        val AUTO_CROP_MARGINS = booleanPreferencesKey("auto_crop_margins")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val AUTO_DOUBLE_PAGE_ON_UNFOLD = booleanPreferencesKey("auto_double_page_on_unfold")
        val VIEWER_BACKGROUND = stringPreferencesKey("viewer_background")
        val COLOR_FILTER = stringPreferencesKey("color_filter")
        val CUSTOM_BRIGHTNESS = floatPreferencesKey("custom_brightness")
        val IMAGE_SCALE_MODE = stringPreferencesKey("image_scale_mode")
        val DOUBLE_PAGE_LTR = booleanPreferencesKey("double_page_ltr")
        val DOUBLE_PAGE_SHIFT_OFFSET = booleanPreferencesKey("double_page_shift_offset")
        val AUTO_SCROLL_SPEED = intPreferencesKey("auto_scroll_speed")
        val ORIENTATION_LOCK = stringPreferencesKey("orientation_lock")
        val APP_THEME_MODE = stringPreferencesKey("app_theme_mode")
        val DYNAMIC_COLOR_ENABLED = booleanPreferencesKey("dynamic_color_enabled")
        val DOWNLOAD_WIFI_ONLY = booleanPreferencesKey("download_wifi_only")
        val PER_GALLERY_READ_MODES = stringPreferencesKey("per_gallery_read_modes")

        val FLAG_SECURE = booleanPreferencesKey("flag_secure")
        val FLAG_SECURE_BEFORE_INCOGNITO = booleanPreferencesKey("flag_secure_before_incognito")
        val INCOGNITO_MODE = booleanPreferencesKey("incognito_mode")
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val LOCK_TIMEOUT_SECONDS = intPreferencesKey("lock_timeout_seconds")
        val HIDE_NOTIFICATION_TITLES = booleanPreferencesKey("hide_notification_titles")
        val DISGUISE_APP_ICON = booleanPreferencesKey("disguise_app_icon")
        val LOCK_FAILED_ATTEMPTS = intPreferencesKey("lock_failed_attempts")
        val LOCKOUT_UNTIL_MILLIS = longPreferencesKey("lockout_until_millis")

        val EXPLORE_QUERY_JSON = stringPreferencesKey("explore_query_json")
        val SAVED_SEARCH_PRESETS_JSON = stringPreferencesKey("saved_search_presets_json")
        val LAST_MAIN_TAB = stringPreferencesKey("last_main_tab")
        val LAST_LIBRARY_TAB = stringPreferencesKey("last_library_tab")
        val LAST_LIBRARY_FOLDER_ID = longPreferencesKey("last_library_folder_id")

        val AUTO_UPDATE_CHECK = booleanPreferencesKey("auto_update_check")
        val UPDATE_LAST_CHECKED_AT = longPreferencesKey("update_last_checked_at")
        val UPDATE_SKIPPED_VERSION = stringPreferencesKey("update_skipped_version")

        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val ENABLED_MASTER_FILTERS = stringSetPreferencesKey("enabled_master_filters")
        val TAG_SEED_VERSION = intPreferencesKey("tag_seed_version")

        val TRANSLATION_BACKEND_MODE = stringPreferencesKey("translation_backend_mode")
        val TRANSLATION_MODEL_PROFILE = stringPreferencesKey("translation_model_profile")
        val TRANSLATION_ACCELERATION_MODE = stringPreferencesKey("translation_acceleration_mode")
        val TRANSLATION_CUSTOM_MODEL_NAME = stringPreferencesKey("translation_custom_model_name")
        val TRANSLATION_CUSTOM_MODEL_FILE = stringPreferencesKey("translation_custom_model_file")
        val TRANSLATION_AUTO_PREFETCH = booleanPreferencesKey("translation_auto_prefetch")
        val TRANSLATION_CONFIDENCE = floatPreferencesKey("translation_confidence")
        val TRANSLATION_THREADS = intPreferencesKey("translation_threads")
        val CODEX_GATEWAY_SOURCE = stringPreferencesKey("codex_gateway_source")
        val CODEX_GATEWAY_URL = stringPreferencesKey("codex_gateway_url")
        val CODEX_API_KEY = stringPreferencesKey("codex_api_key")
        val CODEX_MODEL = stringPreferencesKey("codex_model")
        val CODEX_WIRE_API = stringPreferencesKey("codex_wire_api")
        val CODEX_OAUTH_ACCESS_TOKEN = stringPreferencesKey("codex_oauth_access_token")
        val CODEX_OAUTH_REFRESH_TOKEN = stringPreferencesKey("codex_oauth_refresh_token")
        val CODEX_OAUTH_ACCOUNT_ID = stringPreferencesKey("codex_oauth_account_id")
        val CODEX_OAUTH_EMAIL = stringPreferencesKey("codex_oauth_email")
        val CODEX_OAUTH_EXPIRES_AT = longPreferencesKey("codex_oauth_expires_at")
        val CODEX_CLIENT_VERSION = stringPreferencesKey("codex_client_version")
        val CODEX_CLIENT_VERSION_CHECKED_AT = longPreferencesKey("codex_client_version_checked_at")
        val OPENROUTER_API_KEY = stringPreferencesKey("openrouter_api_key")
        val OPENROUTER_MODEL = stringPreferencesKey("openrouter_model")
        val TRANSLATION_TONE = stringPreferencesKey("translation_tone")
        val TRANSLATION_CUSTOM_PROMPT = stringPreferencesKey("translation_custom_prompt")
        val TRANSLATION_AUTO_NON_KOREAN = booleanPreferencesKey("translation_auto_non_korean")
        val OVERLAY_FONT_STYLE = stringPreferencesKey("overlay_font_style")
        val OVERLAY_FONT_SCALE = floatPreferencesKey("overlay_font_scale")
        val OVERLAY_STROKE_WIDTH = floatPreferencesKey("overlay_stroke_width")
        val OVERLAY_OPACITY = floatPreferencesKey("overlay_opacity")
        val OVERLAY_ELLIPTICAL_MASK = booleanPreferencesKey("overlay_elliptical_mask")

        val WEBDAV_URL = stringPreferencesKey("webdav_url")
        val WEBDAV_USERNAME = stringPreferencesKey("webdav_username")
        val WEBDAV_PASSWORD = stringPreferencesKey("webdav_password")
        val WEBDAV_REMOTE_FILE = stringPreferencesKey("webdav_remote_file")
        val WEBDAV_AUTO_SYNC = booleanPreferencesKey("webdav_auto_sync")
        val WEBDAV_LAST_SYNCED_AT = longPreferencesKey("webdav_last_synced_at")
    }

    private val persistenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val privacyWriteMutex = Mutex()
    private val pendingPrivacyWrites = AtomicInteger(0)
    @Volatile
    private var flagSecureBeforeIncognito: Boolean? = null

    private val _privacySettings = MutableStateFlow(PrivacySettings())
    val privacySettings: StateFlow<PrivacySettings> = _privacySettings.asStateFlow()

    private val _isPrivacyHydrated = MutableStateFlow(false)
    val isPrivacyHydrated: StateFlow<Boolean> = _isPrivacyHydrated.asStateFlow()

    init {
        persistenceScope.launch {
            context.settingsDataStore.data.collect { prefs ->
                if (pendingPrivacyWrites.get() == 0) {
                    _privacySettings.value = prefs.toPrivacySettings()
                    flagSecureBeforeIncognito = prefs[Keys.FLAG_SECURE_BEFORE_INCOGNITO]
                }
                _isPrivacyHydrated.value = true
            }
        }
    }

    val bypassConfig: Flow<NetworkBypassConfig> = context.settingsDataStore.data.map { prefs ->
        prefs.toBypassConfig()
    }

    val readerSettings: Flow<ReaderSettings> = context.settingsDataStore.data.map { prefs ->
        prefs.toReaderSettings()
    }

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
        rawNames.mapNotNull { name ->
            MasterFilterPreset.entries.firstOrNull { it.name == name }
        }.toSet()
    }

    val localTranslationSettings: Flow<LocalTranslationSettings> = context.settingsDataStore.data.map { prefs ->
        prefs.toLocalTranslationSettings()
    }

    val webDavConfig: Flow<WebDavConfig> = context.settingsDataStore.data.map { prefs ->
        prefs.toWebDavConfig()
    }

    val savedSearchPresets: Flow<List<SavedSearchPreset>> = context.settingsDataStore.data.map { prefs ->
        decodeSearchPresets(prefs[Keys.SAVED_SEARCH_PRESETS_JSON])
    }

    suspend fun syncBypassConfigOnStartup() {
        val current = bypassConfig.first()
        bypassConfigProvider.update(current)
    }

    suspend fun updateBypassConfig(transform: (NetworkBypassConfig) -> NetworkBypassConfig) {
        var latest = NetworkBypassConfig()
        context.settingsDataStore.edit { prefs ->
            val updated = transform(prefs.toBypassConfig())
            latest = updated
            prefs[Keys.DOH_PROVIDER] = updated.dohProvider.name
            prefs[Keys.SNI_FRAGMENT_ENABLED] = updated.sniFragmentationEnabled
            prefs[Keys.SNI_FRAGMENT_SIZE] = updated.sniFragmentSizeBytes.coerceIn(5, 256)
            prefs[Keys.SNI_FRAGMENT_DELAY] = updated.sniFragmentDelayMillis.coerceIn(0L, 100L)
            prefs[Keys.PROXY_MODE] = updated.proxyMode.name
            prefs[Keys.PROXY_HOST] = updated.proxyHost.trim()
            prefs[Keys.PROXY_PORT] = updated.proxyPort.coerceIn(0, 65535)
            prefs[Keys.MAX_CONCURRENT_IMAGES] = updated.maxConcurrentImageDownloads.coerceIn(2, 16)
        }
        bypassConfigProvider.update(latest)
    }

    suspend fun updateReaderSettings(transform: (ReaderSettings) -> ReaderSettings) {
        context.settingsDataStore.edit { prefs ->
            val updated = transform(prefs.toReaderSettings())
            prefs[Keys.READ_MODE] = updated.defaultReadMode.name
            prefs[Keys.VOLUME_KEY_NAV] = updated.volumeKeyNavigation
            prefs[Keys.INVERT_VOLUME_KEYS] = updated.invertVolumeKeys
            prefs[Keys.INVERT_TAP_ZONES] = updated.invertTapZones
            prefs[Keys.AUTO_CROP_MARGINS] = updated.autoCropMargins
            prefs[Keys.KEEP_SCREEN_ON] = updated.keepScreenOn
            prefs[Keys.AUTO_DOUBLE_PAGE_ON_UNFOLD] = updated.autoDoublePageOnUnfold
            prefs[Keys.VIEWER_BACKGROUND] = updated.viewerBackground.name
            prefs[Keys.COLOR_FILTER] = updated.colorFilter.name
            prefs[Keys.CUSTOM_BRIGHTNESS] = if (updated.customBrightness < 0f) -1f else updated.customBrightness.coerceIn(0.05f, 1f)
            prefs[Keys.IMAGE_SCALE_MODE] = updated.imageScaleMode.name
            prefs[Keys.DOUBLE_PAGE_LTR] = updated.doublePageLtr
            prefs[Keys.DOUBLE_PAGE_SHIFT_OFFSET] = updated.doublePageShiftOffset
            prefs[Keys.AUTO_SCROLL_SPEED] = updated.autoScrollSpeed.coerceIn(30, 400)
            prefs[Keys.ORIENTATION_LOCK] = updated.orientationLock.name
            prefs[Keys.APP_THEME_MODE] = updated.appThemeMode.name
            prefs[Keys.DYNAMIC_COLOR_ENABLED] = updated.dynamicColorEnabled
            prefs[Keys.DOWNLOAD_WIFI_ONLY] = updated.downloadWifiOnly
        }
    }

    suspend fun getPerGalleryReadMode(galleryId: Long): ReadMode? {
        val raw = context.settingsDataStore.data.first()[Keys.PER_GALLERY_READ_MODES] ?: return null
        val map = runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrNull() ?: return null
        val name = map[galleryId.toString()] ?: return null
        return ReadMode.entries.firstOrNull { it.name == name }
    }

    suspend fun setPerGalleryReadMode(galleryId: Long, mode: ReadMode) {
        if (isIncognitoEnabled()) return
        context.settingsDataStore.edit { prefs ->
            val existing = prefs[Keys.PER_GALLERY_READ_MODES]?.let {
                runCatching { json.decodeFromString<LinkedHashMap<String, String>>(it) }.getOrNull()
            } ?: LinkedHashMap()
            existing[galleryId.toString()] = mode.name
            while (existing.size > 300) {
                val oldestKey = existing.keys.firstOrNull() ?: break
                existing.remove(oldestKey)
            }
            prefs[Keys.PER_GALLERY_READ_MODES] = json.encodeToString<Map<String, String>>(existing)
        }
    }

    fun setFlagSecure(enabled: Boolean) {
        flagSecureBeforeIncognito = null
        _privacySettings.update { it.copy(flagSecureEnabled = enabled) }
        persistPrivacyAsync {
            it[Keys.FLAG_SECURE] = enabled
            it.remove(Keys.FLAG_SECURE_BEFORE_INCOGNITO)
        }
    }

    fun setIncognitoMode(enabled: Boolean) {
        _privacySettings.update { it.copy(incognitoMode = enabled) }
        persistPrivacyAsync { it[Keys.INCOGNITO_MODE] = enabled }
    }

    fun toggleQuickPrivacyMode(): Boolean {
        val current = _privacySettings.value
        val nextIncognito = !current.incognitoMode
        val nextFlagSecure: Boolean
        val savedPrevFlag: Boolean?
        if (nextIncognito) {
            savedPrevFlag = current.flagSecureEnabled
            flagSecureBeforeIncognito = savedPrevFlag
            nextFlagSecure = true
        } else {
            nextFlagSecure = flagSecureBeforeIncognito ?: current.flagSecureEnabled
            savedPrevFlag = null
            flagSecureBeforeIncognito = null
        }
        _privacySettings.update {
            it.copy(
                incognitoMode = nextIncognito,
                flagSecureEnabled = nextFlagSecure,
            )
        }
        persistPrivacyAsync { prefs ->
            prefs[Keys.INCOGNITO_MODE] = nextIncognito
            prefs[Keys.FLAG_SECURE] = nextFlagSecure
            if (savedPrevFlag != null) {
                prefs[Keys.FLAG_SECURE_BEFORE_INCOGNITO] = savedPrevFlag
            } else {
                prefs.remove(Keys.FLAG_SECURE_BEFORE_INCOGNITO)
            }
        }
        return nextIncognito
    }

    fun setBiometricLock(enabled: Boolean) {
        _privacySettings.update { it.copy(biometricLockEnabled = enabled) }
        persistPrivacyAsync { it[Keys.BIOMETRIC_LOCK] = enabled }
    }

    fun setLockTimeoutSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(0, 3600)
        _privacySettings.update { it.copy(lockTimeoutSeconds = clamped) }
        persistPrivacyAsync { it[Keys.LOCK_TIMEOUT_SECONDS] = clamped }
    }

    fun setHideNotificationTitles(hidden: Boolean) {
        _privacySettings.update { it.copy(hideNotificationTitles = hidden) }
        persistPrivacyAsync { it[Keys.HIDE_NOTIFICATION_TITLES] = hidden }
    }

    fun setDisguiseAppIcon(disguised: Boolean) {
        _privacySettings.update { it.copy(disguiseAppIcon = disguised) }
        persistPrivacyAsync { it[Keys.DISGUISE_APP_ICON] = disguised }
    }

    suspend fun loadPinLockoutState(): PinLockoutState {
        val prefs = context.settingsDataStore.data.first()
        return PinLockoutState(
            failedAttempts = prefs[Keys.LOCK_FAILED_ATTEMPTS] ?: 0,
            lockedUntilMillis = prefs[Keys.LOCKOUT_UNTIL_MILLIS] ?: 0L,
        )
    }

    suspend fun savePinLockoutState(state: PinLockoutState) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.LOCK_FAILED_ATTEMPTS] = state.failedAttempts.coerceAtLeast(0)
            prefs[Keys.LOCKOUT_UNTIL_MILLIS] = state.lockedUntilMillis.coerceAtLeast(0L)
        }
    }

    suspend fun setPin(pin: String) {
        val hashed = PinHasher.hashPin(pin)
        pendingPrivacyWrites.incrementAndGet()
        _privacySettings.update { it.copy(hasPinConfigured = true) }
        var decremented = false
        try {
            privacyWriteMutex.withLock {
                val committed = context.settingsDataStore.edit {
                    it[Keys.PIN_HASH] = hashed.hashBase64
                    it[Keys.PIN_SALT] = hashed.saltBase64
                    it[Keys.LOCK_FAILED_ATTEMPTS] = 0
                    it[Keys.LOCKOUT_UNTIL_MILLIS] = 0L
                }
                decremented = true
                if (pendingPrivacyWrites.decrementAndGet() == 0) {
                    _privacySettings.value = committed.toPrivacySettings()
                }
                _isPrivacyHydrated.value = true
            }
        } finally {
            if (!decremented) pendingPrivacyWrites.decrementAndGet()
        }
    }

    suspend fun clearPin() {
        pendingPrivacyWrites.incrementAndGet()
        _privacySettings.update { it.copy(hasPinConfigured = false, biometricLockEnabled = false) }
        var decremented = false
        try {
            privacyWriteMutex.withLock {
                val committed = context.settingsDataStore.edit {
                    it.remove(Keys.PIN_HASH)
                    it.remove(Keys.PIN_SALT)
                    it[Keys.BIOMETRIC_LOCK] = false
                    it[Keys.LOCK_FAILED_ATTEMPTS] = 0
                    it[Keys.LOCKOUT_UNTIL_MILLIS] = 0L
                }
                decremented = true
                if (pendingPrivacyWrites.decrementAndGet() == 0) {
                    _privacySettings.value = committed.toPrivacySettings()
                }
                _isPrivacyHydrated.value = true
            }
        } finally {
            if (!decremented) pendingPrivacyWrites.decrementAndGet()
        }
    }

    suspend fun verifyPin(pin: String): Boolean {
        val prefs = context.settingsDataStore.data.first()
        val hash = prefs[Keys.PIN_HASH] ?: return false
        val salt = prefs[Keys.PIN_SALT] ?: return false
        return PinHasher.verifyPin(pin, hash, salt)
    }

    suspend fun isIncognitoEnabled(): Boolean {
        if (_isPrivacyHydrated.value || pendingPrivacyWrites.get() > 0) {
            return _privacySettings.value.incognitoMode
        }
        return context.settingsDataStore.data.first()[Keys.INCOGNITO_MODE] ?: false
    }

    private fun persistPrivacyAsync(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        pendingPrivacyWrites.incrementAndGet()
        persistenceScope.launch {
            var decremented = false
            try {
                privacyWriteMutex.withLock {
                    val committed = context.settingsDataStore.edit(block)
                    decremented = true
                    if (pendingPrivacyWrites.decrementAndGet() == 0) {
                        _privacySettings.value = committed.toPrivacySettings()
                    }
                    _isPrivacyHydrated.value = true
                }
            } finally {
                if (!decremented) pendingPrivacyWrites.decrementAndGet()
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

    suspend fun saveSearchPreset(name: String, query: SavedExploreQuery): SavedSearchPreset {
        val cleanName = name.trim().take(40).ifBlank { "저장된 검색" }
        val preset = SavedSearchPreset(
            id = System.currentTimeMillis().toString(),
            name = cleanName,
            query = query,
        )
        context.settingsDataStore.edit { prefs ->
            val current = decodeSearchPresets(prefs[Keys.SAVED_SEARCH_PRESETS_JSON])
            val updated = (listOf(preset) + current.filterNot { it.name.equals(cleanName, ignoreCase = true) }).take(30)
            prefs[Keys.SAVED_SEARCH_PRESETS_JSON] = json.encodeToString(updated)
        }
        return preset
    }

    suspend fun deleteSearchPreset(id: String) {
        context.settingsDataStore.edit { prefs ->
            val current = decodeSearchPresets(prefs[Keys.SAVED_SEARCH_PRESETS_JSON])
            val updated = current.filterNot { it.id == id }
            prefs[Keys.SAVED_SEARCH_PRESETS_JSON] = json.encodeToString(updated)
        }
    }

    suspend fun replaceSearchPresets(presets: List<SavedSearchPreset>) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SAVED_SEARCH_PRESETS_JSON] = json.encodeToString(presets.take(30))
        }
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

    suspend fun setEnabledMasterFilters(presets: Set<MasterFilterPreset>) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.ENABLED_MASTER_FILTERS] = presets.map { it.name }.toSet()
        }
    }

    suspend fun loadTagSeedVersion(): Int {
        return context.settingsDataStore.data.first()[Keys.TAG_SEED_VERSION] ?: 0
    }

    suspend fun setTagSeedVersion(version: Int) {
        context.settingsDataStore.edit { it[Keys.TAG_SEED_VERSION] = version }
    }

    val codexOAuthTokens: Flow<CodexOAuthTokens> = context.settingsDataStore.data.map { prefs ->
        prefs.toCodexOAuthTokens()
    }

    suspend fun loadCodexOAuthTokens(): CodexOAuthTokens {
        return context.settingsDataStore.data.first().toCodexOAuthTokens()
    }

    suspend fun saveCodexOAuthTokens(tokens: CodexOAuthTokens) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.CODEX_OAUTH_ACCESS_TOKEN] = SecretBox.encrypt(tokens.accessToken.trim())
            prefs[Keys.CODEX_OAUTH_REFRESH_TOKEN] = SecretBox.encrypt(tokens.refreshToken.trim())
            prefs[Keys.CODEX_OAUTH_ACCOUNT_ID] = tokens.accountId.trim()
            prefs[Keys.CODEX_OAUTH_EMAIL] = tokens.email.trim()
            prefs[Keys.CODEX_OAUTH_EXPIRES_AT] = tokens.expiresAtMillis
        }
    }

    suspend fun clearCodexOAuthTokens() {
        context.settingsDataStore.edit { prefs ->
            prefs.remove(Keys.CODEX_OAUTH_ACCESS_TOKEN)
            prefs.remove(Keys.CODEX_OAUTH_REFRESH_TOKEN)
            prefs.remove(Keys.CODEX_OAUTH_ACCOUNT_ID)
            prefs.remove(Keys.CODEX_OAUTH_EMAIL)
            prefs.remove(Keys.CODEX_OAUTH_EXPIRES_AT)
        }
    }

    suspend fun loadCodexClientVersionCache(): Pair<String, Long> {
        val prefs = context.settingsDataStore.data.first()
        val version = CodexAuthCodec.maxSemver(
            prefs[Keys.CODEX_CLIENT_VERSION],
            CodexAuthCodec.DEFAULT_CLIENT_VERSION,
        )
        val checkedAt = prefs[Keys.CODEX_CLIENT_VERSION_CHECKED_AT] ?: 0L
        return version to checkedAt
    }

    suspend fun saveCodexClientVersion(version: String, checkedAtMillis: Long) {
        val normalized = CodexAuthCodec.normalizeClientVersion(version) ?: return
        context.settingsDataStore.edit { prefs ->
            val best = CodexAuthCodec.maxSemver(
                prefs[Keys.CODEX_CLIENT_VERSION],
                CodexAuthCodec.maxSemver(normalized, CodexAuthCodec.DEFAULT_CLIENT_VERSION),
            )
            prefs[Keys.CODEX_CLIENT_VERSION] = best
            if (checkedAtMillis > 0L) {
                prefs[Keys.CODEX_CLIENT_VERSION_CHECKED_AT] = checkedAtMillis
            }
        }
    }

    suspend fun updateWebDavConfig(transform: (WebDavConfig) -> WebDavConfig) {
        context.settingsDataStore.edit { prefs ->
            val updated = transform(prefs.toWebDavConfig())
            prefs[Keys.WEBDAV_URL] = updated.serverUrl.trim()
            prefs[Keys.WEBDAV_USERNAME] = updated.username.trim()
            prefs[Keys.WEBDAV_PASSWORD] = SecretBox.encrypt(updated.password.trim())
            prefs[Keys.WEBDAV_REMOTE_FILE] = updated.remoteFileName.trim().ifBlank { "hentaichan-sync.json" }
            prefs[Keys.WEBDAV_AUTO_SYNC] = updated.autoSyncOnStart
            prefs[Keys.WEBDAV_LAST_SYNCED_AT] = updated.lastSyncedAtMillis
        }
    }

    suspend fun updateLocalTranslationSettings(
        transform: (LocalTranslationSettings) -> LocalTranslationSettings,
    ) {
        context.settingsDataStore.edit { prefs ->
            val updated = transform(prefs.toLocalTranslationSettings())
            prefs[Keys.TRANSLATION_BACKEND_MODE] = updated.backendMode.name
            prefs[Keys.TRANSLATION_MODEL_PROFILE] = updated.selectedProfile.name
            prefs[Keys.TRANSLATION_ACCELERATION_MODE] = updated.accelerationMode.name
            prefs[Keys.TRANSLATION_CUSTOM_MODEL_NAME] = updated.customModelDisplayName.trim()
            prefs[Keys.TRANSLATION_CUSTOM_MODEL_FILE] = updated.customModelFileName.trim()
            prefs[Keys.TRANSLATION_AUTO_PREFETCH] = updated.autoPrefetchNextPages
            prefs[Keys.TRANSLATION_CONFIDENCE] = updated.confidenceThreshold.coerceIn(0.15f, 0.70f)
            prefs[Keys.TRANSLATION_THREADS] = updated.threadCount.coerceIn(2, 8)
            prefs[Keys.CODEX_GATEWAY_SOURCE] = updated.codexGatewaySource.name
            prefs[Keys.CODEX_GATEWAY_URL] = updated.codexGatewayUrl.trim()
            prefs[Keys.CODEX_API_KEY] = SecretBox.encrypt(updated.codexApiKey.trim())
            prefs[Keys.CODEX_MODEL] = updated.codexModel.trim().ifBlank { LocalTranslationSettings.DEFAULT_CODEX_MODEL }
            prefs[Keys.CODEX_WIRE_API] = updated.codexWireApi.name
            prefs[Keys.OPENROUTER_API_KEY] = SecretBox.encrypt(updated.openRouterApiKey.trim())
            prefs[Keys.OPENROUTER_MODEL] = updated.openRouterModel.trim()
                .ifBlank { LocalTranslationSettings.DEFAULT_OPENROUTER_MODEL }
            prefs[Keys.TRANSLATION_TONE] = updated.translationTone.name
            prefs[Keys.TRANSLATION_CUSTOM_PROMPT] = updated.customPromptSuffix.trim().take(400)
            prefs[Keys.TRANSLATION_AUTO_NON_KOREAN] = updated.autoTranslateNonKorean
            prefs[Keys.OVERLAY_FONT_STYLE] = updated.overlayFontStyle.name
            prefs[Keys.OVERLAY_FONT_SCALE] = updated.overlayFontScale.coerceIn(0.75f, 1.45f)
            prefs[Keys.OVERLAY_STROKE_WIDTH] = updated.overlayStrokeWidth.coerceIn(0f, 3f)
            prefs[Keys.OVERLAY_OPACITY] = updated.overlayOpacity.coerceIn(0.65f, 1f)
            prefs[Keys.OVERLAY_ELLIPTICAL_MASK] = updated.overlayEllipticalMask
        }
    }

    private fun decodeSearchPresets(raw: String?): List<SavedSearchPreset> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<SavedSearchPreset>>(raw) }.getOrDefault(emptyList())
    }

    private fun Preferences.toBypassConfig(): NetworkBypassConfig = NetworkBypassConfig(
        dohProvider = this[Keys.DOH_PROVIDER]?.let { name ->
            DohProvider.entries.firstOrNull { it.name == name }
        } ?: DohProvider.CLOUDFLARE,
        sniFragmentationEnabled = this[Keys.SNI_FRAGMENT_ENABLED] ?: true,
        sniFragmentSizeBytes = this[Keys.SNI_FRAGMENT_SIZE]
            ?: NetworkBypassConfig.DEFAULT_FRAGMENT_SIZE_BYTES,
        sniFragmentDelayMillis = this[Keys.SNI_FRAGMENT_DELAY]
            ?: NetworkBypassConfig.DEFAULT_FRAGMENT_DELAY_MILLIS,
        proxyMode = this[Keys.PROXY_MODE]?.let { name ->
            ProxyMode.entries.firstOrNull { it.name == name }
        } ?: ProxyMode.NONE,
        proxyHost = this[Keys.PROXY_HOST].orEmpty(),
        proxyPort = this[Keys.PROXY_PORT] ?: 0,
        maxConcurrentImageDownloads = this[Keys.MAX_CONCURRENT_IMAGES]
            ?: NetworkBypassConfig.DEFAULT_MAX_CONCURRENT_IMAGES,
    )

    private fun Preferences.toReaderSettings(): ReaderSettings = ReaderSettings(
        defaultReadMode = this[Keys.READ_MODE]?.let { name ->
            ReadMode.entries.firstOrNull { it.name == name }
        } ?: ReadMode.RTL,
        volumeKeyNavigation = this[Keys.VOLUME_KEY_NAV] ?: true,
        invertVolumeKeys = this[Keys.INVERT_VOLUME_KEYS] ?: false,
        invertTapZones = this[Keys.INVERT_TAP_ZONES] ?: false,
        autoCropMargins = this[Keys.AUTO_CROP_MARGINS] ?: false,
        keepScreenOn = this[Keys.KEEP_SCREEN_ON] ?: true,
        autoDoublePageOnUnfold = this[Keys.AUTO_DOUBLE_PAGE_ON_UNFOLD] ?: true,
        viewerBackground = this[Keys.VIEWER_BACKGROUND]?.let { name ->
            ViewerBackground.entries.firstOrNull { it.name == name }
        } ?: ViewerBackground.BLACK,
        colorFilter = this[Keys.COLOR_FILTER]?.let { name ->
            ReaderColorFilter.entries.firstOrNull { it.name == name }
        } ?: ReaderColorFilter.NONE,
        customBrightness = this[Keys.CUSTOM_BRIGHTNESS] ?: -1f,
        imageScaleMode = this[Keys.IMAGE_SCALE_MODE]?.let { name ->
            ImageScaleMode.entries.firstOrNull { it.name == name }
        } ?: ImageScaleMode.FIT_SCREEN,
        doublePageLtr = this[Keys.DOUBLE_PAGE_LTR] ?: false,
        doublePageShiftOffset = this[Keys.DOUBLE_PAGE_SHIFT_OFFSET] ?: false,
        autoScrollSpeed = (this[Keys.AUTO_SCROLL_SPEED] ?: 120).coerceIn(30, 400),
        orientationLock = this[Keys.ORIENTATION_LOCK]?.let { name ->
            ReaderOrientationLock.entries.firstOrNull { it.name == name }
        } ?: ReaderOrientationLock.AUTO,
        appThemeMode = this[Keys.APP_THEME_MODE]?.let { name ->
            AppThemeMode.entries.firstOrNull { it.name == name }
        } ?: AppThemeMode.SYSTEM,
        dynamicColorEnabled = this[Keys.DYNAMIC_COLOR_ENABLED] ?: true,
        downloadWifiOnly = this[Keys.DOWNLOAD_WIFI_ONLY] ?: false,
    )

    private fun Preferences.toPrivacySettings(): PrivacySettings = PrivacySettings(
        flagSecureEnabled = this[Keys.FLAG_SECURE] ?: true,
        incognitoMode = this[Keys.INCOGNITO_MODE] ?: false,
        biometricLockEnabled = this[Keys.BIOMETRIC_LOCK] ?: false,
        hasPinConfigured = !this[Keys.PIN_HASH].isNullOrBlank() && !this[Keys.PIN_SALT].isNullOrBlank(),
        lockTimeoutSeconds = (this[Keys.LOCK_TIMEOUT_SECONDS] ?: 0).coerceIn(0, 3600),
        hideNotificationTitles = this[Keys.HIDE_NOTIFICATION_TITLES] ?: false,
        disguiseAppIcon = this[Keys.DISGUISE_APP_ICON] ?: false,
    )

    private fun Preferences.toLocalTranslationSettings(): LocalTranslationSettings {
        val backendMode = this[Keys.TRANSLATION_BACKEND_MODE]?.let { name ->
            TranslationBackendMode.entries.firstOrNull { it.name == name }
        } ?: TranslationBackendMode.LOCAL_ON_DEVICE
        val rawProfile = this[Keys.TRANSLATION_MODEL_PROFILE]
        val profile = when (rawProfile) {
            "QWEN3_1_7B", "QWEN3_4B" -> LocalModelProfile.QWEN3_1_7B_BALANCED
            "CUSTOM_GGUF" -> LocalModelProfile.CUSTOM_LOCAL
            else -> rawProfile?.let { name ->
                LocalModelProfile.entries.firstOrNull { it.name == name }
            } ?: LocalModelProfile.QWEN3_0_6B_FAST
        }
        val accelMode = this[Keys.TRANSLATION_ACCELERATION_MODE]?.let { name ->
            HardwareAccelerationMode.entries.firstOrNull { it.name == name }
        } ?: HardwareAccelerationMode.AUTO
        val gatewaySource = this[Keys.CODEX_GATEWAY_SOURCE]?.let { name ->
            CodexGatewaySource.entries.firstOrNull { it.name == name }
        } ?: CodexGatewaySource.EMBEDDED
        val wireApi = this[Keys.CODEX_WIRE_API]?.let { name ->
            CodexWireApi.entries.firstOrNull { it.name == name }
        } ?: CodexWireApi.RESPONSES
        val tone = this[Keys.TRANSLATION_TONE]?.let { name ->
            TranslationTone.entries.firstOrNull { it.name == name }
        } ?: TranslationTone.NATURAL
        val fontStyle = this[Keys.OVERLAY_FONT_STYLE]?.let { name ->
            OverlayFontStyle.entries.firstOrNull { it.name == name }
        } ?: OverlayFontStyle.DEFAULT_SANS
        val oauthTokens = this.toCodexOAuthTokens()

        return LocalTranslationSettings(
            backendMode = backendMode,
            selectedProfile = profile,
            accelerationMode = accelMode,
            customModelDisplayName = this[Keys.TRANSLATION_CUSTOM_MODEL_NAME].orEmpty(),
            customModelFileName = this[Keys.TRANSLATION_CUSTOM_MODEL_FILE].orEmpty(),
            autoPrefetchNextPages = this[Keys.TRANSLATION_AUTO_PREFETCH] ?: true,
            confidenceThreshold = (this[Keys.TRANSLATION_CONFIDENCE] ?: 0.28f).coerceIn(0.15f, 0.70f),
            threadCount = (this[Keys.TRANSLATION_THREADS] ?: 4).coerceIn(2, 8),
            codexGatewaySource = gatewaySource,
            codexGatewayUrl = this[Keys.CODEX_GATEWAY_URL].orEmpty(),
            codexApiKey = SecretBox.decrypt(this[Keys.CODEX_API_KEY].orEmpty()),
            codexModel = this[Keys.CODEX_MODEL]?.takeIf { it.isNotBlank() }
                ?: LocalTranslationSettings.DEFAULT_CODEX_MODEL,
            codexWireApi = wireApi,
            codexOAuthSignedIn = oauthTokens.isSignedIn,
            codexOAuthEmail = oauthTokens.email,
            openRouterApiKey = SecretBox.decrypt(this[Keys.OPENROUTER_API_KEY].orEmpty()),
            openRouterModel = this[Keys.OPENROUTER_MODEL]?.takeIf { it.isNotBlank() }
                ?: LocalTranslationSettings.DEFAULT_OPENROUTER_MODEL,
            translationTone = tone,
            customPromptSuffix = this[Keys.TRANSLATION_CUSTOM_PROMPT].orEmpty(),
            autoTranslateNonKorean = this[Keys.TRANSLATION_AUTO_NON_KOREAN] ?: false,
            overlayFontStyle = fontStyle,
            overlayFontScale = (this[Keys.OVERLAY_FONT_SCALE] ?: 1.0f).coerceIn(0.75f, 1.45f),
            overlayStrokeWidth = (this[Keys.OVERLAY_STROKE_WIDTH] ?: 0f).coerceIn(0f, 3f),
            overlayOpacity = (this[Keys.OVERLAY_OPACITY] ?: 0.96f).coerceIn(0.65f, 1f),
            overlayEllipticalMask = this[Keys.OVERLAY_ELLIPTICAL_MASK] ?: true,
        )
    }

    private fun Preferences.toCodexOAuthTokens(): CodexOAuthTokens = CodexOAuthTokens(
        accessToken = SecretBox.decrypt(this[Keys.CODEX_OAUTH_ACCESS_TOKEN].orEmpty()),
        refreshToken = SecretBox.decrypt(this[Keys.CODEX_OAUTH_REFRESH_TOKEN].orEmpty()),
        accountId = this[Keys.CODEX_OAUTH_ACCOUNT_ID].orEmpty(),
        email = this[Keys.CODEX_OAUTH_EMAIL].orEmpty(),
        expiresAtMillis = this[Keys.CODEX_OAUTH_EXPIRES_AT] ?: 0L,
    )

    private fun Preferences.toWebDavConfig(): WebDavConfig = WebDavConfig(
        serverUrl = this[Keys.WEBDAV_URL].orEmpty(),
        username = this[Keys.WEBDAV_USERNAME].orEmpty(),
        password = SecretBox.decrypt(this[Keys.WEBDAV_PASSWORD].orEmpty()),
        remoteFileName = this[Keys.WEBDAV_REMOTE_FILE]?.takeIf { it.isNotBlank() } ?: "hentaichan-sync.json",
        autoSyncOnStart = this[Keys.WEBDAV_AUTO_SYNC] ?: false,
        lastSyncedAtMillis = this[Keys.WEBDAV_LAST_SYNCED_AT] ?: 0L,
    )
}
