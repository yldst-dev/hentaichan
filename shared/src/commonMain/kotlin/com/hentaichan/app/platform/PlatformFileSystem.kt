package com.hentaichan.app.platform

import androidx.compose.runtime.staticCompositionLocalOf
import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.io.OutputStream

data class PlatformFileRef(
    val uriString: String,
    val displayName: String = "",
)

data class PlatformTreeEntry(
    val id: String,
    val displayName: String,
    val isDirectory: Boolean,
    val ref: PlatformFileRef,
)

interface PlatformSqliteCursor : Closeable {
    fun moveToNext(): Boolean
    fun isNull(index: Int): Boolean
    fun getLong(index: Int): Long
    fun getInt(index: Int): Int
    fun getString(index: Int): String?
}

interface PlatformSqliteDb : Closeable {
    fun rawQuery(sql: String): PlatformSqliteCursor
}

interface PlatformFileSystem {
    fun openInputStream(ref: PlatformFileRef): InputStream?
    fun openOutputStream(ref: PlatformFileRef): OutputStream?
    fun displayName(ref: PlatformFileRef): String?
    fun treeRootName(treeRef: PlatformFileRef): String?
    fun listTreeChildren(treeRef: PlatformFileRef, parentId: String?): List<PlatformTreeEntry>
    fun openReadOnlySqlite(file: File): PlatformSqliteDb
    fun readImageDimensions(file: File): Pair<Int, Int>?
}

interface PlatformFilePicker {
    fun pickFileToRead(
        mimeTypes: List<String>,
        extensions: List<String> = emptyList(),
        onResult: (PlatformFileRef?) -> Unit,
    )

    fun pickMultipleFilesToRead(
        mimeTypes: List<String>,
        extensions: List<String> = emptyList(),
        onResult: (List<PlatformFileRef>) -> Unit,
    )

    fun pickFileToWrite(
        suggestedName: String,
        mimeType: String,
        extension: String,
        onResult: (PlatformFileRef?) -> Unit,
    )

    fun pickDirectory(
        onResult: (PlatformFileRef?) -> Unit,
    )
}

object NoOpPlatformFilePicker : PlatformFilePicker {
    override fun pickFileToRead(
        mimeTypes: List<String>,
        extensions: List<String>,
        onResult: (PlatformFileRef?) -> Unit,
    ) = onResult(null)

    override fun pickMultipleFilesToRead(
        mimeTypes: List<String>,
        extensions: List<String>,
        onResult: (List<PlatformFileRef>) -> Unit,
    ) = onResult(emptyList())

    override fun pickFileToWrite(
        suggestedName: String,
        mimeType: String,
        extension: String,
        onResult: (PlatformFileRef?) -> Unit,
    ) = onResult(null)

    override fun pickDirectory(onResult: (PlatformFileRef?) -> Unit) = onResult(null)
}

val LocalPlatformFilePicker = staticCompositionLocalOf<PlatformFilePicker> { NoOpPlatformFilePicker }
