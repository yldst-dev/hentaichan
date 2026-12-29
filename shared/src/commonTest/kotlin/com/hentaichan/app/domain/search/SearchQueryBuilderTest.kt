package com.hentaichan.app.domain.search

import com.hentaichan.app.domain.model.ArchiveSource
import com.hentaichan.app.domain.model.ExpungedState
import com.hentaichan.app.domain.model.Gallery
import com.hentaichan.app.domain.model.GalleryCategory
import com.hentaichan.app.domain.model.GalleryTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchQueryBuilderTest {

    @Test
    fun prioritizesIncludeTagsAndOverflowsExcessExcludesPast255Chars() {
        val includeChips = listOf(
            TagFilterChip("language:korean", TagChipState.INCLUDE),
            TagFilterChip("artist:two words", TagChipState.INCLUDE),
        )
        val excludeChips = (1..20).map { i ->
            TagFilterChip("other:very_long_excluded_tag_name_$i", TagChipState.EXCLUDE)
        }

        val plan = SearchQueryBuilder.build(
            tagChips = includeChips + excludeChips,
            freeText = "chronicle",
            globalBlockedTags = setOf("other:ai_generated"),
            globalBlockedUploaders = setOf("SpamUploader"),
        )

        assertTrue(plan.serverSearchQuery.length <= 255)
        assertTrue(plan.serverSearchQuery.toByteArray(Charsets.UTF_8).size <= 255)
        assertTrue(plan.serverSearchQuery.startsWith("""language:korean "artist:two words" chronicle"""))
        assertTrue(plan.overflowedExcludeTags.isNotEmpty())
        assertFalse(plan.serverSearchQuery.contains("ai_generated"))
        assertTrue("other:ai_generated" in plan.clientExcludedTags)
        assertTrue("spamuploader" in plan.clientExcludedUploaders)
        assertTrue(plan.overflowedExcludeTags.all { it in plan.clientExcludedTags })
    }

    @Test
    fun shouldKeepFiltersBlockedItemsBlacklistedTagsAndUploaders() {
        val plan = SearchQueryBuilder.build(
            tagChips = emptyList(),
            globalBlockedTags = setOf("other:ai_generated"),
            globalBlockedUploaders = setOf("blocked_user"),
        )

        val clean = sampleGallery(id = 1L, blocked = 0, uploader = "good_user", tags = listOf("language" to "korean"))
        val adminBlocked = sampleGallery(id = 2L, blocked = 1, uploader = "good_user", tags = emptyList())
        val tagBlocked = sampleGallery(id = 3L, blocked = 0, uploader = "good_user", tags = listOf("other" to "ai_generated"))
        val uploaderBlocked = sampleGallery(id = 4L, blocked = 0, uploader = "Blocked_User", tags = emptyList())
        val unarchived = sampleGallery(
            id = 5L,
            blocked = 0,
            uploader = "good_user",
            tags = emptyList(),
            archiveSource = ArchiveSource.NONE,
        )

        assertTrue(plan.shouldKeep(clean))
        assertFalse(plan.shouldKeep(adminBlocked))
        assertFalse(plan.shouldKeep(tagBlocked))
        assertFalse(plan.shouldKeep(uploaderBlocked))
        assertFalse(plan.shouldKeep(unarchived))
    }

    @Test
    fun chipToggleSwitchesIncludeAndExclude() {
        val chip = TagFilterChip("female:glasses", TagChipState.INCLUDE)
        val excluded = chip.toggled()
        assertEquals(TagChipState.EXCLUDE, excluded.state)
        assertEquals(TagChipState.INCLUDE, excluded.toggled().state)
    }

    private fun sampleGallery(
        id: Long,
        blocked: Int,
        uploader: String?,
        tags: List<Pair<String, String>>,
        archiveSource: ArchiveSource = ArchiveSource.EXHENTAI,
    ): Gallery = Gallery(
        id = id,
        token = "tok",
        title = "Title $id",
        titleJapanese = "",
        category = GalleryCategory.NON_H,
        originalThumbUrl = "",
        thumbExtension = "webp",
        uploader = uploader,
        postedAtMillis = 0L,
        updatedAtMillis = 0L,
        fileCount = 10,
        fileSizeBytes = 1000L,
        expungedState = ExpungedState.NONE,
        blocked = blocked,
        ratingRaw = 400,
        torrentCount = 0,
        parentGid = null,
        currentGid = null,
        firstGid = null,
        archiveSource = archiveSource,
        views = 100L,
        tags = tags.mapIndexed { idx, (ns, name) -> GalleryTag(idx.toLong(), ns, name) },
        torrents = emptyList(),
    )
}
