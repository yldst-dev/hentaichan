package com.hentaichan.app.data.translation

import com.hentaichan.app.domain.translation.BubbleDetectorEngine
import com.hentaichan.app.domain.translation.LocalLlmEngine
import com.hentaichan.app.domain.translation.MangaOcrEngine
import com.hentaichan.app.domain.translation.VisionBubbleTranslator
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class TranslationModule {

    @Binds
    @Singleton
    abstract fun bindBubbleDetectorEngine(impl: RtDetrBubbleDetector): BubbleDetectorEngine

    @Binds
    @Singleton
    abstract fun bindMangaOcrEngine(impl: CharSpotOcrEngine): MangaOcrEngine

    @Binds
    @Singleton
    abstract fun bindLocalLlmEngine(impl: HybridLocalLlmEngine): LocalLlmEngine

    @Binds
    @Singleton
    abstract fun bindVisionBubbleTranslator(impl: CodexGatewayTranslator): VisionBubbleTranslator
}
