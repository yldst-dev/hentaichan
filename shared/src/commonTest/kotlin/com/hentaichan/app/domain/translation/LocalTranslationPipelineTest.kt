package com.hentaichan.app.domain.translation

import androidx.compose.ui.layout.ContentScale
import com.hentaichan.app.data.translation.LocalModelManager
import com.hentaichan.app.data.translation.MangaTranslationOrchestrator
import com.hentaichan.app.domain.importer.ComicInfoParser
import com.hentaichan.app.domain.model.GalleryTag
import com.hentaichan.app.presentation.viewer.AutoCropTransformation
import com.hentaichan.app.presentation.viewer.DisplayRect
import com.hentaichan.app.presentation.viewer.computeDisplayedImageRect
import com.hentaichan.app.presentation.viewer.rectsIntersect
import com.hentaichan.app.presentation.viewer.resolveBubbleOverlayLayouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalTranslationPipelineTest {

    @Test
    fun bubbleSorterOrdersRtlMangaPairsTightestBalloonAndDeduplicates() {
        val raw = listOf(
            RawDetection(BubbleReadingOrderSorter.CLASS_BUBBLE, 0.95f, 680f, 80f, 940f, 340f),
            RawDetection(BubbleReadingOrderSorter.CLASS_TEXT_BUBBLE, 0.92f, 710f, 110f, 900f, 300f),
            RawDetection(BubbleReadingOrderSorter.CLASS_TEXT_BUBBLE, 0.70f, 720f, 120f, 890f, 290f),
            RawDetection(BubbleReadingOrderSorter.CLASS_TEXT_BUBBLE, 0.88f, 100f, 120f, 280f, 300f),
            RawDetection(BubbleReadingOrderSorter.CLASS_TEXT_BUBBLE, 0.90f, 700f, 900f, 900f, 1150f),
            RawDetection(BubbleReadingOrderSorter.CLASS_TEXT_FREE, 0.35f, 400f, 500f, 520f, 560f),
            RawDetection(BubbleReadingOrderSorter.CLASS_TEXT_FREE, 0.62f, 400f, 600f, 560f, 680f),
        )

        val sorted = BubbleReadingOrderSorter.filterAndSort(
            detections = raw,
            imageWidth = 1000,
            imageHeight = 1400,
            confidenceThreshold = 0.28f,
            direction = ReadingDirection.MANGA_RTL,
        )

        assertEquals(4, sorted.size)
        assertEquals(1, sorted[0].id)
        assertTrue(sorted[0].left > 650f && sorted[0].top < 200f)
        assertNotNull(sorted[0].balloonLeft)
        assertEquals(680f, sorted[0].balloonLeft!!, 0.5f)
        assertFalse(sorted[0].isFreeText)

        assertEquals(2, sorted[1].id)
        assertTrue(sorted[1].left < 200f && sorted[1].top < 200f)

        assertEquals(3, sorted[2].id)
        assertTrue(sorted[2].isFreeText)

        assertEquals(4, sorted[3].id)
        assertTrue(sorted[3].top > 850f)
    }

    @Test
    fun promptCodecBuildsCompactPromptAndParsesIncrementalStreams() {
        val prompt = MangaTranslationPromptCodec.buildUserPrompt(
            bubbles = listOf(1 to "おはよう、先輩！", 2 to "今日も遅刻だよ"),
            tagHintsKorean = listOf("학원", "순애"),
            previousPageContext = listOf("어제 늦게 잤어"),
            disableThinking = true,
        )
        assertTrue(prompt.contains("힌트: 학원, 순애"))
        assertTrue(prompt.contains("이전: 어제 늦게 잤어"))
        assertTrue(prompt.contains("1: おはよう、先輩！"))
        assertTrue(prompt.endsWith("/no_think"))

        val partialStream = """{"1": "안녕, 선배!", "2": "오늘도 지"""
        val partial = MangaTranslationPromptCodec.parsePartialResponse(partialStream, listOf(1, 2))
        assertEquals(mapOf(1 to "안녕, 선배!"), partial)

        val rawWithThink = """
            <think>
            Translate naturally into Korean.
            </think>
            ```json
            {"1": "안녕, 선배!", "2": "오늘도 지각이야"}
            ```
        """.trimIndent()
        val parsed = MangaTranslationPromptCodec.parseBatchResponse(rawWithThink, listOf(1, 2))
        assertEquals(mapOf(1 to "안녕, 선배!", 2 to "오늘도 지각이야"), parsed)

        val fallbackLines = """
            [1] 뭐 하는 거야?
            2. 아무것도 아니야!
        """.trimIndent()
        val parsedFallback = MangaTranslationPromptCodec.parseBatchResponse(fallbackLines, listOf(1, 2))
        assertEquals(mapOf(1 to "뭐 하는 거야?", 2 to "아무것도 아니야!"), parsedFallback)
    }

    @Test
    fun charSpotMathComputesBoundedGridDecodesOrderAndFiltersNoise() {
        val grid = CharSpotMath.computeGrid(height = 420, width = 110)
        assertTrue(grid.gridHeight * grid.gridWidth <= CharSpotMath.DEFAULT_BUDGET)
        assertEquals(0, grid.paddedHeight % CharSpotMath.CELL_SIZE)
        assertEquals(0, grid.paddedWidth % CharSpotMath.CELL_SIZE)
        assertTrue(grid.resizedHeight <= grid.paddedHeight)
        assertTrue(grid.resizedWidth <= grid.paddedWidth)

        val vocab = CharSpotMath.parseVocabJson(
            rawJson = """{"characters":["あ","い","う","え"]}""",
            nCls = 6,
        )
        assertEquals("!!", vocab[6])
        assertEquals("?!", vocab[8])

        val decoded = CharSpotMath.decodeSequence(
            ids = longArrayOf(2L, 0L, 1L, 6L),
            order = longArrayOf(1L, 2L, 0L, 3L),
            vocab = vocab,
        )
        assertEquals("あいう!!", decoded)

        assertTrue(CharSpotMath.isTranslatableSourceText("こんにちは"))
        assertTrue(CharSpotMath.isTranslatableSourceText("Hello!"))
        assertFalse(CharSpotMath.isTranslatableSourceText("...!? 123"))
        assertFalse(CharSpotMath.isTranslatableSourceText(""))
    }

    @Test
    fun deviceAcceleratorDetectorMapsNpuSocsAndCatalogSha256AreValid() {
        val tensorG5 = DeviceAcceleratorDetector.detect("Tensor G5", "lga", "Pixel 10 Pro")
        assertEquals(NpuSocFamily.GOOGLE_TENSOR_G5, tensorG5.socFamily)
        assertTrue(tensorG5.hasDedicatedAotNpuModel)
        assertNotNull(DeviceAcceleratorDetector.npuArtifactFor(tensorG5.socFamily))

        val dimensity9500 = DeviceAcceleratorDetector.detect("MT6993", "mt6993", "Phone")
        assertEquals(NpuSocFamily.MEDIATEK_MT6993, dimensity9500.socFamily)
        assertTrue(dimensity9500.hasDedicatedAotNpuModel)

        val snapdragon = DeviceAcceleratorDetector.detect("SM8750", "qcom", "SM-S938N")
        assertEquals(NpuSocFamily.QUALCOMM_SNAPDRAGON, snapdragon.socFamily)
        assertFalse(snapdragon.hasDedicatedAotNpuModel)

        for (family in NpuSocFamily.entries) {
            val npuArtifact = DeviceAcceleratorDetector.npuArtifactFor(family)
            if (npuArtifact != null) {
                assertTrue(npuArtifact.downloadUrl.startsWith("https://"))
                assertTrue(npuArtifact.expectedBytes > 0L)
                assertEquals(64, npuArtifact.sha256.length)
            }
        }

        for (profile in listOf(
            LocalModelProfile.QWEN3_0_6B_FAST,
            LocalModelProfile.QWEN3_1_7B_BALANCED,
            LocalModelProfile.NPU_NATIVE,
        )) {
            val artifacts = LocalTranslationCatalog.requiredArtifactsFor(profile, NpuSocFamily.GOOGLE_TENSOR_G5)
            assertEquals(4, artifacts.size)
            for (artifact in artifacts) {
                assertTrue(artifact.downloadUrl.startsWith("https://"))
                assertTrue(artifact.expectedBytes > 0L)
                assertEquals(64, artifact.sha256.length)
            }
        }

        assertTrue(LocalModelManager.isGgufHeader(byteArrayOf(0x47, 0x47, 0x55, 0x46, 0x03)))
        assertTrue(LocalModelManager.isZipHeader(byteArrayOf(0x50, 0x4B, 0x03, 0x04)))
        assertTrue(LocalModelManager.isLiteRtModelName("qwen3-0.6b.litertlm"))
        assertFalse(LocalModelManager.isGgufHeader(byteArrayOf(0x50, 0x4B, 0x03, 0x04)))
    }

    @Test
    fun sharedBalloonWithMultipleTextBlocksUsesIndividualTextBounds() {
        val raw = listOf(
            RawDetection(BubbleReadingOrderSorter.CLASS_BUBBLE, 0.96f, 100f, 100f, 500f, 700f),
            RawDetection(BubbleReadingOrderSorter.CLASS_TEXT_BUBBLE, 0.92f, 300f, 140f, 460f, 360f),
            RawDetection(BubbleReadingOrderSorter.CLASS_TEXT_BUBBLE, 0.90f, 140f, 420f, 300f, 650f),
        )

        val sorted = BubbleReadingOrderSorter.filterAndSort(
            detections = raw,
            imageWidth = 1000,
            imageHeight = 1400,
            confidenceThreshold = 0.28f,
            direction = ReadingDirection.MANGA_RTL,
        )

        assertEquals(2, sorted.size)
        assertNull(sorted[0].balloonLeft)
        assertNull(sorted[1].balloonLeft)
        assertFalse(sorted[0].isFreeText)
        assertFalse(sorted[1].isFreeText)
    }

    @Test
    fun cacheSignatureDistinguishesAutoCropAndFillWidthDoesNotSquashHeight() {
        val rawSig = MangaTranslationOrchestrator.cacheSignatureFor("qwen3_0_6b_fast", autoCrop = false)
        val cropSig = MangaTranslationOrchestrator.cacheSignatureFor("qwen3_0_6b_fast", autoCrop = true)
        assertNotEquals(rawSig, cropSig)

        val rect = computeDisplayedImageRect(
            canvasWidth = 1000f,
            canvasHeight = 1200f,
            imageAspectRatio = 0.5f,
            contentScale = ContentScale.FillWidth,
        )
        assertEquals(1000f, rect.width, 0.01f)
        assertEquals(2000f, rect.height, 0.01f)
        assertEquals(-400f, rect.top, 0.01f)
    }

    @Test
    fun overlappingDistinctBalloonsAreNotSuppressedByContainment() {
        val raw = listOf(
            RawDetection(BubbleReadingOrderSorter.CLASS_BUBBLE, 0.96f, 200f, 100f, 700f, 600f),
            RawDetection(BubbleReadingOrderSorter.CLASS_BUBBLE, 0.94f, 520f, 110f, 690f, 270f),
            RawDetection(BubbleReadingOrderSorter.CLASS_TEXT_BUBBLE, 0.93f, 240f, 140f, 660f, 560f),
            RawDetection(BubbleReadingOrderSorter.CLASS_TEXT_BUBBLE, 0.89f, 540f, 130f, 660f, 250f),
        )

        val sorted = BubbleReadingOrderSorter.filterAndSort(
            detections = raw,
            imageWidth = 1000,
            imageHeight = 1400,
            confidenceThreshold = 0.28f,
            direction = ReadingDirection.MANGA_RTL,
        )

        assertEquals(2, sorted.size)
    }

    @Test
    fun overlappingOverlayBubblesSortLargerBehindAndKeepBothTextsVisible() {
        val imageRect = DisplayRect(0f, 0f, 1000f, 1400f)

        val smallFront = TranslatedBubbleBlock(
            id = 1,
            left = 0.52f,
            top = 0.12f,
            right = 0.68f,
            bottom = 0.22f,
            balloonLeft = 0.50f,
            balloonTop = 0.10f,
            balloonRight = 0.70f,
            balloonBottom = 0.24f,
            originalText = "えっ",
            translatedText = "어?",
        )
        val bigBack = TranslatedBubbleBlock(
            id = 2,
            left = 0.20f,
            top = 0.16f,
            right = 0.58f,
            bottom = 0.42f,
            balloonLeft = 0.15f,
            balloonTop = 0.10f,
            balloonRight = 0.65f,
            balloonBottom = 0.48f,
            originalText = "本当に大丈夫？",
            translatedText = "정말 괜찮아?",
        )

        val layouts = resolveBubbleOverlayLayouts(
            blocks = listOf(smallFront, bigBack),
            imageRect = imageRect,
            minBoxW = 44f,
            minBoxH = 26f,
            overlapGapPx = 4f,
        )

        assertEquals(2, layouts.size)
        assertEquals(2, layouts[0].block.id)
        assertEquals(1, layouts[1].block.id)
        assertFalse(rectsIntersect(layouts[0].textRect, layouts[1].fillRect))
        assertFalse(rectsIntersect(layouts[0].textRect, layouts[1].textRect))
        assertTrue(layouts[0].textRect.width >= 44f && layouts[0].textRect.height >= 26f)
        assertTrue(layouts[1].drawBorder)

        val twinA = TranslatedBubbleBlock(
            id = 1,
            left = 0.30f,
            top = 0.50f,
            right = 0.52f,
            bottom = 0.62f,
            originalText = "A",
            translatedText = "첫 번째 말풍선",
        )
        val twinB = TranslatedBubbleBlock(
            id = 2,
            left = 0.34f,
            top = 0.52f,
            right = 0.56f,
            bottom = 0.64f,
            originalText = "B",
            translatedText = "두 번째 말풍선",
        )

        val twinLayouts = resolveBubbleOverlayLayouts(
            blocks = listOf(twinA, twinB),
            imageRect = imageRect,
            minBoxW = 44f,
            minBoxH = 26f,
            overlapGapPx = 4f,
        )

        assertEquals(2, twinLayouts.size)
        assertFalse(rectsIntersect(twinLayouts[0].textRect, twinLayouts[1].fillRect))
        assertFalse(rectsIntersect(twinLayouts[0].textRect, twinLayouts[1].textRect))
        assertTrue(twinLayouts[0].drawBorder && twinLayouts[1].drawBorder)
    }

    @Test
    fun richVisionPromptCodecHandlesGlossaryToneOriginalTextAndAutoCropNoise() {
        val sys = MangaTranslationPromptCodec.buildVisionSystemPrompt(
            tone = TranslationTone.FAITHFUL,
            customPromptSuffix = "효과음도 의역",
            glossary = mapOf("アリス" to "앨리스"),
        )
        assertTrue(sys.contains("literal-faithful"))
        assertTrue(sys.contains("アリス -> 앨리스"))
        assertTrue(sys.contains("효과음도 의역"))

        val richJson = """{"1":{"o":"おはよう","t":"안녕하세요"},"2":"잘 지냈어?"}"""
        val rich = MangaTranslationPromptCodec.parseBatchRichResponse(richJson, listOf(1, 2))
        assertEquals("안녕하세요", rich[1]?.translated)
        assertEquals("おはよう", rich[1]?.original)
        assertEquals("잘 지냈어?", rich[2]?.translated)

        val partialRich = """{"1":{"o":"待って","t":"잠깐만"},"2":{"o":"な"""
        val partialParsed = MangaTranslationPromptCodec.parsePartialRichResponse(partialRich, listOf(1, 2))
        assertEquals("잠깐만", partialParsed[1]?.translated)
        assertEquals("待って", partialParsed[1]?.original)

        val white = 0xFFFAFAFA.toInt()
        val noise = 0xFF884422.toInt()
        val noisyWhiteBorder = intArrayOf(noise, white, white, white, white, white, noise, white)
        assertEquals(white, AutoCropTransformation.detectDominantMarginColor(noisyWhiteBorder))

        val colorfulBorder = intArrayOf(noise, 0xFF228844.toInt(), 0xFF224488.toInt(), noise)
        assertNull(AutoCropTransformation.detectDominantMarginColor(colorfulBorder))

        val comicInfo = ComicInfoParser.parse(
            """
            <ComicInfo>
              <Title>Test &amp; Manga</Title>
              <Writer>AuthorA</Writer>
              <Tags>female:glasses, pure love</Tags>
              <LanguageISO>ko</LanguageISO>
            </ComicInfo>
            """.trimIndent(),
        )
        assertEquals("Test & Manga", comicInfo.title)
        assertEquals("AuthorA", comicInfo.writer)
        assertTrue(comicInfo.tags.any { it.canonical == "artist:authora" })
        assertTrue(comicInfo.tags.any { it.canonical == "female:glasses" })
        assertTrue(comicInfo.tags.any { it.canonical == "language:korean" })
    }

    @Test
    fun detectsTargetLanguageGalleriesOcrLinesAndAiCancellationSignals() {
        assertTrue(GalleryLanguageGuard.isTargetLanguageGallery(listOf(GalleryTag(1L, "language", "korean"))))
        assertTrue(GalleryLanguageGuard.isTargetLanguageGallery(listOf(GalleryTag(2L, "language", "한국어"))))
        assertFalse(GalleryLanguageGuard.isTargetLanguageGallery(listOf(GalleryTag(3L, "language", "japanese"))))
        assertFalse(GalleryLanguageGuard.isTargetLanguageGallery(emptyList()))

        assertTrue(GalleryLanguageGuard.isPredominantlyTargetLanguageText("안녕하세요"))
        assertTrue(GalleryLanguageGuard.isPredominantlyTargetLanguageText("OK! 좋아!"))
        assertFalse(GalleryLanguageGuard.isPredominantlyTargetLanguageText("こんにちは"))
        assertFalse(GalleryLanguageGuard.isPredominantlyTargetLanguageText("Hello world"))

        assertFalse(CharSpotMath.isTranslatableSourceText("이미 한국어야!"))
        assertFalse(CharSpotMath.isTranslatableSourceText("OK! 좋아!"))
        assertTrue(CharSpotMath.isTranslatableSourceText("こんにちは"))
        assertTrue(CharSpotMath.isTranslatableSourceText("Hello!"))

        assertTrue(MangaTranslationPromptCodec.buildSystemPrompt().contains("already_target_language"))
        assertTrue(MangaTranslationPromptCodec.buildVisionSystemPrompt().contains("already_target_language"))

        assertTrue(MangaTranslationPromptCodec.isAlreadyTargetLanguageResponse("""{"already_target_language": true}"""))
        assertTrue(
            MangaTranslationPromptCodec.isAlreadyTargetLanguageResponse(
                "<think>already Korean</think>\n```json\n{\"already_korean\":\"true\"}\n```",
            ),
        )
        assertTrue(MangaTranslationPromptCodec.isAlreadyTargetLanguageResponse("""{"skip_reason":"already_target_language"}"""))
        assertFalse(MangaTranslationPromptCodec.isAlreadyTargetLanguageResponse("""{"1":"안녕"}"""))

        assertTrue(
            MangaTranslationPromptCodec.areParsedOriginalsTargetLanguage(
                mapOf(
                    1 to ParsedBubbleTranslation(translated = "안녕", original = "안녕하세요"),
                    2 to ParsedBubbleTranslation(translated = "좋아", original = "정말 좋아요"),
                ),
            ),
        )
        assertFalse(
            MangaTranslationPromptCodec.areParsedOriginalsTargetLanguage(
                mapOf(
                    1 to ParsedBubbleTranslation(translated = "안녕", original = "こんにちは"),
                ),
            ),
        )
        assertFalse(
            MangaTranslationPromptCodec.areParsedOriginalsTargetLanguage(
                mapOf(
                    1 to ParsedBubbleTranslation(translated = "안녕", original = ""),
                ),
            ),
        )
    }
}
