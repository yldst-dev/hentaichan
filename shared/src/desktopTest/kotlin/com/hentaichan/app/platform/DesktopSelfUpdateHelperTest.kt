package com.hentaichan.app.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class DesktopSelfUpdateHelperTest {

    @Test
    fun resolvesWritableMacAppBundleAndRejectsInvalidOrVolumePaths() {
        val tempRoot = Files.createTempDirectory("hc_mac_bundle_test").toFile()
        try {
            val appDir = File(tempRoot, "HentaiChan.app")
            val macOsBin = File(appDir, "Contents/MacOS/HentaiChan")
            val plist = File(appDir, "Contents/Info.plist")
            macOsBin.parentFile.mkdirs()
            macOsBin.writeText("")
            plist.writeText("<plist/>")

            val resolved = DesktopSelfUpdateHelper.resolveRunningMacAppBundle(macOsBin.absolutePath)
            assertEquals(appDir.canonicalPath, resolved?.canonicalPath)

            plist.delete()
            assertNull(DesktopSelfUpdateHelper.resolveRunningMacAppBundle(macOsBin.absolutePath))
            assertNull(DesktopSelfUpdateHelper.resolveRunningMacAppBundle("/Volumes/HentaiChan/HentaiChan.app/Contents/MacOS/HentaiChan"))
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun resolvesWindowsExeAndValidatesDmgPayload() {
        val tempRoot = Files.createTempDirectory("hc_win_upd_test").toFile()
        try {
            val exe = File(tempRoot, "HentaiChan.exe").apply { writeBytes(byteArrayOf(0x4D, 0x5A)) }
            val javaExe = File(tempRoot, "javaw.exe").apply { writeBytes(byteArrayOf(0x4D, 0x5A)) }
            val jar = File(tempRoot, "desktopApp.jar").apply { writeBytes(byteArrayOf(0x50, 0x4B)) }
            assertEquals(exe.canonicalPath, DesktopSelfUpdateHelper.resolveRunningWindowsExe(exe.absolutePath)?.canonicalPath)
            assertNull(DesktopSelfUpdateHelper.resolveRunningWindowsExe(javaExe.absolutePath))
            assertNull(DesktopSelfUpdateHelper.resolveRunningWindowsExe(jar.absolutePath))

            val validDmg = File(tempRoot, "valid.dmg").apply { writeBytes(ByteArray(8192) { 0x78 }) }
            val htmlDmg = File(tempRoot, "error.dmg").apply { writeBytes(("<html>not found</html>" + " ".repeat(5000)).toByteArray()) }
            val tinyDmg = File(tempRoot, "tiny.dmg").apply { writeBytes(ByteArray(128) { 0x78 }) }

            assertTrue(DesktopSelfUpdateHelper.hasValidDmgPayload(validDmg))
            assertFalse(DesktopSelfUpdateHelper.hasValidDmgPayload(htmlDmg))
            assertFalse(DesktopSelfUpdateHelper.hasValidDmgPayload(tinyDmg))
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
