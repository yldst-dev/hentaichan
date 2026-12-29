package com.hentaichan.app.platform

import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.hentaichan.app.data.local.AppDatabase
import com.hentaichan.app.domain.model.ReaderOrientationLock
import com.hentaichan.app.domain.translation.DeviceAcceleratorInfo
import com.hentaichan.app.domain.translation.NpuSocFamily
import java.awt.Desktop
import java.awt.Image
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.net.URI
import javax.imageio.ImageIO

internal fun resolveDesktopAppDataDir(): File {
    val home = System.getProperty("user.home", ".")
    val os = System.getProperty("os.name").orEmpty().lowercase()
    return when {
        os.contains("mac") -> File(home, "Library/Application Support/HentaiChan")
        os.contains("win") -> {
            val appData = System.getenv("APPDATA")?.takeIf { it.isNotBlank() } ?: home
            File(appData, "HentaiChan")
        }
        else -> {
            val xdg = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() } ?: "$home/.local/share"
            File(xdg, "hentaichan")
        }
    }
}

internal fun resolveDesktopCacheDir(): File {
    val home = System.getProperty("user.home", ".")
    val os = System.getProperty("os.name").orEmpty().lowercase()
    return when {
        os.contains("mac") -> File(home, "Library/Caches/HentaiChan")
        os.contains("win") -> {
            val localAppData = System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() } ?: home
            File(localAppData, "HentaiChan/Cache")
        }
        else -> {
            val xdg = System.getenv("XDG_CACHE_HOME")?.takeIf { it.isNotBlank() } ?: "$home/.cache"
            File(xdg, "hentaichan")
        }
    }
}

class DesktopPlatformEnvironment(
    override val appVersionName: String = "1.4.0",
    override val appVersionCode: Int = 5,
    override val updateFeedUrl: String = "",
    private val onBringToForeground: () -> Unit = {},
) : PlatformEnvironment {

    override val appFilesDir: File = resolveDesktopAppDataDir().apply { if (!exists()) mkdirs() }
    override val appCacheDir: File = resolveDesktopCacheDir().apply { if (!exists()) mkdirs() }

    private val osName: String = System.getProperty("os.name").orEmpty()
    private val osArch: String = System.getProperty("os.arch").orEmpty()

    override val isDesktop: Boolean = true
    override val isMacOs: Boolean = osName.lowercase().contains("mac")
    override val supportsDynamicColor: Boolean = false
    override val supportsBiometricLock: Boolean = false
    override val supportsAppDisguise: Boolean = false
    override val supportsHaptics: Boolean = false
    override val supportsVolumeKeyNav: Boolean = false
    override val supportsOrientationLock: Boolean = false
    override val supportsScreenBrightness: Boolean = false
    override val supportsFlagSecure: Boolean = false
    override val coilPlatformContext: PlatformContext = PlatformContext.INSTANCE

    override fun openBundledAsset(name: String): InputStream? {
        val loader = DesktopPlatformEnvironment::class.java.classLoader
        return loader.getResourceAsStream("assets/$name")
            ?: loader.getResourceAsStream(name)
    }

    override fun createDatabaseBuilder(): RoomDatabase.Builder<AppDatabase> {
        val dbFile = File(appFilesDir, "hentaichan.db")
        dbFile.parentFile?.mkdirs()
        return Room.databaseBuilder<AppDatabase>(name = dbFile.absolutePath)
            .setDriver(BundledSQLiteDriver())
    }

    override fun dataStoreFile(): File {
        val dir = File(appFilesDir, "datastore").apply { if (!exists()) mkdirs() }
        return File(dir, "hentaichan_settings.preferences_pb")
    }

    override fun openExternalUrl(url: String): Boolean = runCatching {
        if (isMacOs) {
            ProcessBuilder("/usr/bin/open", url).start()
            true
        } else if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            Desktop.getDesktop().browse(URI(url))
            true
        } else {
            false
        }
    }.getOrDefault(false)

    override fun bringToForeground() {
        onBringToForeground()
    }

    override fun copyToClipboard(label: String, text: String) {
        runCatching {
            val clipboard = Toolkit.getDefaultToolkit().systemClipboard
            clipboard.setContents(StringSelection(text), null)
        }
    }

    override fun copyImageToClipboard(pngBytes: ByteArray): Boolean = runCatching {
        if (pngBytes.isEmpty()) return@runCatching false
        val image = ImageIO.read(ByteArrayInputStream(pngBytes)) ?: return@runCatching false
        val clipboard = Toolkit.getDefaultToolkit().systemClipboard
        clipboard.setContents(ImageClipboardTransferable(image), null)
        true
    }.getOrDefault(false)

    override fun shareText(title: String, text: String): Boolean {
        copyToClipboard(title, text)
        return false
    }

    override fun shareImageFile(file: File, title: String): Boolean {
        return runCatching {
            if (isMacOs) {
                ProcessBuilder("/usr/bin/open", "-R", file.absolutePath).start()
                true
            } else if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                Desktop.getDesktop().open(file.parentFile ?: file)
                true
            } else {
                copyToClipboard(title, file.absolutePath)
                false
            }
        }.getOrDefault(false)
    }

    override fun savePngToPictures(fileName: String, pngBytes: ByteArray): Result<String> = runCatching {
        val picturesDir = File(System.getProperty("user.home", "."), "Pictures/HentaiChan")
        if (!picturesDir.exists()) picturesDir.mkdirs()
        val outFile = File(picturesDir, fileName)
        outFile.writeBytes(pngBytes)
        outFile.name
    }

    override fun setAppDisguised(disguised: Boolean) = Unit

    override fun detectAcceleratorInfo(): DeviceAcceleratorInfo {
        val isArm = osArch.lowercase().contains("aarch64") || osArch.lowercase().contains("arm64")
        return if (isMacOs && isArm) {
            DeviceAcceleratorInfo(
                socRaw = "Apple Silicon ($osArch)",
                socFamily = NpuSocFamily.APPLE_SILICON,
                hasDedicatedAotNpuModel = false,
                recommendedLabel = "Apple CoreML · Metal · CPU",
            )
        } else {
            DeviceAcceleratorInfo(
                socRaw = "$osName ($osArch)",
                socFamily = NpuSocFamily.DESKTOP_CPU,
                hasDedicatedAotNpuModel = false,
                recommendedLabel = "Desktop CPU · GPU",
            )
        }
    }

    override fun setSystemBarsVisible(visible: Boolean) = Unit
    override fun setKeepScreenOn(enabled: Boolean) = Unit
    override fun setOrientationLock(lock: ReaderOrientationLock) = Unit
    override fun setScreenBrightness(brightness: Float) = Unit
    override fun setFlagSecure(enabled: Boolean) = Unit

    override fun clearImageLoaderCache() {
        val loader = SingletonImageLoader.get(coilPlatformContext)
        loader.memoryCache?.clear()
        loader.diskCache?.clear()
    }
}

private class ImageClipboardTransferable(
    private val image: Image,
) : Transferable {
    override fun getTransferDataFlavors(): Array<DataFlavor> = arrayOf(DataFlavor.imageFlavor)

    override fun isDataFlavorSupported(flavor: DataFlavor): Boolean = flavor == DataFlavor.imageFlavor

    override fun getTransferData(flavor: DataFlavor): Any {
        if (flavor != DataFlavor.imageFlavor) throw UnsupportedFlavorException(flavor)
        return image
    }
}
