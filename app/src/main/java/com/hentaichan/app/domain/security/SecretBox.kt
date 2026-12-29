package com.hentaichan.app.domain.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object SecretBox {

    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "hentaichan_secret_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val IV_BYTES = 12
    private const val SALT_BYTES = 16
    private const val PBKDF2_ITERATIONS = 120_000
    private const val SECRET_PREFIX = "enc:v1:"
    private const val BACKUP_PREFIX = "hcbak:v1:"

    private val secureRandom = SecureRandom()
    private val encoder = Base64.getEncoder()
    private val decoder = Base64.getDecoder()

    fun isEncryptedBackup(raw: String): Boolean = raw.trimStart().startsWith(BACKUP_PREFIX)

    fun encrypt(plainText: String): String {
        if (plainText.isEmpty()) return ""
        val key = getOrCreateKeystoreKey() ?: return plainText
        return runCatching { encryptWithKey(plainText, key) }.getOrDefault(plainText)
    }

    fun decrypt(storedText: String): String {
        if (storedText.isEmpty()) return ""
        if (!storedText.startsWith(SECRET_PREFIX)) return storedText
        val key = getOrCreateKeystoreKey() ?: return ""
        return runCatching { decryptWithKey(storedText, key) }.getOrDefault("")
    }

    fun encryptWithPassword(plainText: String, password: String): String {
        require(password.length >= 4) { "암호화 비밀번호는 4자 이상이어야 합니다." }
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val key = deriveKeyFromPassword(password, salt)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return BACKUP_PREFIX +
            encoder.encodeToString(salt) + ":" +
            encoder.encodeToString(iv) + ":" +
            encoder.encodeToString(ciphertext)
    }

    fun decryptWithPassword(encryptedPayload: String, password: String): String {
        val trimmed = encryptedPayload.trim()
        require(trimmed.startsWith(BACKUP_PREFIX)) { "암호화된 백업 형식이 아닙니다." }
        val parts = trimmed.removePrefix(BACKUP_PREFIX).split(':')
        require(parts.size == 3) { "암호화된 백업 데이터가 손상되었습니다." }
        val salt = decoder.decode(parts[0])
        val iv = decoder.decode(parts[1])
        val ciphertext = decoder.decode(parts[2])
        val key = deriveKeyFromPassword(password, salt)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    internal fun encryptWithKey(plainText: String, key: SecretKey): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return SECRET_PREFIX + encoder.encodeToString(iv) + ":" + encoder.encodeToString(ciphertext)
    }

    internal fun decryptWithKey(storedText: String, key: SecretKey): String {
        val parts = storedText.removePrefix(SECRET_PREFIX).split(':')
        require(parts.size == 2) { "손상된 암호화 값입니다." }
        val iv = decoder.decode(parts[0])
        val ciphertext = decoder.decode(parts[1])
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    private fun deriveKeyFromPassword(password: String, salt: ByteArray): SecretKey {
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val bytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }

    private fun getOrCreateKeystoreKey(): SecretKey? {
        return runCatching {
            val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) return@runCatching existing
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
            generator.init(spec)
            generator.generateKey()
        }.getOrNull()
    }
}
