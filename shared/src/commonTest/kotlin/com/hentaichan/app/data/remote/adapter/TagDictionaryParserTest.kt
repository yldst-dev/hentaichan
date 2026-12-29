package com.hentaichan.app.data.remote.adapter

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class TagDictionaryParserTest {

    private val parser = TagDictionaryParser(Json { ignoreUnknownKeys = true })

    @Test
    fun parsesLocalizedTagsJsAndMergesKoreanAndChineseEntries() {
        val sampleJs = """
            const localizedTags = {
            "ko": [
            ["other:full_color","풀컬러"],
            ["female:glasses","안경"]
            ],
            "zh": [
            ["other:full_color","全彩"],
            ["other:webtoon","条漫"]
            ]
            };
        """.trimIndent()

        val entries = parser.parseLocalizedTagsJs(sampleJs).associateBy { it.canonical }
        assertEquals(3, entries.size)

        val fullColor = requireNotNull(entries["other:full_color"])
        assertEquals("other", fullColor.namespace)
        assertEquals("full_color", fullColor.enName)
        assertEquals("풀컬러", fullColor.koName)
        assertEquals("全彩", fullColor.zhName)

        val glasses = requireNotNull(entries["female:glasses"])
        assertEquals("안경", glasses.koName)
        assertEquals("", glasses.zhName)

        val webtoon = requireNotNull(entries["other:webtoon"])
        assertEquals("条漫", webtoon.zhName)
    }

    @Test
    fun cleansUnderscoresAndIgnoresTrailingScriptArrays() {
        val sampleJs = """
            const localizedTags = {
            "ko": [
            ["female:sole_female","단독_여성"]
            ],
            "zh": [
            ["female:sole_female","单女主"]
            ]
            };
            const komiIds = [["fake:should_ignore","ignored"]];
        """.trimIndent()

        val entries = parser.parseLocalizedTagsJs(sampleJs).associateBy { it.canonical }
        assertEquals(1, entries.size)
        val soleFemale = requireNotNull(entries["female:sole_female"])
        assertEquals("단독 여성", soleFemale.koName)
        assertEquals("单女主", soleFemale.zhName)
    }
}
