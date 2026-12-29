package com.hentaichan.app.data.translation

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.hentaichan.app.data.local.dao.OfflineGalleryDao
import com.hentaichan.app.data.preferences.SettingsRepository
import com.hentaichan.app.data.remote.dto.GalleryTagDto
import com.hentaichan.app.domain.model.GalleryPage
import com.hentaichan.app.domain.model.GalleryTag
import com.hentaichan.app.domain.translation.LocalTranslationSettings
import com.hentaichan.app.domain.translation.OverlayFontStyle
import com.hentaichan.app.domain.translation.TranslatedBubbleBlock
import com.hentaichan.app.presentation.viewer.DisplayRect
import com.hentaichan.app.presentation.viewer.resolveBubbleOverlayLayouts
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min
import kotlin.math.roundToInt

@Singleton
class TranslatedImageExporter @Inject constructor(
    @ApplicationContext private val context: Context,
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
            val bitmap = loadAndComposeBitmap(page, blocks, renderOverlay)
                ?: error("이미지를 불러오지 못했습니다.")
            try {
                val safeName = "${sanitize(fileNamePrefix)}_p${page.index + 1}_${System.currentTimeMillis()}.png"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, safeName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/HentaiChan")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: error("갤러리 저장 경로를 생성하지 못했습니다.")
                    resolver.openOutputStream(uri)?.use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    } ?: error("저장 스트림을 열지 못했습니다.")
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } else {
                    val dir = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                        "HentaiChan",
                    ).apply { if (!exists()) mkdirs() }
                    FileOutputStream(File(dir, safeName)).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                }
                safeName
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }
    }

    suspend fun createShareableImageUri(
        page: GalleryPage,
        blocks: List<TranslatedBubbleBlock>,
        renderOverlay: Boolean,
        fileNamePrefix: String,
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = loadAndComposeBitmap(page, blocks, renderOverlay)
                ?: error("공유할 이미지를 불러오지 못했습니다.")
            try {
                val shareDir = File(context.cacheDir, "shared_pages").apply {
                    if (!exists()) mkdirs()
                    listFiles()?.sortedByDescending { it.lastModified() }?.drop(10)?.forEach { it.delete() }
                }
                val outFile = File(shareDir, "${sanitize(fileNamePrefix)}_p${page.index + 1}.png")
                FileOutputStream(outFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
                }
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }
    }

    suspend fun exportOfflineGalleryAsCbz(
        galleryId: Long,
        targetUri: Uri,
        includeTranslations: Boolean,
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val gallery = offlineGalleryDao.getById(galleryId)
                ?: error("오프라인 작품을 찾을 수 없습니다.")
            val pages = offlineGalleryDao.getPages(galleryId)
            if (pages.isEmpty()) error("저장된 페이지가 없습니다.")
            val translationSettings = settingsRepository.localTranslationSettings.first()
            val autoCrop = settingsRepository.readerSettings.first().autoCropMargins

            val outputStream = context.contentResolver.openOutputStream(targetUri)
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
                        val rawBitmap = BitmapFactory.decodeFile(file.absolutePath)
                        if (rawBitmap != null) {
                            val composed = try {
                                renderTranslatedBitmap(rawBitmap, cachedBlocks, translationSettings)
                            } finally {
                                rawBitmap.recycle()
                            }
                            try {
                                val bytes = ByteArrayOutputStream().apply {
                                    composed.compress(Bitmap.CompressFormat.JPEG, 92, this)
                                }.toByteArray()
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

    private suspend fun loadAndComposeBitmap(
        page: GalleryPage,
        blocks: List<TranslatedBubbleBlock>,
        renderOverlay: Boolean,
    ): Bitmap? {
        val request = ImageRequest.Builder(context)
            .data(page.image.url)
            .allowHardware(false)
            .build()
        val result = SingletonImageLoader.get(context).execute(request)
        val raw = (result as? SuccessResult)?.image?.toBitmap() ?: return null
        val mutableCopy = raw.copy(Bitmap.Config.ARGB_8888, true)
        if (!renderOverlay || blocks.isEmpty()) return mutableCopy
        val settings = settingsRepository.localTranslationSettings.first()
        return try {
            renderTranslatedBitmap(mutableCopy, blocks, settings)
        } finally {
            mutableCopy.recycle()
        }
    }

    fun renderTranslatedBitmap(
        source: Bitmap,
        blocks: List<TranslatedBubbleBlock>,
        settings: LocalTranslationSettings,
    ): Bitmap {
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        if (blocks.isEmpty()) return out
        val canvas = Canvas(out)
        val w = out.width.toFloat()
        val h = out.height.toFloat()
        val densityScale = (min(w, h) / 400f).coerceIn(1f, 4f)
        val resolved = resolveBubbleOverlayLayouts(
            blocks = blocks,
            imageRect = DisplayRect(0f, 0f, w, h),
            minBoxW = 44f * densityScale,
            minBoxH = 26f * densityScale,
            overlapGapPx = 2f * densityScale,
        )

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.2f * densityScale
        }
        val typeface = when (settings.overlayFontStyle) {
            OverlayFontStyle.DEFAULT_SANS -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            OverlayFontStyle.BOLD_COMIC -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            OverlayFontStyle.SERIF -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
            OverlayFontStyle.CLEAN_THIN -> Typeface.create("sans-serif-light", Typeface.NORMAL)
        }
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
        }
        val strokePaint = if (settings.overlayStrokeWidth > 0.1f) {
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = typeface
                style = Paint.Style.STROKE
                strokeJoin = Paint.Join.ROUND
                strokeWidth = settings.overlayStrokeWidth * densityScale * 1.8f
            }
        } else {
            null
        }

        val safeOpacity = settings.overlayOpacity.coerceIn(0.65f, 1f)
        for (layout in resolved) {
            val block = layout.block
            val rect = RectF(layout.fillRect.left, layout.fillRect.top, layout.fillRect.right, layout.fillRect.bottom)
            val baseAlpha = Color.alpha(block.backgroundColorArgb)
            val finalAlpha = (baseAlpha * safeOpacity).roundToInt().coerceIn(115, 255)
            fillPaint.color = Color.argb(
                finalAlpha,
                Color.red(block.backgroundColorArgb),
                Color.green(block.backgroundColorArgb),
                Color.blue(block.backgroundColorArgb),
            )
            val useOval = settings.overlayEllipticalMask && !block.isFreeText
            if (useOval) {
                canvas.drawOval(rect, fillPaint)
            } else {
                val corner = if (block.isFreeText) 8f * densityScale else min(rect.width(), rect.height()) * 0.24f
                canvas.drawRoundRect(rect, corner, corner, fillPaint)
            }
            if (block.isFreeText || layout.drawBorder) {
                borderPaint.color = Color.argb(
                    62,
                    Color.red(block.textColorArgb),
                    Color.green(block.textColorArgb),
                    Color.blue(block.textColorArgb),
                )
                if (useOval) {
                    canvas.drawOval(rect, borderPaint)
                } else {
                    val corner = if (block.isFreeText) 8f * densityScale else min(rect.width(), rect.height()) * 0.24f
                    canvas.drawRoundRect(rect, corner, corner, borderPaint)
                }
            }
        }

        val fontScale = settings.overlayFontScale.coerceIn(0.75f, 1.45f)
        for (layout in resolved) {
            val block = layout.block
            val textBox = layout.textRect
            val padX = (textBox.width * 0.12f).coerceAtLeast(4f * densityScale)
            val padY = (textBox.height * 0.10f).coerceAtLeast(3f * densityScale)
            val availW = (textBox.width - padX * 2f).roundToInt().coerceAtLeast(16)
            val availH = (textBox.height - padY * 2f).roundToInt().coerceAtLeast(14)

            textPaint.color = block.textColorArgb
            val bestLayout = fitStaticLayout(
                text = block.translatedText,
                paint = textPaint,
                availW = availW,
                availH = availH,
                minPx = 8f * densityScale * fontScale,
                maxPx = 24f * densityScale * fontScale,
            )
            val dx = textBox.left + (textBox.width - bestLayout.width) * 0.5f
            val dy = textBox.top + (textBox.height - bestLayout.height) * 0.5f
            canvas.save()
            canvas.translate(dx, dy)
            if (strokePaint != null) {
                val luma = Color.red(block.textColorArgb) * 0.3f +
                    Color.green(block.textColorArgb) * 0.59f +
                    Color.blue(block.textColorArgb) * 0.11f
                strokePaint.color = if (luma > 128f) Color.rgb(14, 14, 18) else Color.rgb(250, 250, 252)
                strokePaint.textSize = textPaint.textSize
                val sLayout = StaticLayout.Builder.obtain(block.translatedText, 0, block.translatedText.length, strokePaint, availW)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .setLineSpacing(0f, 1.2f)
                    .build()
                sLayout.draw(canvas)
            }
            bestLayout.draw(canvas)
            canvas.restore()
        }
        return out
    }

    private fun fitStaticLayout(
        text: String,
        paint: TextPaint,
        availW: Int,
        availH: Int,
        minPx: Float,
        maxPx: Float,
    ): StaticLayout {
        var lo = minPx
        var hi = maxPx
        var best: StaticLayout? = null
        var bestSize = minPx
        repeat(6) {
            val mid = (lo + hi) * 0.5f
            paint.textSize = mid
            val candidate = StaticLayout.Builder.obtain(text, 0, text.length, paint, availW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(0f, 1.2f)
                .build()
            if (candidate.height <= availH) {
                best = candidate
                bestSize = mid
                lo = mid
            } else {
                hi = mid
            }
        }
        paint.textSize = bestSize
        return best ?: StaticLayout.Builder.obtain(text, 0, text.length, paint, availW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.2f)
            .build()
    }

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
