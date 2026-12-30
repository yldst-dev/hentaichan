package com.hentaichan.app.platform

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.FileKitDialogParent
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.openDirectoryPicker
import io.github.vinceglb.filekit.dialogs.openFilePicker
import io.github.vinceglb.filekit.dialogs.openFileSaver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image as SkiaImage
import java.awt.Window
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.URI

class DesktopPlatformFileSystem : PlatformFileSystem {

    override fun openInputStream(ref: PlatformFileRef): InputStream? {
        val file = resolveFile(ref) ?: return null
        return if (file.exists() && file.isFile) FileInputStream(file) else null
    }

    override fun openOutputStream(ref: PlatformFileRef): OutputStream? {
        val file = resolveFile(ref) ?: return null
        file.parentFile?.mkdirs()
        return FileOutputStream(file)
    }

    override fun displayName(ref: PlatformFileRef): String? {
        return ref.displayName.takeIf { it.isNotBlank() }
            ?: resolveFile(ref)?.name
    }

    override fun treeRootName(treeRef: PlatformFileRef): String? {
        return resolveFile(treeRef)?.name ?: treeRef.displayName.takeIf { it.isNotBlank() }
    }

    override fun listTreeChildren(treeRef: PlatformFileRef, parentId: String?): List<PlatformTreeEntry> {
        val dir = if (parentId.isNullOrBlank()) resolveFile(treeRef) else File(parentId)
        if (dir == null || !dir.exists() || !dir.isDirectory) return emptyList()
        return dir.listFiles().orEmpty()
            .filterNot { it.name.startsWith(".") }
            .sortedBy { it.name.lowercase() }
            .map { child ->
                PlatformTreeEntry(
                    id = child.absolutePath,
                    displayName = child.name,
                    isDirectory = child.isDirectory,
                    ref = PlatformFileRef(uriString = child.absolutePath, displayName = child.name),
                )
            }
    }

    override fun openReadOnlySqlite(file: File): PlatformSqliteDb {
        val connection = BundledSQLiteDriver().open(file.absolutePath)
        return DesktopSqliteDb(connection)
    }

    override fun readImageDimensions(file: File): Pair<Int, Int>? = runCatching {
        if (!file.exists()) return@runCatching null
        val img = SkiaImage.makeFromEncoded(file.readBytes())
        try {
            img.width to img.height
        } finally {
            img.close()
        }
    }.getOrNull()

    private fun resolveFile(ref: PlatformFileRef): File? {
        val raw = ref.uriString.trim()
        if (raw.isEmpty()) return null
        if (raw.startsWith("file:", ignoreCase = true)) {
            return runCatching { File(URI(raw)) }.getOrNull()
        }
        return File(raw)
    }
}

private class DesktopSqliteDb(
    private val connection: SQLiteConnection,
) : PlatformSqliteDb {
    override fun rawQuery(sql: String): PlatformSqliteCursor {
        return DesktopSqliteCursor(connection.prepare(sql))
    }

    override fun close() {
        connection.close()
    }
}

private class DesktopSqliteCursor(
    private val stmt: SQLiteStatement,
) : PlatformSqliteCursor {
    override fun moveToNext(): Boolean = stmt.step()
    override fun isNull(index: Int): Boolean = stmt.isNull(index)
    override fun getLong(index: Int): Long = stmt.getLong(index)
    override fun getInt(index: Int): Int = stmt.getInt(index)
    override fun getString(index: Int): String? = if (stmt.isNull(index)) null else stmt.getText(index)
    override fun close() = stmt.close()
}

class DesktopPlatformFilePicker(
    private val windowProvider: () -> Window? = { null },
) : PlatformFilePicker {
    private val pickerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun buildDialogSettings(): FileKitDialogSettings {
        val parent = windowProvider()?.takeIf { it.isDisplayable }?.let(FileKitDialogParent::awt)
        return FileKitDialogSettings(parent = parent)
    }

    override fun pickFileToRead(
        mimeTypes: List<String>,
        extensions: List<String>,
        onResult: (PlatformFileRef?) -> Unit,
    ) {
        pickerScope.launch {
            val type = if (extensions.isEmpty()) FileKitType.File() else FileKitType.File(extensions)
            val picked = runCatching {
                FileKit.openFilePicker(
                    type = type,
                    dialogSettings = buildDialogSettings(),
                )
            }.getOrNull()
            val ref = picked?.file?.let { PlatformFileRef(it.absolutePath, it.name) }
            withContext(Dispatchers.Main) { onResult(ref) }
        }
    }

    override fun pickMultipleFilesToRead(
        mimeTypes: List<String>,
        extensions: List<String>,
        onResult: (List<PlatformFileRef>) -> Unit,
    ) {
        pickerScope.launch {
            val type = if (extensions.isEmpty()) FileKitType.File() else FileKitType.File(extensions)
            val picked = runCatching {
                FileKit.openFilePicker(
                    type = type,
                    mode = FileKitMode.Multiple(),
                    dialogSettings = buildDialogSettings(),
                )
            }.getOrNull().orEmpty()
            val refs = picked.map { PlatformFileRef(it.file.absolutePath, it.file.name) }
            withContext(Dispatchers.Main) { onResult(refs) }
        }
    }

    override fun pickFileToWrite(
        suggestedName: String,
        mimeType: String,
        extension: String,
        onResult: (PlatformFileRef?) -> Unit,
    ) {
        pickerScope.launch {
            val cleanExt = extension.trim().removePrefix(".")
            val baseName = if (cleanExt.isNotEmpty()) suggestedName.removeSuffix(".$cleanExt") else suggestedName
            val picked = runCatching {
                FileKit.openFileSaver(
                    suggestedName = baseName,
                    extension = cleanExt.ifBlank { null },
                    dialogSettings = buildDialogSettings(),
                )
            }.getOrNull()
            val resolvedFile = picked?.file?.let { raw ->
                if (cleanExt.isNotEmpty() && !raw.name.endsWith(".$cleanExt", ignoreCase = true)) {
                    File(raw.parentFile, "${raw.name}.$cleanExt")
                } else {
                    raw
                }
            }
            val ref = resolvedFile?.let { PlatformFileRef(it.absolutePath, it.name) }
            withContext(Dispatchers.Main) { onResult(ref) }
        }
    }

    override fun pickDirectory(onResult: (PlatformFileRef?) -> Unit) {
        pickerScope.launch {
            val picked = runCatching {
                FileKit.openDirectoryPicker(dialogSettings = buildDialogSettings())
            }.getOrNull()
            val ref = picked?.file?.let { PlatformFileRef(it.absolutePath, it.name) }
            withContext(Dispatchers.Main) { onResult(ref) }
        }
    }
}
