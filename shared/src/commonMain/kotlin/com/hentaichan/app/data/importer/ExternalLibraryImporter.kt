package com.hentaichan.app.data.importer

import com.hentaichan.app.platform.PlatformEnvironment
import com.hentaichan.app.platform.PlatformFileRef
import com.hentaichan.app.platform.PlatformFileSystem
import com.hentaichan.app.platform.PlatformSqliteDb
import com.hentaichan.app.data.local.runInWriteTransaction
import com.hentaichan.app.data.local.AppDatabase
import com.hentaichan.app.data.local.dao.BookmarkDao
import com.hentaichan.app.data.local.dao.OfflineGalleryDao
import com.hentaichan.app.data.local.entity.BookmarkEntity
import com.hentaichan.app.data.local.entity.BookmarkFolderEntity
import com.hentaichan.app.data.local.entity.OfflineGalleryEntity
import com.hentaichan.app.data.local.entity.OfflinePageEntity
import com.hentaichan.app.data.remote.dto.GalleryTagDto
import com.hentaichan.app.data.repository.GalleryRepository
import com.hentaichan.app.data.repository.LibraryRepository
import com.hentaichan.app.data.worker.OfflineStorageManager
import com.hentaichan.app.domain.importer.ComicInfoParser
import com.hentaichan.app.domain.importer.ExternalBookmarkParseResult
import com.hentaichan.app.domain.importer.ExternalBookmarkParser
import com.hentaichan.app.domain.importer.ExternalImportProgress
import com.hentaichan.app.domain.importer.ExternalImportSummary
import com.hentaichan.app.domain.importer.ImportedBookmarkRecord
import com.hentaichan.app.domain.importer.NaturalOrderComparator
import com.hentaichan.app.domain.importer.ParsedComicInfo
import com.hentaichan.app.domain.model.BookmarkType
import com.hentaichan.app.domain.model.DownloadStatus
import com.hentaichan.app.domain.model.GalleryCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipInputStream

