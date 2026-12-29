package com.hentaichan.app.data.update

import com.hentaichan.app.domain.update.AppUpdateCheckResult
import com.hentaichan.app.domain.update.AppVersionComparator
import com.hentaichan.app.domain.update.UpdateFeedParser
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AppUpdateCheckerTest {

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
    fun versionComparatorHandlesSemVerPrefixesAndVersionCode() {
        assertTrue(AppVersionComparator.isNewer("1.0.0", 1, "v1.0.1"))
        assertTrue(AppVersionComparator.isNewer("1.2.9", 1, "1.10.0"))
        assertTrue(AppVersionComparator.isNewer("1.2.0-beta.1", 1, "1.2.0"))
        assertFalse(AppVersionComparator.isNewer("1.2.0", 1, "v1.2.0"))
        assertFalse(AppVersionComparator.isNewer("2.0.0", 2, "1.9.9"))
        assertTrue(AppVersionComparator.isNewer("1.0.0", 1, "1.0.0", remoteVersionCode = 2))
        assertFalse(AppVersionComparator.isNewer("1.0.0", 3, "2.0.0", remoteVersionCode = 2))
    }

    @Test
    fun parsesGitHubReleaseAndPrefersApkAsset() {
        val raw = """
            {
              "tag_name": "v1.2.0",
              "body": "버그 수정 및 속도 개선",
              "html_url": "https://github.com/example/app/releases/tag/v1.2.0",
              "published_at": "2026-12-26T00:00:00Z",
              "assets": [
                {"name": "checksums.txt", "browser_download_url": "https://github.com/example/app/releases/download/v1.2.0/checksums.txt"},
                {"name": "app-release.apk", "browser_download_url": "https://github.com/example/app/releases/download/v1.2.0/app-release.apk"}
              ]
            }
        """.trimIndent()

        val release = UpdateFeedParser.parseRelease(raw).getOrThrow()

        assertEquals("1.2.0", release.versionName)
        assertEquals("https://github.com/example/app/releases/download/v1.2.0/app-release.apk", release.downloadUrl)
        assertEquals("https://github.com/example/app/releases/tag/v1.2.0", release.releasePageUrl)
        assertEquals("버그 수정 및 속도 개선", release.releaseNotes)
    }

    @Test
    fun rejectsInsecureNonHttpsUrls() {
        assertFalse(UpdateFeedParser.isSafeHttpsUrl("http://example.com/release.json"))
        assertFalse(UpdateFeedParser.isSafeHttpsUrl("javascript:alert(1)"))
        assertFalse(UpdateFeedParser.isSafeHttpsUrl("file:///sdcard/app.apk"))
        assertTrue(UpdateFeedParser.isSafeHttpsUrl("https://api.github.com/repos/example/app/releases/latest"))

        val insecurePayload = """
            {
              "versionName": "1.3.0",
              "downloadUrl": "http://example.com/app.apk"
            }
        """.trimIndent()

        assertTrue(UpdateFeedParser.parseRelease(insecurePayload).isFailure)
    }

    @Test
    fun fetchAndCompareDetectsUpdateUpToDateAndServerFailure() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "versionName": "1.5.0",
                      "versionCode": 5,
                      "releaseNotes": "신규 기능 추가",
                      "downloadUrl": "https://example.com/downloads/app-1.5.0.apk"
                    }
                    """.trimIndent(),
                ),
        )
        val client = OkHttpClient()
        val url = server.url("/latest.json").toString()

        val updateResult = AppUpdateChecker.fetchAndCompare(
            okHttpClient = client,
            feedUrl = url,
            currentVersionName = "1.0.0",
            currentVersionCode = 1,
            enforceHttpsFeed = false,
        )
        assertTrue(updateResult is AppUpdateCheckResult.UpdateAvailable)
        val available = updateResult as AppUpdateCheckResult.UpdateAvailable
        assertEquals("1.5.0", available.release.versionName)
        assertEquals("https://example.com/downloads/app-1.5.0.apk", available.release.downloadUrl)

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "versionName": "1.0.0",
                      "versionCode": 1,
                      "downloadUrl": "https://example.com/downloads/app-1.0.0.apk"
                    }
                    """.trimIndent(),
                ),
        )
        val upToDateResult = AppUpdateChecker.fetchAndCompare(
            okHttpClient = client,
            feedUrl = url,
            currentVersionName = "1.0.0",
            currentVersionCode = 1,
            enforceHttpsFeed = false,
        )
        assertTrue(upToDateResult is AppUpdateCheckResult.UpToDate)

        server.enqueue(MockResponse().setResponseCode(500))
        val failedResult = AppUpdateChecker.fetchAndCompare(
            okHttpClient = client,
            feedUrl = url,
            currentVersionName = "1.0.0",
            currentVersionCode = 1,
            enforceHttpsFeed = false,
        )
        assertTrue(failedResult is AppUpdateCheckResult.Failed)
    }

    @Test
    fun apkInstallerHelpersValidateExtensionFilenameAndZipMagicHeader() {
        assertTrue(com.hentaichan.app.platform.UpdateInstallerUtils.isDirectApkUrl("https://github.com/example/app/releases/download/v1.0.0/app-release.apk"))
        assertTrue(com.hentaichan.app.platform.UpdateInstallerUtils.isDirectApkUrl("https://objects.githubusercontent.com/file.apk?token=abc"))
        assertFalse(com.hentaichan.app.platform.UpdateInstallerUtils.isDirectApkUrl("https://github.com/example/app/releases/tag/v1.0.0"))
        assertTrue(com.hentaichan.app.platform.UpdateInstallerUtils.isDirectDmgUrl("https://github.com/example/app/releases/download/v1.4.0/HentaiChan-v1.4.0.dmg"))
        assertFalse(com.hentaichan.app.platform.UpdateInstallerUtils.isDirectDmgUrl("https://github.com/example/app/releases/download/v1.4.0/app-release.apk"))
        assertEquals("1.2.3_.._evil", com.hentaichan.app.platform.UpdateInstallerUtils.sanitizeVersionForFilename("1.2.3/../evil"))

        val tempApk = java.io.File.createTempFile("valid_apk_test", ".apk")
        val tempInvalid = java.io.File.createTempFile("invalid_apk_test", ".apk")
        try {
            tempApk.writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00))
            tempInvalid.writeBytes("<html>not apk</html>".toByteArray())
            assertTrue(com.hentaichan.app.platform.UpdateInstallerUtils.hasValidZipHeader(tempApk))
            assertFalse(com.hentaichan.app.platform.UpdateInstallerUtils.hasValidZipHeader(tempInvalid))
        } finally {
            tempApk.delete()
            tempInvalid.delete()
        }
    }
}
