package com.hentaichan.app.data.sync

import com.hentaichan.app.domain.backup.BackupBookmarkDto
import com.hentaichan.app.domain.backup.BackupFolderDto
import com.hentaichan.app.domain.backup.BackupHistoryDto
import com.hentaichan.app.domain.backup.BackupPayload
import com.hentaichan.app.domain.backup.BackupSerializer
import com.hentaichan.app.domain.model.WebDavConfig
import com.hentaichan.app.presentation.explore.ExploreViewModel
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class WebDavSyncManagerTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun syncsFirstUploadOn404AndMergesRemoteOn200WithBasicAuth() = runTest {
        val client = OkHttpClient()
        val config = WebDavConfig(
            serverUrl = server.url("/dav/manga").toString(),
            username = "reader",
            password = "secret",
            remoteFileName = "sync.json",
        )
        val local = BackupPayload(
            exportedAtMillis = 2000L,
            folders = listOf(BackupFolderDto(1L, "기본 북마크", 1000L)),
            bookmarks = listOf(
                BackupBookmarkDto("기본 북마크", "GALLERY", "100", 100L, "Local", createdAtMillis = 1500L),
            ),
            readingHistory = listOf(
                BackupHistoryDto(100L, "Local", "", 1, 20, 4, 1500L),
            ),
        )

        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(MockResponse().setResponseCode(201))

        val firstRes = WebDavSyncManager.executeSync(
            okHttpClient = client,
            config = config,
            localPayload = local,
            onMergedPayloadReady = {},
        ).getOrThrow()

        assertTrue(firstRes.createdRemote)
        assertEquals(1, firstRes.mergedBookmarks)
        val getReq = server.takeRequest()
        assertEquals("GET", getReq.method)
        assertEquals("/dav/manga/sync.json", getReq.path)
        assertTrue(getReq.getHeader("Authorization")?.startsWith("Basic ") == true)
        val putReq = server.takeRequest()
        assertEquals("PUT", putReq.method)

        val remote = BackupPayload(
            exportedAtMillis = 3000L,
            folders = listOf(BackupFolderDto(2L, "클라우드", 2500L)),
            bookmarks = listOf(
                BackupBookmarkDto("클라우드", "GALLERY", "200", 200L, "Remote", createdAtMillis = 2500L),
            ),
            readingHistory = listOf(
                BackupHistoryDto(100L, "Local", "", 1, 20, 15, 2900L),
            ),
        )
        server.enqueue(MockResponse().setResponseCode(200).setBody(BackupSerializer.encode(remote)))
        server.enqueue(MockResponse().setResponseCode(204))

        var appliedMerged: BackupPayload? = null
        val secondRes = WebDavSyncManager.executeSync(
            okHttpClient = client,
            config = config,
            localPayload = local,
            onMergedPayloadReady = { appliedMerged = it },
        ).getOrThrow()

        assertEquals(2, secondRes.mergedBookmarks)
        assertEquals(15, appliedMerged?.readingHistory?.first { it.galleryId == 100L }?.lastReadPage)

        server.enqueue(MockResponse().setResponseCode(401))
        val unauthorized = WebDavSyncManager.executeSync(
            okHttpClient = client,
            config = config,
            localPayload = local,
            onMergedPayloadReady = {},
        )
        assertTrue(unauthorized.isFailure)
    }

    @Test
    fun parsesDirectGalleryIdsFromHashDigitsAndUrls() {
        assertEquals(4431894L, ExploreViewModel.parseDirectGalleryId("#4431894"))
        assertEquals(4431894L, ExploreViewModel.parseDirectGalleryId("4431894"))
        assertEquals(4431894L, ExploreViewModel.parseDirectGalleryId("https://khentai.org/articles/4431894"))
        assertEquals(4431894L, ExploreViewModel.parseDirectGalleryId("https://example.com/g/4431894/"))
        assertNull(ExploreViewModel.parseDirectGalleryId("female:glasses"))
        assertNull(ExploreViewModel.parseDirectGalleryId("123"))
    }
}
