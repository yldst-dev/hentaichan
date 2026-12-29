package com.hentaichan.app.platform

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

private const val KEYCHAIN_SERVICE = "com.hentaichan.desktop.secret"

actual fun loadOrCreatePlatformSecretKey(alias: String): SecretKey? {
    val isMac = System.getProperty("os.name").orEmpty().lowercase().contains("mac")
    if (isMac) {
        readKeychainSecret(alias)?.let { return it }
    }
    val fallbackFile = resolveFallbackKeyFile(alias)
    readKeyFile(fallbackFile)?.let { return it }

    val rawKey = ByteArray(32).also { SecureRandom().nextBytes(it) }
    val encoded = Base64.getEncoder().encodeToString(rawKey)
    val savedToKeychain = isMac && writeKeychainSecret(alias, encoded)
    if (!savedToKeychain) {
        writeKeyFile(fallbackFile, encoded)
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

private fun writeKeyFile(file: File, encodedKey: String) {
    runCatching {
        val path = file.toPath()
        if (!Files.exists(path)) {
            runCatching {
                Files.createFile(path, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))
            }.onFailure {
                file.createNewFile()
            }
        }
        runCatching {
            Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("rw-------"))
        }
        file.writeText(encodedKey, Charsets.UTF_8)
    }
}
