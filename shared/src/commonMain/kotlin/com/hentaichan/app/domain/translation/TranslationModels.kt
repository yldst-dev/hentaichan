package com.hentaichan.app.domain.translation

import com.hentaichan.app.domain.model.GalleryTag
import kotlinx.serialization.Serializable

class AlreadyInTargetLanguageException(
    message: String = "이미 한국어 작품이어서 번역을 취소했습니다.",
) : Exception(message)

object GalleryLanguageGuard {
    private val KOREAN_TAG_NAMES = setOf("korean", "ko", "kor", "한국어")

    fun isTargetLanguageGallery(tags: List<GalleryTag>): Boolean {
        return tags.any {
            it.namespace.equals("language", ignoreCase = true) &&
                it.name.trim().lowercase() in KOREAN_TAG_NAMES
        }
    }

    fun isPredominantlyTargetLanguageText(text: String): Boolean {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return false
        var hangul = 0
        var foreign = 0
        for (ch in cleaned) {
            val code = ch.code
            when {
                code in 0xAC00..0xD7A3 || code in 0x1100..0x11FF || code in 0x3130..0x318F -> hangul++
                code in 0x3040..0x309F || code in 0x30A0..0x30FF || code in 0xFF66..0xFF9F -> foreign++
                code in 0x4E00..0x9FFF || code in 0x3400..0x4DBF -> foreign++
                ch in 'A'..'Z' || ch in 'a'..'z' -> foreign++
            }
        }
        if (hangul == 0) return false
        if (foreign == 0) return true
        return hangul >= 2 && hangul * 2 >= (hangul + foreign)
    }
}

enum class TranslationBackendMode(val shortLabel: String) {
    LOCAL_ON_DEVICE("로컬 온디바이스"),
    CODEX_GATEWAY("비전 API"),
}

enum class CodexWireApi(val shortLabel: String) {
    RESPONSES("Responses API"),
    CHAT_COMPLETIONS("Chat Completions"),
}

enum class HardwareAccelerationMode(val shortLabel: String) {
    AUTO("자동"),
    NPU("NPU"),
    GPU("GPU"),
    CPU("CPU"),
}

enum class TranslationTone(val label: String, val promptInstruction: String) {
    NATURAL("자연스러운 구어체", "concise, natural colloquial Korean matching tone, register, exclamations, and SFX"),
    FAITHFUL("원문 충실", "accurate, literal-faithful Korean preserving exact nuances, honorifics, and exclamations"),
    CASUAL("직설 · 반말 위주", "direct, punchy informal Korean dialogue without stiff honorifics unless clearly formal"),
    LITERARY("서사 · 깔끔체", "clean, polished literary Korean suitable for narration and dialogue"),
}

enum class OverlayFontStyle(val label: String) {
    DEFAULT_SANS("고딕 (기본)"),
    BOLD_COMIC("굵은 만화체"),
    SERIF("명조체"),
    CLEAN_THIN("얇은 고딕"),
}

