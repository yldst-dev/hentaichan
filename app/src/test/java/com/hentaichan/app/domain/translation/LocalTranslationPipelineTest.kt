package com.hentaichan.app.domain.translation

import com.hentaichan.app.data.translation.LocalModelManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
}
