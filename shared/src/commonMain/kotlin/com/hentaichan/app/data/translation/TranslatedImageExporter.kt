package com.hentaichan.app.data.translation

import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.hentaichan.app.data.local.dao.OfflineGalleryDao
import com.hentaichan.app.data.preferences.SettingsRepository
import com.hentaichan.app.data.remote.dto.GalleryTagDto
import com.hentaichan.app.domain.model.GalleryPage
import com.hentaichan.app.domain.model.GalleryTag
import com.hentaichan.app.domain.translation.LocalTranslationSettings
import com.hentaichan.app.domain.translation.TranslatedBubbleBlock
import com.hentaichan.app.platform.PlatformEnvironment
import com.hentaichan.app.platform.PlatformFileRef
import com.hentaichan.app.platform.PlatformFileSystem
import com.hentaichan.app.platform.PlatformImage
import com.hentaichan.app.platform.PlatformImageFactory
import com.hentaichan.app.platform.disableHardwareBitmaps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class TranslatedImageExporter(
    private val environment: PlatformEnvironment,
    private val fileSystem: PlatformFileSystem,
    private val offlineGalleryDao: OfflineGalleryDao,
    private val orchestrator: MangaTranslationOrchestrator,
    private val settingsRepository: SettingsRepository,
    private val json: Json,
) {
    suspend fun savePageToPictures(
        page: GalleryPage,
        blocks: List<TranslatedBubbleBlock>,
        renderOverlay: Boolean,
        fileNamePrefix: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val image = loadAndComposeImage(page, blocks, renderOverlay)
                ?: error("이미지를 불러오지 못했습니다.")
            try {
                val safeName = "${sanitize(fileNamePrefix)}_p${page.index + 1}_${System.currentTimeMillis()}.png"
                val pngBytes = image.toPngBytes()
                environment.savePngToPictures(safeName, pngBytes).getOrThrow()
            } finally {
                if (!image.isRecycled) image.recycle()
            }
        }
    }

    suspend fun createShareableImageFile(
        page: GalleryPage,
        blocks: List<TranslatedBubbleBlock>,
        renderOverlay: Boolean,
        fileNamePrefix: String,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val image = loadAndComposeImage(page, blocks, renderOverlay)
                ?: error("공유할 이미지를 불러오지 못했습니다.")
            try {
                val shareDir = File(environment.appCacheDir, "shared_pages").apply {
                    if (!exists()) mkdirs()
                    listFiles()?.sortedByDescending { it.lastModified() }?.drop(10)?.forEach { it.delete() }
                }
                val outFile = File(shareDir, "${sanitize(fileNamePrefix)}_p${page.index + 1}.png")
                FileOutputStream(outFile).use { out ->
                    out.write(image.toPngBytes())
                }
                outFile
            } finally {
                if (!image.isRecycled) image.recycle()
            }
        }
    }

    suspend fun exportOfflineGalleryAsCbz(
        galleryId: Long,
        targetRef: PlatformFileRef,
        includeTranslations: Boolean,
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val gallery = offlineGalleryDao.getById(galleryId)
                ?: error("오프라인 작품을 찾을 수 없습니다.")
            val pages = offlineGalleryDao.getPages(galleryId)
            if (pages.isEmpty()) error("저장된 페이지가 없습니다.")
            val translationSettings = settingsRepository.localTranslationSettings.first()
            val autoCrop = settingsRepository.readerSettings.first().autoCropMargins

            val outputStream = fileSystem.openOutputStream(targetRef)
                ?: error("내보낼 파일에 쓸 수 없습니다.")
            var exported = 0
            ZipOutputStream(BufferedOutputStream(outputStream)).use { zip ->
                val tags = runCatching {
                    json.decodeFromString<List<GalleryTagDto>>(gallery.tagsJson).mapNotNull { dto ->
                        val ns = dto.tag.getOrNull(0)?.trim().orEmpty()
                        val name = dto.tag.getOrNull(1)?.trim().orEmpty()
                        if (ns.isNotEmpty() && name.isNotEmpty()) GalleryTag(dto.id, ns, name) else null
                    }
                }.getOrDefault(emptyList())
                val comicInfoXml = buildComicInfoXml(gallery.title, tags, pages.size)
                zip.putNextEntry(ZipEntry("ComicInfo.xml"))
                zip.write(comicInfoXml.toByteArray(Charsets.UTF_8))
                zip.closeEntry()

                for (page in pages) {
                    val file = File(page.localFilePath)
                    if (!file.exists()) continue
                    val cachedBlocks = if (includeTranslations) {
                        orchestrator.getCachedTranslation(galleryId, page.pageIndex, autoCrop)?.blocks.orEmpty()
                    } else {
                        emptyList()
                    }
                    val entryIndex = (page.pageIndex + 1).toString().padStart(4, '0')
                    if (cachedBlocks.isNotEmpty()) {
                        val rawImage = PlatformImageFactory.decodeFile(file.absolutePath)
                        if (rawImage != null) {
                            val composed = try {
                                renderTranslatedImage(rawImage, cachedBlocks, translationSettings)
                            } finally {
                                rawImage.recycle()
                            }
                            try {
                                val bytes = composed.toJpegBytes(92)
                                zip.putNextEntry(ZipEntry("$entryIndex.jpg"))
                                zip.write(bytes)
                                zip.closeEntry()
                                exported++
                            } finally {
                                composed.recycle()
                            }
                        }
                    } else {
                        val ext = page.extension.ifBlank { "jpg" }
                        zip.putNextEntry(ZipEntry("$entryIndex.$ext"))
                        file.inputStream().use { input -> input.copyTo(zip) }
                        zip.closeEntry()
                        exported++
                    }
                }
            }
            exported
        }
    }

    private suspend fun loadAndComposeImage(
        page: GalleryPage,
        blocks: List<TranslatedBubbleBlock>,
        renderOverlay: Boolean,
    ): PlatformImage? {
        val request = ImageRequest.Builder(environment.coilPlatformContext)
            .data(page.image.url)
            .disableHardwareBitmaps()
            .build()
        val result = SingletonImageLoader.get(environment.coilPlatformContext).execute(request)
        val raw = (result as? SuccessResult)?.image?.let { PlatformImageFactory.fromCoilImage(it) } ?: return null
        if (!renderOverlay || blocks.isEmpty()) return raw
        val settings = settingsRepository.localTranslationSettings.first()
        return try {
            renderTranslatedImage(raw, blocks, settings)
        } finally {
            raw.recycle()
        }
    }

    fun renderTranslatedImage(
        source: PlatformImage,
        blocks: List<TranslatedBubbleBlock>,
        settings: LocalTranslationSettings,
    ): PlatformImage = PlatformImageFactory.renderTranslatedImage(source, blocks, settings)

    private fun buildComicInfoXml(title: String, tags: List<GalleryTag>, pageCount: Int): String {
        fun esc(s: String): String = s
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
        val artists = tags.filter { it.namespace == "artist" || it.namespace == "group" }.joinToString(", ") { it.name }
        val tagList = tags.joinToString(", ") { it.canonical }
        return buildString {
            appendLine("""<?xml version="1.0" encoding="utf-8"?>""")
            appendLine("<ComicInfo>")
            appendLine("  <Title>${esc(title)}</Title>")
            if (artists.isNotBlank()) appendLine("  <Writer>${esc(artists)}</Writer>")
            if (tagList.isNotBlank()) appendLine("  <Tags>${esc(tagList)}</Tags>")
            appendLine("  <PageCount>$pageCount</PageCount>")
            appendLine("</ComicInfo>")
        }
    }

    private fun sanitize(input: String): String =
        input.replace(Regex("[^A-Za-z0-9가-힣._-]"), "_").take(32).ifBlank { "page" }
}
