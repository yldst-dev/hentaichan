package com.hentaichan.app.domain.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI

data class AppUpdateSettings(
    val autoCheckEnabled: Boolean = true,
    val lastCheckedAtMillis: Long = 0L,
    val skippedVersion: String = "",
)

data class AppUpdateRelease(
    val versionName: String,
    val versionCode: Int? = null,
    val releaseNotes: String = "",
    val downloadUrl: String,
    val releasePageUrl: String = downloadUrl,
    val publishedAt: String = "",
)

sealed interface AppUpdateCheckResult {
    data class UpdateAvailable(
        val currentVersion: String,
        val release: AppUpdateRelease,
    ) : AppUpdateCheckResult

    data class UpToDate(
        val currentVersion: String,
        val latestVersion: String,
    ) : AppUpdateCheckResult

    data object NotConfigured : AppUpdateCheckResult

    data class Failed(val message: String) : AppUpdateCheckResult
}

object AppVersionComparator {

    fun normalize(version: String): String {
        return version.trim().removePrefix("v").removePrefix("V").trim()
    }

    fun isNewer(
        currentVersionName: String,
        currentVersionCode: Int,
        remoteVersionName: String,
        remoteVersionCode: Int? = null,
    ): Boolean {
        if (remoteVersionCode != null && remoteVersionCode > 0) {
            if (remoteVersionCode != currentVersionCode) {
                return remoteVersionCode > currentVersionCode
            }
        }
        return compareVersions(remoteVersionName, currentVersionName) > 0
    }

    fun compareVersions(left: String, right: String): Int {
        val leftNormalized = normalize(left)
        val rightNormalized = normalize(right)
        if (leftNormalized.equals(rightNormalized, ignoreCase = true)) return 0

        val (leftCore, leftPre) = splitPreRelease(leftNormalized)
        val (rightCore, rightPre) = splitPreRelease(rightNormalized)

        val leftParts = leftCore.split('.').map { it.toIntOrNull() ?: 0 }
        val rightParts = rightCore.split('.').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(leftParts.size, rightParts.size)

        for (i in 0 until maxLen) {
            val l = leftParts.getOrElse(i) { 0 }
            val r = rightParts.getOrElse(i) { 0 }
            if (l != r) return l.compareTo(r)
        }

        return when {
            leftPre == null && rightPre != null -> 1
            leftPre != null && rightPre == null -> -1
            leftPre == null && rightPre == null -> 0
            else -> leftPre!!.compareTo(rightPre!!, ignoreCase = true)
        }
    }

    private fun splitPreRelease(version: String): Pair<String, String?> {
        val withoutBuild = version.substringBefore('+')
        val dashIndex = withoutBuild.indexOf('-')
        return if (dashIndex >= 0) {
            withoutBuild.substring(0, dashIndex) to withoutBuild.substring(dashIndex + 1)
        } else {
            withoutBuild to null
        }
    }
}

@Serializable
private data class GitHubReleaseAssetDto(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
)

@Serializable
private data class UpdateFeedPayloadDto(
    @SerialName("tag_name") val tagName: String? = null,
    val name: String? = null,
    val body: String? = null,
    @SerialName("html_url") val htmlUrl: String? = null,
    @SerialName("published_at") val publishedAt: String? = null,
    val draft: Boolean = false,
    val assets: List<GitHubReleaseAssetDto> = emptyList(),
    val versionName: String? = null,
    val version: String? = null,
    val versionCode: Int? = null,
    val releaseNotes: String? = null,
    val notes: String? = null,
    val downloadUrl: String? = null,
    val apkUrl: String? = null,
    val releasePageUrl: String? = null,
)

object UpdateFeedParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun isSafeHttpsUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() || it.isISOControl() }) {
            return false
        }
        return runCatching {
            val uri = URI(trimmed)
            uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
        }.getOrDefault(false)
    }

    fun parseRelease(
        rawJson: String,
        preferredAssetExtension: String = ".apk",
    ): Result<AppUpdateRelease> = parseRelease(
        rawJson = rawJson,
        preferredAssetExtensions = listOf(preferredAssetExtension),
    )

    fun parseRelease(
        rawJson: String,
        preferredAssetExtensions: List<String>,
        preferredArchToken: String? = null,
    ): Result<AppUpdateRelease> = runCatching {
        val dto = json.decodeFromString(UpdateFeedPayloadDto.serializer(), rawJson)
        require(!dto.draft) { "초안 릴리스는 설치 대상으로 사용할 수 없습니다." }

        val rawVersion = listOfNotNull(dto.versionName, dto.version, dto.tagName, dto.name)
            .map { AppVersionComparator.normalize(it) }
            .firstOrNull { it.isNotEmpty() }
            ?: error("버전 정보를 찾을 수 없습니다.")

        val normalizedExts = preferredAssetExtensions
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { listOf(".apk") }
        val archToken = preferredArchToken?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }

        var preferredAssetUrl: String? = null
        for (ext in normalizedExts) {
            val matches = dto.assets.filter {
                it.name.endsWith(ext, ignoreCase = true) && it.browserDownloadUrl.isNotBlank()
            }
            if (matches.isNotEmpty()) {
                preferredAssetUrl = if (archToken != null) {
                    matches.firstOrNull { it.name.lowercase().contains(archToken) }?.browserDownloadUrl
                        ?: matches.first().browserDownloadUrl
                } else {
                    matches.first().browserDownloadUrl
                }
                break
            }
        }

        val allowsApkField = normalizedExts.any { it.equals(".apk", ignoreCase = true) }
        val candidateDownloadUrl = listOfNotNull(
            dto.downloadUrl,
            if (allowsApkField) dto.apkUrl else null,
            preferredAssetUrl,
            dto.releasePageUrl,
            dto.htmlUrl,
        ).map { it.trim() }.firstOrNull { it.isNotEmpty() }
            ?: error("다운로드 주소를 찾을 수 없습니다.")

        require(isSafeHttpsUrl(candidateDownloadUrl)) {
            "안전한 HTTPS 다운로드 주소가 아닙니다."
        }

        val candidatePageUrl = listOfNotNull(dto.releasePageUrl, dto.htmlUrl)
            .map { it.trim() }
            .firstOrNull { isSafeHttpsUrl(it) }
            ?: candidateDownloadUrl

        val notes = listOfNotNull(dto.releaseNotes, dto.notes, dto.body)
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }
            .orEmpty()

        AppUpdateRelease(
            versionName = rawVersion,
            versionCode = dto.versionCode?.takeIf { it > 0 },
            releaseNotes = notes,
            downloadUrl = candidateDownloadUrl,
            releasePageUrl = candidatePageUrl,
            publishedAt = dto.publishedAt.orEmpty(),
        )
    }
}
