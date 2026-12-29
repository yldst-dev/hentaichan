package com.hentaichan.app.platform

import com.hentaichan.app.domain.translation.BubbleDetectorEngine
import com.hentaichan.app.domain.translation.LocalLlmEngine
import com.hentaichan.app.domain.translation.MangaOcrEngine

expect object PlatformTranslationFactory {
    fun createBubbleDetector(): BubbleDetectorEngine
    fun createMangaOcr(): MangaOcrEngine
    fun createLocalLlm(environment: PlatformEnvironment): LocalLlmEngine
}
