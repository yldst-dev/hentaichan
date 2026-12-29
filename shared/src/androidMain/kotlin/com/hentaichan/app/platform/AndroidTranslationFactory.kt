package com.hentaichan.app.platform

import com.hentaichan.app.data.translation.CharSpotOcrEngine
import com.hentaichan.app.data.translation.HybridLocalLlmEngine
import com.hentaichan.app.data.translation.LiteRtLmTranslationEngine
import com.hentaichan.app.data.translation.LlamaCppTranslationEngine
import com.hentaichan.app.data.translation.RtDetrBubbleDetector
import com.hentaichan.app.domain.translation.BubbleDetectorEngine
import com.hentaichan.app.domain.translation.LocalLlmEngine
import com.hentaichan.app.domain.translation.MangaOcrEngine

actual object PlatformTranslationFactory {
    actual fun createBubbleDetector(): BubbleDetectorEngine = RtDetrBubbleDetector()
    actual fun createMangaOcr(): MangaOcrEngine = CharSpotOcrEngine()
    actual fun createLocalLlm(environment: PlatformEnvironment): LocalLlmEngine {
        val androidEnv = environment as AndroidPlatformEnvironment
        return HybridLocalLlmEngine(
            liteRtEngine = LiteRtLmTranslationEngine(androidEnv.appContext),
            llamaCppEngine = LlamaCppTranslationEngine(),
        )
    }
}
