package com.hentaichan.app.platform

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.graphics.BitmapFactory
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.core.net.toUri
import java.io.File
import java.io.InputStream
import java.io.OutputStream

class AndroidPlatformFileSystem(
    private val context: Context,
) : PlatformFileSystem {

    override fun openInputStream(ref: PlatformFileRef): InputStream? {
        return context.contentResolver.openInputStream(ref.uriString.toUri())
    }

    override fun openOutputStream(ref: PlatformFileRef): OutputStream? {
        return context.contentResolver.openOutputStream(ref.uriString.toUri())
    }

    override fun displayName(ref: PlatformFileRef): String? {
        val uri = ref.uriString.toUri()
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: ref.displayName.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    override fun treeRootName(treeRef: PlatformFileRef): String? {
        val treeUri = treeRef.uriString.toUri()
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        return runCatching {
            context.contentResolver.query(docUri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    override fun listTreeChildren(treeRef: PlatformFileRef, parentId: String?): List<PlatformTreeEntry> {
        val treeUri = treeRef.uriString.toUri()
        val docId = parentId ?: DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        val result = mutableListOf<PlatformTreeEntry>()
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0) ?: continue
                val name = cursor.getString(1) ?: continue
                val mime = cursor.getString(2).orEmpty()
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                result.add(
                    PlatformTreeEntry(
                        id = id,
                        displayName = name,
                        isDirectory = mime == DocumentsContract.Document.MIME_TYPE_DIR,
                        ref = PlatformFileRef(uriString = docUri.toString(), displayName = name),
                    ),
                )
            }
        }
        return result
    }

    override fun openReadOnlySqlite(file: File): PlatformSqliteDb {
        val db = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        return AndroidSqliteDb(db)
    }

    override fun readImageDimensions(file: File): Pair<Int, Int>? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        return if (opts.outWidth > 0 && opts.outHeight > 0) opts.outWidth to opts.outHeight else null
    }
}

private class AndroidSqliteDb(private val db: SQLiteDatabase) : PlatformSqliteDb {
    override fun rawQuery(sql: String): PlatformSqliteCursor = AndroidSqliteCursor(db.rawQuery(sql, null))
    override fun close() = db.close()
}

private class AndroidSqliteCursor(private val cursor: Cursor) : PlatformSqliteCursor {
    override fun moveToNext(): Boolean = cursor.moveToNext()
    override fun isNull(index: Int): Boolean = cursor.isNull(index)
    override fun getLong(index: Int): Long = cursor.getLong(index)
    override fun getInt(index: Int): Int = cursor.getInt(index)
    override fun getString(index: Int): String? = if (cursor.isNull(index)) null else cursor.getString(index)
    override fun close() = cursor.close()
}

@Composable
fun rememberAndroidPlatformFilePicker(): PlatformFilePicker {
    val singleCallback = remember { mutableStateOf<((PlatformFileRef?) -> Unit)?>(null) }
    val multiCallback = remember { mutableStateOf<((List<PlatformFileRef>) -> Unit)?>(null) }
    val writeCallback = remember { mutableStateOf<((PlatformFileRef?) -> Unit)?>(null) }
    val dirCallback = remember { mutableStateOf<((PlatformFileRef?) -> Unit)?>(null) }

    val openDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val cb = singleCallback.value
        singleCallback.value = null
        cb?.invoke(uri?.let { PlatformFileRef(it.toString()) })
    }
    val openMulti = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val cb = multiCallback.value
        multiCallback.value = null
        cb?.invoke(uris.map { PlatformFileRef(it.toString()) })
    }
    val createDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val cb = writeCallback.value
        writeCallback.value = null
        cb?.invoke(uri?.let { PlatformFileRef(it.toString()) })
    }
    val openTree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val cb = dirCallback.value
        dirCallback.value = null
        cb?.invoke(uri?.let { PlatformFileRef(it.toString()) })
    }

    return remember(openDoc, openMulti, createDoc, openTree) {
        object : PlatformFilePicker {
            override fun pickFileToRead(
                mimeTypes: List<String>,
                extensions: List<String>,
                onResult: (PlatformFileRef?) -> Unit,
            ) {
                singleCallback.value = onResult
                openDoc.launch(mimeTypes.ifEmpty { listOf("*/*") }.toTypedArray())
            }

            override fun pickMultipleFilesToRead(
                mimeTypes: List<String>,
                extensions: List<String>,
                onResult: (List<PlatformFileRef>) -> Unit,
            ) {
                multiCallback.value = onResult
                openMulti.launch(mimeTypes.ifEmpty { listOf("*/*") }.toTypedArray())
            }

            override fun pickFileToWrite(
                suggestedName: String,
                mimeType: String,
                extension: String,
                onResult: (PlatformFileRef?) -> Unit,
            ) {
                writeCallback.value = onResult
                createDoc.launch(suggestedName)
            }

            override fun pickDirectory(onResult: (PlatformFileRef?) -> Unit) {
                dirCallback.value = onResult
                openTree.launch(null)
            }
        }
    }
}
