package com.hentaichan.app.platform

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.AclEntry
import java.nio.file.attribute.AclEntryPermission
import java.nio.file.attribute.AclEntryType
import java.nio.file.attribute.AclFileAttributeView
import java.nio.file.attribute.PosixFilePermissions
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

private const val KEYCHAIN_SERVICE = "com.hentaichan.desktop.secret"

actual fun loadOrCreatePlatformSecretKey(alias: String): SecretKey? {
    val os = System.getProperty("os.name").orEmpty().lowercase()
    val isMac = os.contains("mac")
    val isWindows = os.contains("win")

    if (isMac) {
        readKeychainSecret(alias)?.let { return it }
    } else if (isWindows) {
        readWindowsDpapiSecret(alias)?.let { return it }
    }

    val fallbackFile = resolveFallbackKeyFile(alias)
    readKeyFile(fallbackFile)?.let { existing ->
        if (isWindows && writeWindowsDpapiSecret(alias, existing.encoded)) {
            runCatching { fallbackFile.delete() }
        }
        return existing
    }

    val rawKey = ByteArray(32).also { SecureRandom().nextBytes(it) }
    val encoded = Base64.getEncoder().encodeToString(rawKey)
    val savedSecurely = when {
        isMac -> writeKeychainSecret(alias, encoded)
        isWindows -> writeWindowsDpapiSecret(alias, rawKey)
        else -> false
    }
    if (!savedSecurely) {
        writeKeyFile(fallbackFile, encoded, isWindows = isWindows)
    }
    return SecretKeySpec(rawKey, "AES")
}

private fun readKeychainSecret(account: String): SecretKey? = runCatching {
    val safeAccount = account.replace(Regex("[^A-Za-z0-9._-]"), "_")
    val process = ProcessBuilder(
        "/usr/bin/security",
        "find-generic-password",
        "-a",
        safeAccount,
        "-s",
        KEYCHAIN_SERVICE,
        "-w",
    ).redirectErrorStream(false).start()
    val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
    if (process.waitFor() != 0 || output.isBlank()) return@runCatching null
    val bytes = Base64.getDecoder().decode(output)
    if (bytes.size == 32) SecretKeySpec(bytes, "AES") else null
}.getOrNull()

private fun writeKeychainSecret(account: String, encodedKey: String): Boolean = runCatching {
    val safeAccount = account.replace(Regex("[^A-Za-z0-9._-]"), "_")
    val process = ProcessBuilder("/usr/bin/security", "-i")
        .redirectErrorStream(true)
        .start()
    process.outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
        writer.write("add-generic-password -U -a $safeAccount -s $KEYCHAIN_SERVICE -w $encodedKey\n")
        writer.flush()
    }
    process.inputStream.bufferedReader().use { it.readText() }
    process.waitFor() == 0
}.getOrDefault(false)

private fun resolveWindowsDpapiFile(alias: String): File {
    val dir = resolveDesktopAppDataDir()
    if (!dir.exists()) dir.mkdirs()
    val safeAlias = alias.replace(Regex("[^A-Za-z0-9._-]"), "_")
    return File(dir, ".$safeAlias.dpapi")
}

private fun readWindowsDpapiSecret(alias: String): SecretKey? = runCatching {
    val file = resolveWindowsDpapiFile(alias)
    if (!file.exists()) return@runCatching null
    val encrypted = file.readBytes()
    if (encrypted.isEmpty()) return@runCatching null
    val clazz = Class.forName("com.sun.jna.platform.win32.Crypt32Util")
    val method = clazz.getMethod("cryptUnprotectData", ByteArray::class.java)
    val raw = method.invoke(null, encrypted) as? ByteArray ?: return@runCatching null
    if (raw.size == 32) SecretKeySpec(raw, "AES") else null
}.getOrNull()

private fun writeWindowsDpapiSecret(alias: String, rawKey: ByteArray): Boolean = runCatching {
    val clazz = Class.forName("com.sun.jna.platform.win32.Crypt32Util")
    val method = clazz.getMethod("cryptProtectData", ByteArray::class.java)
    val encrypted = method.invoke(null, rawKey) as? ByteArray ?: return@runCatching false
    val file = resolveWindowsDpapiFile(alias)
    file.writeBytes(encrypted)
    restrictWindowsOwnerOnlyAcl(file)
    true
}.getOrDefault(false)

private fun resolveFallbackKeyFile(alias: String): File {
    val dir = resolveDesktopAppDataDir()
    if (!dir.exists()) dir.mkdirs()
    val safeAlias = alias.replace(Regex("[^A-Za-z0-9._-]"), "_")
    return File(dir, ".$safeAlias.key")
}

private fun readKeyFile(file: File): SecretKey? = runCatching {
    if (!file.exists()) return@runCatching null
    val encoded = file.readText(Charsets.UTF_8).trim()
    val bytes = Base64.getDecoder().decode(encoded)
    if (bytes.size == 32) SecretKeySpec(bytes, "AES") else null
}.getOrNull()

private fun writeKeyFile(file: File, encodedKey: String, isWindows: Boolean) {
    runCatching {
        val path = file.toPath()
        if (!Files.exists(path)) {
            if (isWindows) {
                file.createNewFile()
            } else {
                runCatching {
                    Files.createFile(path, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))
                }.onFailure {
                    file.createNewFile()
                }
            }
        }
        if (isWindows) {
            restrictWindowsOwnerOnlyAcl(file)
        } else {
            runCatching {
                Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("rw-------"))
            }
        }
        file.writeText(encodedKey, Charsets.UTF_8)
    }
}

private fun restrictWindowsOwnerOnlyAcl(file: File) {
    runCatching {
        val path = file.toPath()
        val view = Files.getFileAttributeView(path, AclFileAttributeView::class.java) ?: return
        val owner = view.owner ?: return
        val entry = AclEntry.newBuilder()
            .setType(AclEntryType.ALLOW)
            .setPrincipal(owner)
            .setPermissions(
                AclEntryPermission.READ_DATA,
                AclEntryPermission.WRITE_DATA,
                AclEntryPermission.APPEND_DATA,
                AclEntryPermission.READ_NAMED_ATTRS,
                AclEntryPermission.WRITE_NAMED_ATTRS,
                AclEntryPermission.READ_ATTRIBUTES,
                AclEntryPermission.WRITE_ATTRIBUTES,
                AclEntryPermission.DELETE,
                AclEntryPermission.READ_ACL,
                AclEntryPermission.WRITE_ACL,
                AclEntryPermission.SYNCHRONIZE,
            )
            .build()
        view.acl = listOf(entry)
    }
}
