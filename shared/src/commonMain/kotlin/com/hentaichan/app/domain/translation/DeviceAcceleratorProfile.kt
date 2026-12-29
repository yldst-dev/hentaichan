package com.hentaichan.app.domain.translation

enum class NpuSocFamily(val displayLabel: String) {
    GOOGLE_TENSOR_G3("Google Tensor G3 NPU"),
    GOOGLE_TENSOR_G4("Google Tensor G4 NPU"),
    GOOGLE_TENSOR_G5("Google Tensor G5 NPU"),
    GOOGLE_TENSOR_G6("Google Tensor G6 NPU"),
    MEDIATEK_MT6993("MediaTek Dimensity 9500 NPU"),
    QUALCOMM_SNAPDRAGON("Qualcomm Snapdragon (Adreno GPU · NNAPI)"),
    SAMSUNG_EXYNOS("Samsung Exynos (GPU · NNAPI)"),
    MEDIATEK_OTHER("MediaTek Dimensity (GPU · NNAPI)"),
    APPLE_SILICON("Apple Silicon (CoreML · Metal)"),
    DESKTOP_CPU("Desktop CPU"),
    GENERIC_ARM64("ARM64 (GPU · YNNPACK CPU)"),
}

data class DeviceAcceleratorInfo(
    val socRaw: String,
    val socFamily: NpuSocFamily,
    val hasDedicatedAotNpuModel: Boolean,
    val recommendedLabel: String,
)

object DeviceAcceleratorDetector {

    fun detect(
        socModel: String,
        hardware: String,
        deviceModel: String,
    ): DeviceAcceleratorInfo {
        val combined = "$socModel $hardware $deviceModel".lowercase()
        val raw = socModel.ifBlank { hardware.ifBlank { deviceModel } }.ifBlank { "ARM64" }

        val family = when {
            "tensor g6" in combined || "laguna" in combined -> NpuSocFamily.GOOGLE_TENSOR_G6
            "tensor g5" in combined || "lga" in combined || "pixel 10" in combined -> NpuSocFamily.GOOGLE_TENSOR_G5
            "tensor g4" in combined || "zuma pro" in combined || "pixel 9" in combined -> NpuSocFamily.GOOGLE_TENSOR_G4
            "tensor g3" in combined || "zuma" in combined || "pixel 8" in combined -> NpuSocFamily.GOOGLE_TENSOR_G3
            "mt6993" in combined || "dimensity 9500" in combined -> NpuSocFamily.MEDIATEK_MT6993
            "sm8" in combined || "sm7" in combined || "qcom" in combined || "snapdragon" in combined ->
                NpuSocFamily.QUALCOMM_SNAPDRAGON
            "exynos" in combined || "s5e" in combined -> NpuSocFamily.SAMSUNG_EXYNOS
            "mt6" in combined || "dimensity" in combined || "mediatek" in combined -> NpuSocFamily.MEDIATEK_OTHER
            else -> NpuSocFamily.GENERIC_ARM64
        }

        val hasAotNpu = family in setOf(
            NpuSocFamily.GOOGLE_TENSOR_G3,
            NpuSocFamily.GOOGLE_TENSOR_G4,
            NpuSocFamily.GOOGLE_TENSOR_G5,
            NpuSocFamily.GOOGLE_TENSOR_G6,
            NpuSocFamily.MEDIATEK_MT6993,
        )

        val recommended = when {
            hasAotNpu -> "NPU 전용 AOT + NNAPI"
            family == NpuSocFamily.QUALCOMM_SNAPDRAGON ||
                family == NpuSocFamily.SAMSUNG_EXYNOS ||
                family == NpuSocFamily.MEDIATEK_OTHER -> "GPU OpenCL + NNAPI NPU"
            else -> "GPU · YNNPACK CPU"
        }

        return DeviceAcceleratorInfo(
            socRaw = raw,
            socFamily = family,
            hasDedicatedAotNpuModel = hasAotNpu,
            recommendedLabel = recommended,
        )
    }

    fun npuArtifactFor(family: NpuSocFamily): TranslationModelArtifact? = when (family) {
        NpuSocFamily.GOOGLE_TENSOR_G3 -> TranslationModelArtifact(
            id = "npu_gemma3_1b_tensor_g3",
            label = "Tensor G3 NPU (Gemma3 1B)",
            fileName = "gemma3-1b-tensor-g3-npu.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/Gemma3-1B-IT-Tensor-NPU/resolve/main/Gemma3-1B-IT_w4a16_int8kv_aot_ekv4096_G3.litertlm",
            expectedBytes = 755_596_688L,
            sha256 = "c585ec1a4ce82b467f9cbdd1efe96c73114e5f6c5da36bbb2781d895b48c5823",
        )
        NpuSocFamily.GOOGLE_TENSOR_G4 -> TranslationModelArtifact(
            id = "npu_gemma3_1b_tensor_g4",
            label = "Tensor G4 NPU (Gemma3 1B)",
            fileName = "gemma3-1b-tensor-g4-npu.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/Gemma3-1B-IT-Tensor-NPU/resolve/main/Gemma3-1B-IT_w4a16_int8kv_aot_ekv4096_G4.litertlm",
            expectedBytes = 755_596_688L,
            sha256 = "4d2c9205685913e0be804c9e6147016af89f1e4414f21c65d457df66f4c02658",
        )
        NpuSocFamily.GOOGLE_TENSOR_G5 -> TranslationModelArtifact(
            id = "npu_gemma3_1b_tensor_g5",
            label = "Tensor G5 NPU (Gemma3 1B)",
            fileName = "gemma3-1b-tensor-g5-npu.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/Gemma3-1B-IT-Tensor-NPU/resolve/main/Gemma3-1B-IT_w4a16_int8kv_aot_ekv4096_G5.litertlm",
            expectedBytes = 1_036_926_352L,
            sha256 = "543d82d9eaf6ccc6f7c532aa18ec70c8ac125aff5036eb277098d54f6d357155",
        )
        NpuSocFamily.GOOGLE_TENSOR_G6 -> TranslationModelArtifact(
            id = "npu_gemma3_1b_tensor_g6",
            label = "Tensor G6 NPU (Gemma3 1B)",
            fileName = "gemma3-1b-tensor-g6-npu.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/Gemma3-1B-IT-Tensor-NPU/resolve/main/Gemma3-1B-IT_w4a16_int8kv_aot_ekv4096_G6.litertlm",
            expectedBytes = 1_062_256_016L,
            sha256 = "ef918ccc7995fca7c51850c5cf8bfac6202fd75416f53b2834a51c9e08169389",
        )
        NpuSocFamily.MEDIATEK_MT6993 -> TranslationModelArtifact(
            id = "npu_qwen3_0_6b_mt6993",
            label = "Dimensity 9500 NPU (Qwen3 0.6B)",
            fileName = "qwen3-0.6b-mt6993-npu.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B.mediatek.mt6993.litertlm",
            expectedBytes = 1_202_913_280L,
            sha256 = "cc87c8a3df6eb680266a385c22fc3e867824495ff676583716ebe77e6ddd6c97",
        )
        else -> null
    }
}