enum class LocalModelProfile(
    val displayName: String,
    val description: String,
    val fileName: String,
    val downloadUrl: String,
    val expectedBytes: Long,
    val sha256: String,
    val isLiteRtModel: Boolean,
) {
    QWEN3_0_6B_FAST(
        displayName = "초고속 0.6B",
        description = "LiteRT GPU·YNNPACK · 328MB · 최고 속도 (~1초/페이지)",
        fileName = "qwen3-0.6b-int4.litertlm",
        downloadUrl = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm",
        expectedBytes = 343_490_560L,
        sha256 = "bf1aba9ce8d963124407353c6aa4cbf72eba78db21ae133de983eac672ce83e0",
        isLiteRtModel = true,
    ),
    QWEN3_1_7B_BALANCED(
        displayName = "균형 1.7B",
        description = "LiteRT GPU·YNNPACK · 932MB · 속도·정확도 균형 (~2초/페이지)",
        fileName = "qwen3-1.7b-int4.litertlm",
        downloadUrl = "https://huggingface.co/litert-community/Qwen3-1.7B/resolve/main/Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm",
        expectedBytes = 977_184_032L,
        sha256 = "2a72330b504a6596d53a2c00923c57173b10f1b83e6a541213ffec08d1fc5de8",
        isLiteRtModel = true,
    ),
    NPU_NATIVE(
        displayName = "NPU 전용",
        description = "기기 SoC 맞춤 AOT NPU 모델 자동 선택 (미지원 SoC는 LiteRT GPU 고속 모델 적용)",
        fileName = "qwen3-0.6b-int4.litertlm",
        downloadUrl = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm",
        expectedBytes = 343_490_560L,
        sha256 = "bf1aba9ce8d963124407353c6aa4cbf72eba78db21ae133de983eac672ce83e0",
        isLiteRtModel = true,
    ),
    CUSTOM_LOCAL(
        displayName = "직접 지정",
        description = "기기에서 .litertlm(NPU·GPU) 또는 .gguf(CPU) 모델 파일을 직접 불러옵니다.",
        fileName = "custom-translator.litertlm",
        downloadUrl = "",
        expectedBytes = 0L,
        sha256 = "",
        isLiteRtModel = true,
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

    fun llmArtifactFor(
        profile: LocalModelProfile,
        socFamily: NpuSocFamily = NpuSocFamily.GENERIC_ARM64,
    ): TranslationModelArtifact? {
        if (profile == LocalModelProfile.CUSTOM_LOCAL) return null
        if (profile == LocalModelProfile.NPU_NATIVE) {
            DeviceAcceleratorDetector.npuArtifactFor(socFamily)?.let { return it }
        }
        return TranslationModelArtifact(
            id = "llm_${profile.name.lowercase()}",
            label = "번역 모델 (${profile.displayName})",
            fileName = profile.fileName,
            downloadUrl = profile.downloadUrl,
            expectedBytes = profile.expectedBytes,
            sha256 = profile.sha256,
        )
    }

    fun requiredArtifactsFor(
        profile: LocalModelProfile,
        socFamily: NpuSocFamily = NpuSocFamily.GENERIC_ARM64,
    ): List<TranslationModelArtifact> {
        val llm = llmArtifactFor(profile, socFamily)
        return if (llm != null) coreVisionArtifacts() + llm else coreVisionArtifacts()
    }

    fun requiredArtifactsFor(
        settings: LocalTranslationSettings,
        socFamily: NpuSocFamily = NpuSocFamily.GENERIC_ARM64,
    ): List<TranslationModelArtifact> {
        return when (settings.backendMode) {
            TranslationBackendMode.CODEX_GATEWAY -> listOf(DETECTOR)
            TranslationBackendMode.LOCAL_ON_DEVICE -> requiredArtifactsFor(settings.selectedProfile, socFamily)
        }
    }

    fun totalDownloadBytes(
        profile: LocalModelProfile,
        socFamily: NpuSocFamily = NpuSocFamily.GENERIC_ARM64,
    ): Long {
        return requiredArtifactsFor(profile, socFamily).sumOf { it.expectedBytes }
    }
}

data class LocalTranslationSettings(
    val backendMode: TranslationBackendMode = TranslationBackendMode.LOCAL_ON_DEVICE,
    val selectedProfile: LocalModelProfile = LocalModelProfile.QWEN3_0_6B_FAST,
    val accelerationMode: HardwareAccelerationMode = HardwareAccelerationMode.AUTO,
    val customModelDisplayName: String = "",
    val customModelFileName: String = "",
    val autoPrefetchNextPages: Boolean = true,
    val confidenceThreshold: Float = 0.28f,
    val threadCount: Int = 4,
    val codexGatewaySource: CodexGatewaySource = CodexGatewaySource.EMBEDDED,
    val codexGatewayUrl: String = "",
    val codexApiKey: String = "",
    val codexModel: String = DEFAULT_CODEX_MODEL,
    val codexWireApi: CodexWireApi = CodexWireApi.RESPONSES,
    val codexOAuthSignedIn: Boolean = false,
    val codexOAuthEmail: String = "",
    val openRouterApiKey: String = "",
    val openRouterModel: String = DEFAULT_OPENROUTER_MODEL,
    val translationTone: TranslationTone = TranslationTone.NATURAL,
    val customPromptSuffix: String = "",
    val autoTranslateNonKorean: Boolean = false,
    val overlayFontStyle: OverlayFontStyle = OverlayFontStyle.DEFAULT_SANS,
    val overlayFontScale: Float = 1.0f,
    val overlayStrokeWidth: Float = 0f,
    val overlayOpacity: Float = 0.96f,
    val overlayEllipticalMask: Boolean = true,
) {
    val activeVisionModel: String
        get() = when (codexGatewaySource) {
            CodexGatewaySource.OPENROUTER -> openRouterModel
            CodexGatewaySource.EMBEDDED, CodexGatewaySource.EXTERNAL -> codexModel
        }

    val hasValidCodexConfig: Boolean
        get() = when (codexGatewaySource) {
            CodexGatewaySource.EMBEDDED -> codexOAuthSignedIn && codexModel.trim().isNotEmpty()
            CodexGatewaySource.OPENROUTER ->
                openRouterApiKey.trim().isNotEmpty() && openRouterModel.trim().isNotEmpty()
            CodexGatewaySource.EXTERNAL -> {
                val trimmed = codexGatewayUrl.trim()
                (trimmed.startsWith("http://") || trimmed.startsWith("https://")) &&
                    trimmed.length > 10 &&
                    codexModel.trim().isNotEmpty()
            }
        }

    fun modelSignature(socFamily: NpuSocFamily = NpuSocFamily.GENERIC_ARM64): String {
        val confTag = (confidenceThreshold * 100f).toInt()
        val toneTag = translationTone.name.lowercase()
        val promptHash = customPromptSuffix.trim().takeIf { it.isNotEmpty() }?.hashCode() ?: 0
        val suffix = ":c$confTag:$toneTag:$promptHash"
        if (backendMode == TranslationBackendMode.CODEX_GATEWAY) {
            return when (codexGatewaySource) {
                CodexGatewaySource.OPENROUTER -> {
                    val normalizedModel = openRouterModel.trim().lowercase().ifBlank { DEFAULT_OPENROUTER_MODEL }
                    "openrouter_vision:$normalizedModel$suffix"
                }
                CodexGatewaySource.EMBEDDED, CodexGatewaySource.EXTERNAL -> {
                    val normalizedModel = codexModel.trim().lowercase().ifBlank { DEFAULT_CODEX_MODEL }
                    "codex_vision:$normalizedModel$suffix"
                }
            }
        }
        val base = when (selectedProfile) {
            LocalModelProfile.CUSTOM_LOCAL ->
                "custom:${customModelDisplayName.ifBlank { "local" }}"
            LocalModelProfile.NPU_NATIVE ->
                "npu:${DeviceAcceleratorDetector.npuArtifactFor(socFamily)?.id ?: "qwen3_0_6b"}"
            else -> selectedProfile.name.lowercase()
        }
        return "$base$suffix"
    }

    companion object {
        const val DEFAULT_CODEX_MODEL = "gpt-5.4-mini"
        const val DEFAULT_OPENROUTER_MODEL = "google/gemini-2.5-flash"
        val CODEX_MODEL_PRESETS = listOf(
            "gpt-5.4-mini",
            "gpt-5.4",
            "gpt-5.3-codex",
            "gpt-5-mini",
        )
    }
}

sealed interface ModelInstallStatus {
    data class NotInstalled(
        val missingBytes: Long,
        val missingCustomModel: Boolean = false,
        val missingGatewayConfig: Boolean = false,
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
        val activeBackendHint: String = "",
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

data class LlmTranslationOutput(
    val text: String,
    val activeBackendLabel: String,
)

data class PageTranslationResult(
    val galleryId: Long,
    val pageIndex: Int,
    val modelSignature: String,
    val blocks: List<TranslatedBubbleBlock>,
    val elapsedMs: Long,
    val fromCache: Boolean,
    val activeBackendLabel: String = "",
)

sealed interface PageTranslationStatus {
    data object Idle : PageTranslationStatus
    data object Queued : PageTranslationStatus
    data class Running(
        val stageLabel: String,
        val partialBlocks: List<TranslatedBubbleBlock> = emptyList(),
    ) : PageTranslationStatus
    data class Completed(val result: PageTranslationResult) : PageTranslationStatus
    data class Failed(val message: String) : PageTranslationStatus
}
