package com.hentaichan.app.domain.search

import com.hentaichan.app.data.remote.adapter.TagDictionaryParser
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TagTranslationTest {

    private val parser = TagDictionaryParser(Json { ignoreUnknownKeys = true })

    @Test
    fun seedDictionaryLoadsCompletelyWithCleanKoreanLabels() {
        val seedFile = File("src/desktopMain/resources/assets/tag_dictionary_seed.json")
        assertTrue(seedFile.exists())

        val entries = parser.parseSeedJson(seedFile.readText(Charsets.UTF_8))
        assertTrue(entries.size >= 1400)
        assertTrue(entries.all { it.koName.isNotBlank() && '_' !in it.koName })

        val byCanonical = entries.associateBy { it.canonical }
        assertEquals("거유", byCanonical["female:big_breasts"]?.koName)
        assertEquals("질내사정", byCanonical["female:nakadashi"]?.koName)
        assertEquals("픽시컷", byCanonical["female:pixie_cut"]?.koName)
        assertEquals("단독 여성", byCanonical["female:sole_female"]?.koName)
        assertEquals("한국어", byCanonical["language:korean"]?.koName)
        assertEquals("교실", byCanonical["location:classroom"]?.koName)
        assertEquals("블루 아카이브", byCanonical["parody:blue_archive"]?.koName)
    }

    @Test
    fun fallbackTranslatorHandlesNonKhentaiAndCompoundTags() {
        assertEquals("은발", TagFallbackTranslator.translateCanonical("female:silver_hair"))
        assertEquals("붉은 수영복", TagFallbackTranslator.translateCanonical("female:red_swimsuit"))
        assertEquals("고양이 귀", TagFallbackTranslator.translateCanonical("female:cat_ears"))
        assertEquals("다크 엘프", TagFallbackTranslator.translateCanonical("male:dark_elf"))
        assertEquals("수영장", TagFallbackTranslator.translateCanonical("location:swimming_pool"))
        assertEquals("마이크로 비키니", TagFallbackTranslator.translateCanonical("female:micro_bikini"))
        assertEquals("단독 여성", TagFallbackTranslator.translateCanonical("female:sole_female"))
        assertEquals("젖은 교복", TagFallbackTranslator.translateCanonical("female:wet_school_uniform"))
        assertEquals("여성 전용", TagFallbackTranslator.translateCanonical("mixed:female_only"))
        assertEquals("일상", TagFallbackTranslator.translateCanonical("other:slice_of_life"))
        assertEquals("프랑스어", TagFallbackTranslator.translateCanonical("language:french"))
        assertEquals("오리지널", TagFallbackTranslator.translateCanonical("parody:original"))
    }

    @Test
    fun fallbackTranslatorPreservesProperNounNamespaces() {
        assertNull(TagFallbackTranslator.translateCanonical("artist:black_cat"))
        assertNull(TagFallbackTranslator.translateCanonical("group:red_apple"))
        assertNull(TagFallbackTranslator.translateCanonical("character:white_queen"))
        assertNull(TagFallbackTranslator.translateCanonical("cosplayer:silver_fox"))
    }
}
