package com.hentaichan.app.domain.security

import com.hentaichan.app.domain.backup.BackupBlacklistDto
import com.hentaichan.app.domain.backup.BackupBookmarkDto
import com.hentaichan.app.domain.backup.BackupFolderDto
import com.hentaichan.app.domain.backup.BackupGlossaryDto
import com.hentaichan.app.domain.backup.BackupHistoryDto
import com.hentaichan.app.domain.backup.BackupPageBookmarkDto
import com.hentaichan.app.domain.backup.BackupPayload
import com.hentaichan.app.domain.backup.BackupSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.spec.SecretKeySpec

class PinHasherAndBackupTest {

    @Test
    fun pinHasherUsesRandomSaltAndVerifiesCorrectPinOnly() {
        val first = PinHasher.hashPin("2580")
        val second = PinHasher.hashPin("2580")

        assertNotEquals(first.saltBase64, second.saltBase64)
        assertNotEquals(first.hashBase64, second.hashBase64)
        assertTrue(PinHasher.verifyPin("2580", first.hashBase64, first.saltBase64))
        assertFalse(PinHasher.verifyPin("0000", first.hashBase64, first.saltBase64))
        assertFalse(PinHasher.verifyPin("", first.hashBase64, first.saltBase64))
    }

    @Test(expected = IllegalArgumentException::class)
    fun pinHasherRejectsShortPin() {
        PinHasher.hashPin("123")
    }

    @Test
    fun secretBoxEncryptsAndDecryptsWithKeyAndPassword() {
        val rawKey = ByteArray(32) { (it * 7 + 3).toByte() }
        val key = SecretKeySpec(rawKey, "AES")
        val encrypted = SecretBox.encryptWithKey("sk-or-v1-secret-token", key)
        assertTrue(encrypted.startsWith("enc:v1:"))
        assertEquals("sk-or-v1-secret-token", SecretBox.decryptWithKey(encrypted, key))
        assertEquals("legacy-plain-key", SecretBox.decrypt("legacy-plain-key"))

        val pwdEncrypted = SecretBox.encryptWithPassword("""{"hello":"world"}""", "my-strong-pass")
        assertTrue(SecretBox.isEncryptedBackup(pwdEncrypted))
        assertEquals("""{"hello":"world"}""", SecretBox.decryptWithPassword(pwdEncrypted, "my-strong-pass"))
        assertTrue(runCatching { SecretBox.decryptWithPassword(pwdEncrypted, "wrong-pass") }.isFailure)
    }

    @Test
    fun backupSerializerRoundTripsEncryptedPlainAndMergesConflicts() {
        val local = BackupPayload(
            exportedAtMillis = 1_700_000_000_000L,
            folders = listOf(BackupFolderDto(1L, "기본 북마크", 1_700_000_000_000L)),
            bookmarks = listOf(
                BackupBookmarkDto(
                    folderName = "기본 북마크",
                    type = "GALLERY",
                    targetKey = "4431894",
                    galleryId = 4431894L,
                    title = "Sample",
                    createdAtMillis = 1_700_000_000_000L,
                ),
                BackupBookmarkDto(
                    folderName = "기본 북마크",
                    type = "INVALID_TYPE",
                    targetKey = "bad",
                    title = "Dropped",
                    createdAtMillis = 1_700_000_000_000L,
                ),
            ),
            readingHistory = listOf(
                BackupHistoryDto(4431894L, "Sample", "", 7, 20, 5, 1_700_000_000_000L),
            ),
            blacklist = listOf(
                BackupBlacklistDto("TAG", "other:ai_generated", 1_700_000_000_000L),
            ),
            glossaries = listOf(
                BackupGlossaryDto(4431894L, mapOf("先輩" to "선배"), updatedAtMillis = 100L),
            ),
            pageBookmarks = listOf(
                BackupPageBookmarkDto(4431894L, 3, createdAtMillis = 100L),
            ),
        )

        val encoded = BackupSerializer.encode(local)
        val decoded = BackupSerializer.decodeAndValidate(encoded).getOrThrow()
        assertEquals(1, decoded.folders.size)
        assertEquals(1, decoded.bookmarks.size)
        assertEquals("4431894", decoded.bookmarks.first().targetKey)
        assertEquals(1, decoded.glossaries.size)
        assertEquals(1, decoded.pageBookmarks.size)

        val encrypted = BackupSerializer.encodeWithOptionalPassword(decoded, "backup-secret")
        assertTrue(BackupSerializer.isEncryptedBackup(encrypted))
        assertTrue(BackupSerializer.decodeWithOptionalPassword(encrypted, null).isFailure)
        assertTrue(BackupSerializer.decodeWithOptionalPassword(encrypted, "wrong").isFailure)
        val decrypted = BackupSerializer.decodeWithOptionalPassword(encrypted, "backup-secret").getOrThrow()
        assertEquals(decoded.bookmarks.size, decrypted.bookmarks.size)

        val remote = BackupPayload(
            exportedAtMillis = 1_700_000_100_000L,
            folders = listOf(BackupFolderDto(2L, "신작", 1_700_000_050_000L)),
            readingHistory = listOf(
                BackupHistoryDto(4431894L, "Sample", "", 7, 20, 12, 1_700_000_090_000L),
                BackupHistoryDto(999999L, "RemoteOnly", "", 1, 30, 8, 1_700_000_080_000L),
            ),
            glossaries = listOf(
                BackupGlossaryDto(4431894L, mapOf("先輩" to "선배님"), updatedAtMillis = 200L),
            ),
        )
        val merged = decoded.mergeWith(remote)
        assertEquals(2, merged.folders.size)
        assertEquals(2, merged.readingHistory.size)
        assertEquals(12, merged.readingHistory.first { it.galleryId == 4431894L }.lastReadPage)
        assertEquals("선배님", merged.glossaries.first().entries["先輩"])
    }

    @Test
    fun backupSerializerAcceptsLegacyV1AndRejectsUnsupportedSchemaVersion() {
        val v1 = """{"schemaVersion": 1, "exportedAtMillis": 1000, "folders": [], "bookmarks": [], "readingHistory": [], "blacklist": []}"""
        assertTrue(BackupSerializer.decodeAndValidate(v1).isSuccess)

        val unsupported = """{"schemaVersion": 99, "exportedAtMillis": 1}"""
        assertTrue(BackupSerializer.decodeAndValidate(unsupported).isFailure)
    }
}