class ExternalLibraryImporter(
    private val environment: PlatformEnvironment,
    private val fileSystem: PlatformFileSystem,
    private val database: AppDatabase,
    private val bookmarkDao: BookmarkDao,
    private val offlineGalleryDao: OfflineGalleryDao,
    private val offlineStorageManager: OfflineStorageManager,
    private val galleryRepository: GalleryRepository,
    private val libraryRepository: LibraryRepository,
) {
    suspend fun importBookmarksFromRef(ref: PlatformFileRef): Result<ExternalImportSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = fileSystem.displayName(ref).orEmpty()
            val bytes = fileSystem.openInputStream(ref)?.use { stream ->
                readBoundedBytes(stream, MAX_BOOKMARK_FILE_BYTES)
            } ?: error("선택한 파일을 읽을 수 없습니다.")

            val thumbServerUrl = runCatching { galleryRepository.getServerConfig().thumbServerUrl }
                .getOrDefault(com.hentaichan.app.domain.model.ServerConfig.DEFAULT_THUMB_SERVER_URL)

            val parsed = if (isSqliteHeader(bytes)) {
                parseSqliteBookmarks(bytes, thumbServerUrl)
            } else {
                ExternalBookmarkParser.parseBytes(
                    bytes = bytes,
                    fileName = fileName,
                    thumbServerUrl = thumbServerUrl,
                )
            }

            if (parsed.bookmarks.isEmpty()) {
                error("가져올 수 있는 북마크 항목을 찾지 못했습니다. (형식: ${parsed.sourceFormat})")
            }

            val inserted = persistImportedBookmarks(parsed.bookmarks)
            ExternalImportSummary(
                sourceFormat = parsed.sourceFormat,
                importedCount = inserted,
                skippedCount = parsed.skippedCount,
            )
        }
    }

    suspend fun importMangaArchives(
        refs: List<PlatformFileRef>,
        onProgress: (ExternalImportProgress) -> Unit = {},
    ): Result<ExternalImportSummary> = withContext(Dispatchers.IO) {
        runCatching {
            if (refs.isEmpty()) error("선택된 압축 파일이 없습니다.")
            var importedGalleries = 0
            var skippedGalleries = 0
            var importedPages = 0

            refs.forEachIndexed { idx, ref ->
                val name = fileSystem.displayName(ref) ?: "만화_${idx + 1}.cbz"
                onProgress(ExternalImportProgress(stage = name, completed = idx, total = refs.size))
                val pages = importSingleArchiveRef(ref, name)
                if (pages > 0) {
                    importedGalleries++
                    importedPages += pages
                } else {
                    skippedGalleries++
                }
            }
            onProgress(ExternalImportProgress(stage = "완료", completed = refs.size, total = refs.size))

            if (importedGalleries == 0) {
                error("압축 파일에서 지원되는 이미지를 찾지 못했습니다.")
            }
            ExternalImportSummary(
                sourceFormat = "CBZ / ZIP 압축 파일",
                importedCount = importedGalleries,
                skippedCount = skippedGalleries,
                totalPages = importedPages,
            )
        }
    }

    suspend fun importMangaFromTreeRef(
        treeRef: PlatformFileRef,
        onProgress: (ExternalImportProgress) -> Unit = {},
    ): Result<ExternalImportSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val rootName = fileSystem.treeRootName(treeRef) ?: "가져온 만화"
            val candidates = discoverMangaCandidates(treeRef, null, rootName, depth = 0)
            if (candidates.isEmpty()) {
                error("선택한 폴더에서 이미지 폴더나 CBZ/ZIP 파일을 찾지 못했습니다.")
            }

            var importedGalleries = 0
            var skippedGalleries = 0
            var importedPages = 0

            candidates.forEachIndexed { idx, candidate ->
                onProgress(
                    ExternalImportProgress(
                        stage = candidate.displayName,
                        completed = idx,
                        total = candidates.size,
                    ),
                )
                val pages = when (candidate) {
                    is MangaCandidate.ImageFolder -> importImageFolderCandidate(candidate)
                    is MangaCandidate.ArchiveFile -> importSingleArchiveRef(candidate.ref, candidate.displayName)
                }
                if (pages > 0) {
                    importedGalleries++
                    importedPages += pages
                } else {
                    skippedGalleries++
                }
            }
            onProgress(ExternalImportProgress(stage = "완료", completed = candidates.size, total = candidates.size))

            if (importedGalleries == 0) {
                error("가져올 수 있는 이미지 페이지를 찾지 못했습니다.")
            }
            ExternalImportSummary(
                sourceFormat = "로컬 만화 폴더",
                importedCount = importedGalleries,
                skippedCount = skippedGalleries,
                totalPages = importedPages,
            )
        }
    }

    private suspend fun persistImportedBookmarks(records: List<ImportedBookmarkRecord>): Int {
        var insertedCount = 0
        database.runInWriteTransaction {
            val foldersByName = bookmarkDao.getAllFolders()
                .associateBy { it.name }
                .toMutableMap()
            val defaultFolderId = foldersByName.values.firstOrNull()?.id
                ?: libraryRepository.ensureDefaultFolder()

            for (record in records) {
                val folderName = record.folderName.trim().take(64)
                val folderId = if (folderName.isEmpty()) {
                    defaultFolderId
                } else {
                    val existing = foldersByName[folderName]
                    if (existing != null) {
                        existing.id
                    } else {
                        val createdId = bookmarkDao.insertFolder(
                            BookmarkFolderEntity(
                                name = folderName,
                                createdAtMillis = System.currentTimeMillis(),
                            ),
                        )
                        foldersByName[folderName] = BookmarkFolderEntity(
                            id = createdId,
                            name = folderName,
                            createdAtMillis = System.currentTimeMillis(),
                        )
                        createdId
                    }
                }

                bookmarkDao.insertBookmark(
                    BookmarkEntity(
                        folderId = folderId,
                        type = record.type.name,
                        targetKey = record.targetKey,
                        galleryId = record.galleryId,
                        title = record.title.take(200),
                        thumbUrl = record.thumbUrl,
                        categoryId = record.categoryId,
                        fileCount = record.fileCount,
                        createdAtMillis = record.createdAtMillis,
                    ),
                )
                insertedCount++
            }
        }
        return insertedCount
    }

    private fun parseSqliteBookmarks(
        bytes: ByteArray,
        thumbServerUrl: String,
    ): ExternalBookmarkParseResult {
        val tempFile = File(environment.appCacheDir, "ext_import_${System.currentTimeMillis()}.db")
        try {
            tempFile.writeBytes(bytes)
            val db = fileSystem.openReadOnlySqlite(tempFile)
            db.use { sqlite ->
                val tables = readTableNames(sqlite)
                val records = mutableListOf<ImportedBookmarkRecord>()
                val seen = HashSet<String>()

                if (tables.any { it.equals("BookmarkArticle", ignoreCase = true) }) {
                    val groupNames = HashMap<Long, String>()
                    val groupTable = tables.firstOrNull { it.equals("BookmarkGroup", ignoreCase = true) }
                    if (groupTable != null) {
                        runCatching {
                            sqlite.rawQuery("SELECT Id, Name FROM ${quoteSqlIdent(groupTable)}").use { c ->
                                while (c.moveToNext()) {
                                    val id = c.getLong(0)
                                    val name = c.getString(1)?.trim().orEmpty()
                                    if (name.isNotBlank()) groupNames[id] = name
                                }
                            }
                        }
                    }
                    val articleTable = tables.first { it.equals("BookmarkArticle", ignoreCase = true) }
                    runCatching {
                        sqlite.rawQuery("SELECT Article, GroupId FROM ${quoteSqlIdent(articleTable)}").use { c ->
                            while (c.moveToNext()) {
                                val rawArticle = c.getString(0)?.trim().orEmpty()
                                val groupId = if (c.isNull(1)) -1L else c.getLong(1)
                                val gid = ExternalBookmarkParser.extractGalleryId(rawArticle) ?: continue
                                val folder = groupNames[groupId] ?: "Violet 북마크"
                                if (seen.add("$folder|$gid")) {
                                    records.add(
                                        ImportedBookmarkRecord(
                                            folderName = folder,
                                            type = BookmarkType.GALLERY,
                                            targetKey = gid.toString(),
                                            galleryId = gid,
                                            title = "#$gid",
                                            thumbUrl = ExternalBookmarkParser.buildDefaultThumbUrl(gid, thumbServerUrl),
                                        ),
                                    )
                                }
                            }
                        }
                    }
                    if (records.isNotEmpty()) {
                        return ExternalBookmarkParseResult("Violet SQLite DB", records, 0)
                    }
                }

                val candidateTables = tables.filter { table ->
                    !table.startsWith("sqlite_") && !table.startsWith("android_")
                }
                for (table in candidateTables) {
                    val columns = readTableColumns(sqlite, table)
                    val idCol = columns.firstOrNull { col ->
                        col.equals("GID", ignoreCase = true) ||
                            col.equals("GALLERY_ID", ignoreCase = true) ||
                            col.equals("ARTICLE", ignoreCase = true)
                    } ?: continue
                    val titleCol = columns.firstOrNull {
                        it.equals("TITLE", ignoreCase = true) || it.equals("NAME", ignoreCase = true)
                    }
                    val thumbCol = columns.firstOrNull {
                        it.equals("THUMB", ignoreCase = true) || it.equals("THUMB_URL", ignoreCase = true)
                    }
                    val pagesCol = columns.firstOrNull {
                        it.equals("PAGES", ignoreCase = true) || it.equals("FILE_COUNT", ignoreCase = true)
                    }
                    val selectCols = buildList {
                        add(quoteSqlIdent(idCol))
                        if (titleCol != null) add(quoteSqlIdent(titleCol))
                        if (thumbCol != null) add(quoteSqlIdent(thumbCol))
                        if (pagesCol != null) add(quoteSqlIdent(pagesCol))
                    }.joinToString(", ")

                    runCatching {
                        sqlite.rawQuery("SELECT $selectCols FROM ${quoteSqlIdent(table)}").use { c ->
                            while (c.moveToNext()) {
                                val rawId = c.getString(0)?.trim().orEmpty()
                                val gid = ExternalBookmarkParser.extractGalleryId(rawId) ?: continue
                                var colIdx = 1
                                val title = if (titleCol != null) c.getString(colIdx++)?.trim().orEmpty() else ""
                                val thumb = if (thumbCol != null) c.getString(colIdx++)?.trim().orEmpty() else ""
                                val pages = if (pagesCol != null) c.getInt(colIdx).coerceAtLeast(0) else 0
                                val folder = "DB 북마크 ($table)"
                                if (seen.add("$folder|$gid")) {
                                    records.add(
                                        ImportedBookmarkRecord(
                                            folderName = folder,
                                            type = BookmarkType.GALLERY,
                                            targetKey = gid.toString(),
                                            galleryId = gid,
                                            title = title.ifBlank { "#$gid" },
                                            thumbUrl = thumb.ifBlank {
                                                ExternalBookmarkParser.buildDefaultThumbUrl(gid, thumbServerUrl)
                                            },
                                            fileCount = pages,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
                return ExternalBookmarkParseResult("SQLite 백업 DB", records, 0)
            }
        } finally {
            tempFile.delete()
        }
    }

    private suspend fun importSingleArchiveRef(ref: PlatformFileRef, displayName: String): Int {
        val (parsedGid, cleanTitle) = ExternalBookmarkParser.extractGalleryIdAndCleanTitle(displayName)
        val galleryId = allocateOfflineGalleryId(parsedGid)
        val targetDir = offlineStorageManager.galleryDir(galleryId)
        val stagingDir = File(targetDir, ".import_stage_${System.currentTimeMillis()}")
        stagingDir.mkdirs()

        val extractedEntries = mutableListOf<Pair<String, File>>()
        var parsedComicInfo: ParsedComicInfo? = null
        try {
            fileSystem.openInputStream(ref)?.use { raw ->
                ZipInputStream(raw).use { zip ->
                    var seq = 0
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        try {
                            if (!entry.isDirectory) {
                                val normalizedName = entry.name.replace('\\', '/')
                                val baseName = normalizedName.substringAfterLast('/')
                                if (baseName.equals("ComicInfo.xml", ignoreCase = true)) {
                                    val xmlBytes = readBoundedBytes(zip, 256 * 1024)
                                    parsedComicInfo = ComicInfoParser.parse(xmlBytes.toString(Charsets.UTF_8))
                                } else if (ExternalBookmarkParser.isSupportedImageName(normalizedName)) {
                                    val ext = ExternalBookmarkParser.imageExtensionOf(normalizedName)
                                    val staged = File(stagingDir, "raw_${seq++}.$ext")
                                    val copied = copyBounded(zip, staged, MAX_SINGLE_IMAGE_BYTES)
                                    if (copied > 0L) {
                                        extractedEntries.add(normalizedName to staged)
                                    } else {
                                        staged.delete()
                                    }
                                }
                            }
                        } finally {
                            zip.closeEntry()
                        }
                    }
                }
            }

            if (extractedEntries.isEmpty()) {
                targetDir.deleteRecursively()
                return 0
            }

            extractedEntries.sortWith { a, b -> NaturalOrderComparator.compare(a.first, b.first) }
            val pageEntities = mutableListOf<OfflinePageEntity>()
            var coverPath = ""

            extractedEntries.forEachIndexed { pageIdx, (entryName, stagedFile) ->
                val ext = ExternalBookmarkParser.imageExtensionOf(entryName)
                val finalFile = File(targetDir, String.format(Locale.ROOT, "%04d.%s", pageIdx + 1, ext))
                if (finalFile.exists()) finalFile.delete()
                if (!stagedFile.renameTo(finalFile)) {
                    stagedFile.copyTo(finalFile, overwrite = true)
                    stagedFile.delete()
                }
                if (pageIdx == 0) {
                    val coverFile = File(targetDir, "cover.$ext")
                    finalFile.copyTo(coverFile, overwrite = true)
                    coverPath = coverFile.absolutePath
                }
                val (w, h) = decodeImageBounds(finalFile)
                pageEntities.add(
                    OfflinePageEntity(
                        galleryId = galleryId,
                        pageIndex = pageIdx,
                        localFilePath = finalFile.absolutePath,
                        width = w,
                        height = h,
                        orientation = null,
                        extension = ext,
                    ),
                )
            }

            commitImportedOfflineGallery(
                galleryId = galleryId,
                title = parsedComicInfo?.title?.ifBlank { null } ?: cleanTitle,
                coverPath = coverPath,
                pages = pageEntities,
                uploader = parsedComicInfo?.writer?.ifBlank { null } ?: "로컬 가져오기",
                tagsJson = parsedComicInfo?.tags?.takeIf { it.isNotEmpty() }?.let { list ->
                    Json.encodeToString(list.map { t -> GalleryTagDto(id = t.id, tag = listOf(t.namespace, t.name)) })
                } ?: "[]",
            )
            return pageEntities.size
        } catch (e: Exception) {
            targetDir.deleteRecursively()
            throw e
        } finally {
            stagingDir.deleteRecursively()
        }
    }

    private suspend fun importImageFolderCandidate(candidate: MangaCandidate.ImageFolder): Int {
        val sortedImages = candidate.images.sortedWith { a, b ->
            NaturalOrderComparator.compare(a.name, b.name)
        }
        if (sortedImages.isEmpty()) return 0

        val (parsedGid, cleanTitle) = ExternalBookmarkParser.extractGalleryIdAndCleanTitle(candidate.displayName)
        val galleryId = allocateOfflineGalleryId(parsedGid)
        val targetDir = offlineStorageManager.galleryDir(galleryId)

        try {
            val pageEntities = mutableListOf<OfflinePageEntity>()
            var coverPath = ""

            sortedImages.forEachIndexed { pageIdx, img ->
                val ext = ExternalBookmarkParser.imageExtensionOf(img.name)
                val finalFile = File(targetDir, String.format(Locale.ROOT, "%04d.%s", pageIdx + 1, ext))
                val copied = fileSystem.openInputStream(img.ref)?.use { input ->
                    copyBounded(input, finalFile, MAX_SINGLE_IMAGE_BYTES)
                } ?: 0L
                if (copied <= 0L) {
                    finalFile.delete()
                    return@forEachIndexed
                }
                if (coverPath.isEmpty()) {
                    val coverFile = File(targetDir, "cover.$ext")
                    finalFile.copyTo(coverFile, overwrite = true)
                    coverPath = coverFile.absolutePath
                }
                val (w, h) = decodeImageBounds(finalFile)
                pageEntities.add(
                    OfflinePageEntity(
                        galleryId = galleryId,
                        pageIndex = pageEntities.size,
                        localFilePath = finalFile.absolutePath,
                        width = w,
                        height = h,
                        orientation = null,
                        extension = ext,
                    ),
                )
            }

            if (pageEntities.isEmpty()) {
                targetDir.deleteRecursively()
                return 0
            }

            val parsedComicInfo = candidate.comicInfoRef?.let { infoRef ->
                runCatching {
                    fileSystem.openInputStream(infoRef)?.use { stream ->
                        ComicInfoParser.parse(readBoundedBytes(stream, 256 * 1024).toString(Charsets.UTF_8))
                    }
                }.getOrNull()
            }
            commitImportedOfflineGallery(
                galleryId = galleryId,
                title = parsedComicInfo?.title?.ifBlank { null } ?: cleanTitle,
                coverPath = coverPath,
                pages = pageEntities,
                uploader = parsedComicInfo?.writer?.ifBlank { null } ?: "로컬 가져오기",
                tagsJson = parsedComicInfo?.tags?.takeIf { it.isNotEmpty() }?.let { list ->
                    Json.encodeToString(list.map { t -> GalleryTagDto(id = t.id, tag = listOf(t.namespace, t.name)) })
                } ?: "[]",
            )
            return pageEntities.size
        } catch (e: Exception) {
            targetDir.deleteRecursively()
            throw e
        }
    }

    private suspend fun commitImportedOfflineGallery(
        galleryId: Long,
        title: String,
        coverPath: String,
        pages: List<OfflinePageEntity>,
        uploader: String = "로컬 가져오기",
        tagsJson: String = "[]",
    ) {
        val now = System.currentTimeMillis()
        database.runInWriteTransaction {
            offlineGalleryDao.upsertGallery(
                OfflineGalleryEntity(
                    galleryId = galleryId,
                    title = title.take(200),
                    titleJapanese = "",
                    categoryId = GalleryCategory.DOUJINSHI.id,
                    uploader = uploader,
                    fileCount = pages.size,
                    downloadedPages = pages.size,
                    status = DownloadStatus.COMPLETED.name,
                    tagsJson = tagsJson,
                    coverPath = coverPath,
                    updatedAtMillis = now,
                ),
            )
            offlineGalleryDao.deletePages(galleryId)
            pages.forEach { offlineGalleryDao.upsertPage(it) }
        }
    }

    private suspend fun allocateOfflineGalleryId(preferredPositiveId: Long?): Long {
        if (preferredPositiveId != null && preferredPositiveId > 0L) {
            if (offlineGalleryDao.getById(preferredPositiveId) == null) {
                return preferredPositiveId
            }
        }
        var candidate = -1L
        while (offlineGalleryDao.getById(candidate) != null) {
            candidate--
        }
        return candidate
    }

    private fun discoverMangaCandidates(
        treeRef: PlatformFileRef,
        parentId: String?,
        folderName: String,
        depth: Int,
    ): List<MangaCandidate> {
        if (depth > MAX_TREE_SCAN_DEPTH) return emptyList()
        val children = fileSystem.listTreeChildren(treeRef, parentId)
        val images = mutableListOf<TreeImageFile>()
        val results = mutableListOf<MangaCandidate>()
        var comicInfoRef: PlatformFileRef? = null

        for (child in children) {
            when {
                child.isDirectory -> {
                    results.addAll(discoverMangaCandidates(treeRef, child.id, child.displayName, depth + 1))
                }
                child.displayName.equals("ComicInfo.xml", ignoreCase = true) -> {
                    comicInfoRef = child.ref
                }
                child.displayName.endsWith(".cbz", ignoreCase = true) ||
                    child.displayName.endsWith(".zip", ignoreCase = true) -> {
                    results.add(MangaCandidate.ArchiveFile(child.displayName, child.ref))
                }
                ExternalBookmarkParser.isSupportedImageName(child.displayName) -> {
                    images.add(TreeImageFile(child.displayName, child.ref))
                }
            }
        }

        if (images.isNotEmpty()) {
            results.add(0, MangaCandidate.ImageFolder(folderName, images, comicInfoRef))
        }
        return results
    }

    private fun readTableNames(db: PlatformSqliteDb): List<String> {
        val names = mutableListOf<String>()
        db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'").use { c ->
            while (c.moveToNext()) {
                c.getString(0)?.let(names::add)
            }
        }
        return names
    }

    private fun readTableColumns(db: PlatformSqliteDb, table: String): List<String> {
        val cols = mutableListOf<String>()
        db.rawQuery("PRAGMA table_info(${quoteSqlIdent(table)})").use { c ->
            while (c.moveToNext()) {
                c.getString(1)?.let(cols::add)
            }
        }
        return cols
    }

    private fun quoteSqlIdent(identifier: String): String {
        return "\"${identifier.replace("\"", "\"\"")}\""
    }

    private fun isSqliteHeader(bytes: ByteArray): Boolean {
        if (bytes.size < SQLITE_MAGIC.size) return false
        for (i in SQLITE_MAGIC.indices) {
            if (bytes[i] != SQLITE_MAGIC[i]) return false
        }
        return true
    }

    private fun readBoundedBytes(input: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("파일 크기가 허용 한도를 초과했습니다.")
            }
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun copyBounded(input: InputStream, destination: File, maxBytes: Long): Long {
        var total = 0L
        destination.outputStream().use { out ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    throw IllegalArgumentException("단일 이미지 크기가 50MB를 초과합니다.")
                }
                out.write(buf, 0, read)
            }
        }
        return total
    }

    private fun decodeImageBounds(file: File): Pair<Int, Int> {
        val dims = fileSystem.readImageDimensions(file) ?: return 0 to 0
        return dims.first.coerceAtLeast(0) to dims.second.coerceAtLeast(0)
    }

    private data class TreeImageFile(
        val name: String,
        val ref: PlatformFileRef,
    )

    private sealed interface MangaCandidate {
        val displayName: String

        data class ImageFolder(
            override val displayName: String,
            val images: List<TreeImageFile>,
            val comicInfoRef: PlatformFileRef? = null,
        ) : MangaCandidate

        data class ArchiveFile(
            override val displayName: String,
            val ref: PlatformFileRef,
        ) : MangaCandidate
    }

    companion object {
        private const val MAX_BOOKMARK_FILE_BYTES = 64 * 1024 * 1024
        private const val MAX_SINGLE_IMAGE_BYTES = 50L * 1024L * 1024L
        private const val MAX_TREE_SCAN_DEPTH = 3
        private val SQLITE_MAGIC = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
    }
}
