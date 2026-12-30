package com.hentaichan.app.platform

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.WindowManager
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.room.Room
import androidx.room.RoomDatabase
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.hentaichan.app.data.local.AppDatabase
import com.hentaichan.app.domain.model.ReaderOrientationLock
import com.hentaichan.app.domain.security.AppDisguiseManager
import com.hentaichan.app.domain.translation.DeviceAcceleratorDetector
import com.hentaichan.app.domain.translation.DeviceAcceleratorInfo
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.lang.ref.WeakReference

class AndroidPlatformEnvironment(
    val appContext: Context,
    override val appVersionName: String,
    override val appVersionCode: Int,
    override val updateFeedUrl: String,
    private val mainActivityClass: Class<out Activity>,
) : PlatformEnvironment {

    @Volatile
    private var currentActivityRef: WeakReference<Activity>? = null

    fun attachActivity(activity: Activity) {
        currentActivityRef = WeakReference(activity)
    }

    fun detachActivity(activity: Activity) {
        if (currentActivityRef?.get() === activity) {
            currentActivityRef = null
        }
    }

    fun currentActivity(): Activity? = currentActivityRef?.get()

    override val appFilesDir: File get() = appContext.filesDir
    override val appCacheDir: File get() = appContext.cacheDir
    override val isDesktop: Boolean = false
    override val isMacOs: Boolean = false
    override val isWindows: Boolean = false
    override val supportsDynamicColor: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    override val supportsBiometricLock: Boolean = true
    override val supportsAppDisguise: Boolean = true
    override val supportsHaptics: Boolean = true
    override val supportsVolumeKeyNav: Boolean = true
    override val supportsOrientationLock: Boolean = true
    override val supportsScreenBrightness: Boolean = true
    override val supportsFlagSecure: Boolean = true
    override val coilPlatformContext: PlatformContext get() = appContext

    override fun openBundledAsset(name: String): InputStream? {
        return runCatching { appContext.assets.open(name) }.getOrNull()
    }

    override fun createDatabaseBuilder(): RoomDatabase.Builder<AppDatabase> {
        return Room.databaseBuilder(appContext, AppDatabase::class.java, "hentaichan.db")
    }

    override fun dataStoreFile(): File {
        val dir = File(appContext.filesDir, "datastore").apply { if (!exists()) mkdirs() }
        return File(dir, "hentaichan_settings.preferences_pb")
    }

    override fun openExternalUrl(url: String): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(intent)
        true
    }.getOrDefault(false)

    override fun bringToForeground() {
        runCatching {
            val intent = Intent(appContext, mainActivityClass).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP,
                )
            }
            appContext.startActivity(intent)
        }
    }

    override fun copyToClipboard(label: String, text: String) {
        val clipboard = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    override fun copyImageToClipboard(pngBytes: ByteArray): Boolean = false

    override fun shareText(title: String, text: String): Boolean = runCatching {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(sendIntent, "작품 공유").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        (currentActivity() ?: appContext).startActivity(chooser)
        true
    }.getOrDefault(false)

    override fun shareImageFile(file: File, title: String): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        (currentActivity() ?: appContext).startActivity(chooser)
        true
    }.getOrDefault(false)

    override fun savePngToPictures(fileName: String, pngBytes: ByteArray): Result<String> = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/HentaiChan")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = appContext.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("갤러리 저장 경로를 생성하지 못했습니다.")
            resolver.openOutputStream(uri)?.use { it.write(pngBytes) }
                ?: error("저장 스트림을 열지 못했습니다.")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } else {
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "HentaiChan",
            ).apply { if (!exists()) mkdirs() }
            FileOutputStream(File(dir, fileName)).use { it.write(pngBytes) }
        }
        fileName
    }

    override fun setAppDisguised(disguised: Boolean) {
        AppDisguiseManager.setDisguised(appContext, disguised)
    }

    override fun detectAcceleratorInfo(): DeviceAcceleratorInfo {
        return DeviceAcceleratorDetector.detect(
            socModel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL else "",
            hardware = Build.HARDWARE,
            deviceModel = Build.MODEL,
        )
    }

    override fun setSystemBarsVisible(visible: Boolean) {
        val activity = currentActivity() ?: return
        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (visible) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun setKeepScreenOn(enabled: Boolean) {
        val activity = currentActivity() ?: return
        activity.window.decorView.keepScreenOn = enabled
    }

    override fun setOrientationLock(lock: ReaderOrientationLock) {
        val activity = currentActivity() ?: return
        activity.requestedOrientation = when (lock) {
            ReaderOrientationLock.AUTO -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            ReaderOrientationLock.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            ReaderOrientationLock.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    override fun setScreenBrightness(brightness: Float) {
        val activity = currentActivity() ?: return
        val lp = activity.window.attributes
        lp.screenBrightness = if (brightness < 0f) -1f else brightness.coerceIn(0.05f, 1f)
        activity.window.attributes = lp
    }

    override fun setFlagSecure(enabled: Boolean) {
        val activity = currentActivity() ?: return
        if (enabled) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        runCatching {
            if (activity.window.decorView.isAttachedToWindow) {
                activity.windowManager.updateViewLayout(activity.window.decorView, activity.window.attributes)
            }
        }
    }

    override fun clearImageLoaderCache() {
        val loader = SingletonImageLoader.get(appContext)
        loader.memoryCache?.clear()
        loader.diskCache?.clear()
    }
}
