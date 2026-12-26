package com.hentaichan.app.presentation.common

import com.hentaichan.app.domain.model.GalleryCategory
import com.hentaichan.app.domain.model.LanguageTagPreset
import com.hentaichan.app.domain.model.SavedExploreQueryCodec
import com.hentaichan.app.domain.model.SearchSort
import com.hentaichan.app.domain.search.TagChipState
import com.hentaichan.app.domain.search.TagFilterChip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExploreQueryPersistenceTest {

    @Test
    fun roundTripPreservesCategoriesTagsFiltersAndSort() {
        val original = ExploreQueryState(
            categories = setOf(GalleryCategory.DOUJINSHI, GalleryCategory.MANGA, GalleryCategory.ARTIST_CG),
            tagChips = listOf(
                TagFilterChip("language:korean", TagChipState.INCLUDE, "한국어"),
                TagFilterChip("language:translated", TagChipState.INCLUDE, "번역"),
                TagFilterChip("female:glasses", TagChipState.INCLUDE, "안경"),
                TagFilterChip("male:netorare", TagChipState.EXCLUDE, "네토라레"),
            ),
            freeText = "starlight",
            uploader = "sample_uploader",
            minViews = 100L,
            maxViews = 50000L,
            minRating = 350,
            maxRating = 500,
            minPages = 20,
            maxPages = 200,
            startDateEpochSeconds = 1700000000L,
            endDateEpochSeconds = 1790000000L,
            sort = SearchSort.POPULAR,
            revision = 7L,
        )

        val encoded = SavedExploreQueryCodec.encode(original.toSavedExploreQuery())
        val restored = SavedExploreQueryCodec.decodeOrNull(encoded)!!.toExploreQueryState()

        assertEquals(original.categories, restored.categories)
        assertEquals(original.tagChips, restored.tagChips)
        assertEquals(original.freeText, restored.freeText)
        assertEquals(original.uploader, restored.uploader)
        assertEquals(original.minViews, restored.minViews)
        assertEquals(original.maxViews, restored.maxViews)
        assertEquals(original.minRating, restored.minRating)
        assertEquals(original.maxRating, restored.maxRating)
        assertEquals(original.minPages, restored.minPages)
        assertEquals(original.maxPages, restored.maxPages)
        assertEquals(original.startDateEpochSeconds, restored.startDateEpochSeconds)
        assertEquals(original.endDateEpochSeconds, restored.endDateEpochSeconds)
        assertEquals(original.sort, restored.sort)
    }

    @Test
    fun corruptedOrEmptyPayloadReturnsNullSafely() {
        assertNull(SavedExploreQueryCodec.decodeOrNull(null))
        assertNull(SavedExploreQueryCodec.decodeOrNull("   "))
        assertNull(SavedExploreQueryCodec.decodeOrNull("{broken_json"))
    }

    @Test
    fun unknownCategoriesAndSortFallBackSafely() {
        val raw = """
            {
              "categoryIds": [999, -1],
              "tagChips": [
                {"canonical": "language:korean", "state": "UNKNOWN_STATE", "displayLabel": ""},
                {"canonical": "  ", "state": "INCLUDE", "displayLabel": "blank"}
              ],
              "sortName": "NON_EXISTENT_SORT"
            }
        """.trimIndent()

        val restored = SavedExploreQueryCodec.decodeOrNull(raw)!!.toExploreQueryState()

        assertEquals(GalleryCategory.DEFAULT_SELECTED, restored.categories)
        assertEquals(SearchSort.ID_DESC, restored.sort)
        assertEquals(1, restored.tagChips.size)
        assertEquals("language:korean", restored.tagChips.first().canonical)
        assertEquals(TagChipState.INCLUDE, restored.tagChips.first().state)
        assertEquals("한국어", restored.tagChips.first().displayLabel)
    }

    @Test
    fun languagePresetTogglesPrimaryMutuallyExclusivelyAndCombinesModifiers() {
        val base = ExploreQueryState(
            tagChips = listOf(
                TagFilterChip("female:glasses", TagChipState.INCLUDE, "안경"),
                TagFilterChip("language:chinese", TagChipState.EXCLUDE, "중국어"),
            ),
        )

        val korean = base.withLanguagePreset(LanguageTagPreset.KOREAN)
        assertEquals(setOf(LanguageTagPreset.KOREAN), korean.activeLanguagePresets)
        assertTrue(korean.tagChips.any { it.canonical == "female:glasses" })
        assertTrue(korean.tagChips.any { it.canonical == "language:chinese" && it.state == TagChipState.EXCLUDE })

        val koreanTranslated = korean.withLanguagePreset(LanguageTagPreset.TRANSLATED)
        assertEquals(
            setOf(LanguageTagPreset.KOREAN, LanguageTagPreset.TRANSLATED),
            koreanTranslated.activeLanguagePresets,
        )

        val japaneseTranslated = koreanTranslated.withLanguagePreset(LanguageTagPreset.JAPANESE)
        assertEquals(
            setOf(LanguageTagPreset.JAPANESE, LanguageTagPreset.TRANSLATED),
            japaneseTranslated.activeLanguagePresets,
        )

        val modifierOnly = japaneseTranslated.withLanguagePreset(LanguageTagPreset.JAPANESE)
        assertEquals(setOf(LanguageTagPreset.TRANSLATED), modifierOnly.activeLanguagePresets)

        val clearedAll = modifierOnly.withLanguagePreset(null)
        assertTrue(clearedAll.activeLanguagePresets.isEmpty())
        assertTrue(clearedAll.tagChips.any { it.canonical == "female:glasses" })
        assertTrue(clearedAll.tagChips.any { it.canonical == "language:chinese" && it.state == TagChipState.EXCLUDE })
    }

    @Test
    fun defaultExploreCategoriesAreDoujinshiAndManga() {
        val defaultState = ExploreQueryState()

        assertEquals(setOf(GalleryCategory.DOUJINSHI, GalleryCategory.MANGA), defaultState.categories)
        assertEquals("1,2", defaultState.toBaseSearchParams().toQueryMap()["categories"])
    }
}
