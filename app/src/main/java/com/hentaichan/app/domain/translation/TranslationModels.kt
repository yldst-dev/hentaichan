package com.hentaichan.app.domain.translation

import kotlinx.serialization.Serializable

enum class LocalModelProfile(
    val displayName: String,
    val description: String,
    val fileName: String,
    val downloadUrl: String,
    val expectedBytes: Long,
    val sha256: String,
) {
    QWEN3_1_7B(
        displayName = "Qwen3 1.7B",
        description = "빠른 속도 · 1.0GB (RAM 8GB 이상 권장)",
        fileName = "qwen3-1.7b-q4_k_m.gguf",
        downloadUrl = "https://huggingface.co/unsloth/Qwen3-1.7B-GGUF/resolve/main/Qwen3-1.7B-Q4_K_M.gguf",
        expectedBytes = 1_107_409_472L,
        sha256 = "b139949c5bd74937ad8ed8c8cf3d9ffb1e99c866c823204dc42c0d91fa181897",
    ),
    QWEN3_4B(
        displayName = "Qwen3 4B",
        description = "높은 정확도 · 2.3GB (RAM 12GB 이상 권장)",
        fileName = "qwen3-4b-q4_k_m.gguf",
        downloadUrl = "https://huggingface.co/Qwen/Qwen3-4B-GGUF/resolve/main/Qwen3-4B-Q4_K_M.gguf",
        expectedBytes = 2_497_280_256L,
        sha256 = "7485fe6f11af29433bc51cab58009521f205840f5b4ae3a32fa7f92e8534fdf5",
    ),
    CUSTOM_GGUF(
        displayName = "직접 지정",
        description = "기기에서 GGUF 모델 파일을 직접 불러옵니다.",
        fileName = "custom-translator.gguf",
        downloadUrl = "",
        expectedBytes = 0L,
        sha256 = "",
    ),
}

data class TranslationModelArtifact(
    val id: String,
    val label: String,
    val fileName: String,
    val downloadUrl: String,
    val expectedBytes: Long,
    val sha256: String,
)

object LocalTranslationCatalog {
    val DETECTOR = TranslationModelArtifact(
        id = "detector_rtdetr_v4_s_int8",
        label = "말풍선 탐지 (RT-DETR INT8)",
        fileName = "detector-v4-s_int8.onnx",
        downloadUrl = "https://huggingface.co/ogkalu/comic-text-and-bubble-detector/resolve/main/detector-v4-s_int8.onnx",
        expectedBytes = 11_120_765L,
        sha256 = "5fe9e4f576e49d4e7e8b0e029d6d3cdc252abd4694113e1cae120e62c931ea79",
    )

    val OCR_MODEL = TranslationModelArtifact(
        id = "ocr_charspot_small_q8_fast",
        label = "만화 문자 인식 (CharSpot INT8)",
        fileName = "charspot-small-q8-fast.onnx",
        downloadUrl = "https://huggingface.co/muscgab/manga-ocr-charspot-small/resolve/main/model_q8_fast.onnx",
        expectedBytes = 13_126_147L,
        sha256 = "5243890307a9657917bffb42a8151f2c8ab5d4a0114834bb4deeecc2f01e7d32",
    )

    val OCR_VOCAB = TranslationModelArtifact(
        id = "ocr_charspot_small_vocab",
        label = "문자 인식 사전",
        fileName = "charspot-small-vocab.json",
        downloadUrl = "https://huggingface.co/muscgab/manga-ocr-charspot-small/resolve/main/vocab.json",
        expectedBytes = 62_244L,
        sha256 = "9f72fc7852b1432bcb61b3b94b2e4cd8abef52b01e9051550a6a3070e2b314d5",
    )

    fun coreVisionArtifacts(): List<TranslationModelArtifact> = listOf(
        DETECTOR,
        OCR_MODEL,
        OCR_VOCAB,
    )

    fun llmArtifactFor(profile: LocalModelProfile): TranslationModelArtifact? {
        if (profile == LocalModelProfile.CUSTOM_GGUF) return null
        return TranslationModelArtifact(
            id = "llm_${profile.name.lowercase()}",
            label = "번역 모델 (${profile.displayName})",
            fileName = profile.fileName,
            downloadUrl = profile.downloadUrl,
            expectedBytes = profile.expectedBytes,
            sha256 = profile.sha256,
        )
    }

    fun requiredArtifactsFor(profile: LocalModelProfile): List<TranslationModelArtifact> {
        val llm = llmArtifactFor(profile)
        return if (llm != null) coreVisionArtifacts() + llm else coreVisionArtifacts()
    }

    fun totalDownloadBytes(profile: LocalModelProfile): Long {
        return requiredArtifactsFor(profile).sumOf { it.expectedBytes }
    }
}

data class LocalTranslationSettings(
    val selectedProfile: LocalModelProfile = LocalModelProfile.QWEN3_1_7B,
    val customModelDisplayName: String = "",
    val autoPrefetchNextPages: Boolean = true,
    val confidenceThreshold: Float = 0.28f,
    val threadCount: Int = 4,
) {
    fun modelSignature(): String {
        return when (selectedProfile) {
            LocalModelProfile.CUSTOM_GGUF ->
                "custom:${customModelDisplayName.ifBlank { "local" }}"
            else -> selectedProfile.name.lowercase()
        }
    }
}

sealed interface ModelInstallStatus {
    data class NotInstalled(
        val missingBytes: Long,
        val missingCustomModel: Boolean = false,
    ) : ModelInstallStatus

    data class Downloading(
        val currentLabel: String,
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : ModelInstallStatus {
        val progress: Float
            get() = if (totalBytes > 0L) {
                (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
    }

    data class Ready(
        val installedBytes: Long,
        val profile: LocalModelProfile,
        val customModelName: String = "",
    ) : ModelInstallStatus

    data class Error(
        val message: String,
    ) : ModelInstallStatus
}

data class RawDetection(
    val classId: Long,
    val confidence: Float,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

data class DetectedBubble(
    val id: Int,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val confidence: Float,
    val isFreeText: Boolean,
    val balloonLeft: Float? = null,
    val balloonTop: Float? = null,
    val balloonRight: Float? = null,
    val balloonBottom: Float? = null,
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
}

@Serializable
data class TranslatedBubbleBlock(
    val id: Int,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val balloonLeft: Float? = null,
    val balloonTop: Float? = null,
    val balloonRight: Float? = null,
    val balloonBottom: Float? = null,
    val isFreeText: Boolean = false,
    val originalText: String,
    val translatedText: String,
    val backgroundColorArgb: Int = 0xFFFFFFFF.toInt(),
    val textColorArgb: Int = 0xFF111111.toInt(),
) {
    val renderLeft: Float get() = balloonLeft ?: left
    val renderTop: Float get() = balloonTop ?: top
    val renderRight: Float get() = balloonRight ?: right
    val renderBottom: Float get() = balloonBottom ?: bottom
}

data class PageTranslationResult(
    val galleryId: Long,
    val pageIndex: Int,
    val modelSignature: String,
    val blocks: List<TranslatedBubbleBlock>,
    val elapsedMs: Long,
    val fromCache: Boolean,
)

sealed interface PageTranslationStatus {
    data object Idle : PageTranslationStatus
    data object Queued : PageTranslationStatus
    data class Running(val stageLabel: String) : PageTranslationStatus
    data class Completed(val result: PageTranslationResult) : PageTranslationStatus
    data class Failed(val message: String) : PageTranslationStatus
}
