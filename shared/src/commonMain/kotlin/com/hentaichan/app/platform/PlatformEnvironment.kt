package com.hentaichan.app.platform

import androidx.room.RoomDatabase
import coil3.PlatformContext
import com.hentaichan.app.data.local.AppDatabase
import com.hentaichan.app.domain.model.ReaderOrientationLock
import com.hentaichan.app.domain.translation.DeviceAcceleratorInfo
import java.io.File
import java.io.InputStream

interface PlatformEnvironment {
    val appFilesDir: File
    val appCacheDir: File
    val appVersionName: String
    val appVersionCode: Int
    val updateFeedUrl: String
    val isDesktop: Boolean
    val isMacOs: Boolean
    val isWindows: Boolean
    val supportsDynamicColor: Boolean
    val supportsBiometricLock: Boolean
    val supportsAppDisguise: Boolean
    val supportsHaptics: Boolean
    val supportsVolumeKeyNav: Boolean
    val supportsOrientationLock: Boolean
    val supportsScreenBrightness: Boolean
    val supportsFlagSecure: Boolean
    val coilPlatformContext: PlatformContext

    fun openBundledAsset(name: String): InputStream?
    fun createDatabaseBuilder(): RoomDatabase.Builder<AppDatabase>
    fun dataStoreFile(): File
    fun openExternalUrl(url: String): Boolean
    fun bringToForeground()
    fun copyToClipboard(label: String, text: String)
    fun copyImageToClipboard(pngBytes: ByteArray): Boolean
    fun shareText(title: String, text: String): Boolean
    fun shareImageFile(file: File, title: String): Boolean
    fun savePngToPictures(fileName: String, pngBytes: ByteArray): Result<String>
    fun setAppDisguised(disguised: Boolean)
    fun detectAcceleratorInfo(): DeviceAcceleratorInfo
    fun setSystemBarsVisible(visible: Boolean)
    fun setKeepScreenOn(enabled: Boolean)
    fun setOrientationLock(lock: ReaderOrientationLock)
    fun setScreenBrightness(brightness: Float)
    fun setFlagSecure(enabled: Boolean)
    fun clearImageLoaderCache()
}
