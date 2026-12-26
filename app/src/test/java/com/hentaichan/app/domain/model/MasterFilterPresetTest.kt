package com.hentaichan.app.domain.model

import com.hentaichan.app.domain.search.SearchQueryBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MasterFilterPresetTest {

    private fun sampleGallery(id: Long, vararg tags: Pair<String, String>): Gallery = Gallery(
        id = id,
        token = "tok",
        title = "Sample $id",
        titleJapanese = "",
        category = GalleryCategory.DOUJINSHI,
        originalThumbUrl = "",
        thumbExtension = "webp",
        uploader = "uploader_a",
        postedAtMillis = 1L,
        updatedAtMillis = 1L,
        fileCount = 24,
        fileSizeBytes = 1024L,
        expungedState = ExpungedState.NONE,
        blocked = 0,
        ratingRaw = 450,
        torrentCount = 0,
        parentGid = null,
        currentGid = null,
        firstGid = null,
        archiveSource = ArchiveSource.EXHENTAI,
        views = 100L,
        tags = tags.mapIndexed { idx, (ns, name) -> GalleryTag(idx.toLong(), ns, name) },
        torrents = emptyList(),
    )

    @Test
    fun masterFiltersBlockSelectedGenresClientSideWithoutConsumingSearchLimit() {
        val blockedTags = MasterFilterPreset.collectBlockedTags(
            setOf(
                MasterFilterPreset.GAY_BL,
                MasterFilterPreset.SCAT,
                MasterFilterPreset.NTR,
                MasterFilterPreset.GORE_RYONA,
                MasterFilterPreset.AI_GENERATED,
            ),
        )
        val plan = SearchQueryBuilder.build(
            tagChips = emptyList(),
            globalBlockedTags = blockedTags,
        )

        assertEquals("", plan.serverSearchQuery)
        assertFalse(plan.shouldKeep(sampleGallery(1L, "male" to "yaoi")))
        assertFalse(plan.shouldKeep(sampleGallery(2L, "male" to "males_only")))
        assertFalse(plan.shouldKeep(sampleGallery(3L, "female" to "scat")))
        assertFalse(plan.shouldKeep(sampleGallery(4L, "female" to "netorare")))
        assertFalse(plan.shouldKeep(sampleGallery(5L, "female" to "guro")))
        assertFalse(plan.shouldKeep(sampleGallery(6L, "other" to "ai_generated")))
        assertTrue(plan.shouldKeep(sampleGallery(7L, "language" to "korean", "female" to "glasses")))
    }

    @Test
    fun disablingAllMasterFiltersProducesNoBlockedTags() {
        assertTrue(MasterFilterPreset.collectBlockedTags(emptySet()).isEmpty())
    }
}
