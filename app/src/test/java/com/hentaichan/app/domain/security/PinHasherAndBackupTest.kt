package com.hentaichan.app.domain.security

import com.hentaichan.app.domain.backup.BackupBlacklistDto
import com.hentaichan.app.domain.backup.BackupBookmarkDto
import com.hentaichan.app.domain.backup.BackupFolderDto
import com.hentaichan.app.domain.backup.BackupHistoryDto
import com.hentaichan.app.domain.backup.BackupPayload
import com.hentaichan.app.domain.backup.BackupSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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
    fun backupSerializerRoundTripsAndSanitizesInvalidEntries() {
        val payload = BackupPayload(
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
        )

        val encoded = BackupSerializer.encode(payload)
        val decoded = BackupSerializer.decodeAndValidate(encoded).getOrThrow()

        assertEquals(1, decoded.folders.size)
        assertEquals(1, decoded.bookmarks.size)
        assertEquals("4431894", decoded.bookmarks.first().targetKey)
        assertEquals(1, decoded.readingHistory.size)
        assertEquals(1, decoded.blacklist.size)
    }

    @Test
    fun backupSerializerRejectsUnsupportedSchemaVersion() {
        val raw = """{"schemaVersion": 99, "exportedAtMillis": 1}"""
        assertTrue(BackupSerializer.decodeAndValidate(raw).isFailure)
    }
}
