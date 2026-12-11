package com.notebook.dlam.sync

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * 云同步数据加解密。
 *
 * 约定：同步文件在蓝奏云 MoYun-Apps 目录下以 `moyun_<app>.enc` 命名，
 * 内容为 `MAGIC(4) + version(1) + salt(16) + iv(12) + ciphertext`。
 * 密钥由用户口令经 PBKDF2-HMAC-SHA256（120000 次）派生，AES-256-GCM 加密并校验完整性；
 * 口令不落盘、不上云，换设备时由用户重新输入，因此云端文件无法被其他应用直接解开。
 */
object SyncCrypto {

    private val MAGIC = byteArrayOf(0x4D, 0x59, 0x53, 0x31) // "MYS1"
    private const val VERSION: Byte = 1
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256

    fun encrypt(plain: ByteArray, passphrase: String): ByteArray {
        val salt = ByteArray(SALT_LEN).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(IV_LEN).also { SecureRandom().nextBytes(it) }
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(plain)
        return MAGIC + byteArrayOf(VERSION) + salt + iv + encrypted
    }

    fun decrypt(payload: ByteArray, passphrase: String): ByteArray? = runCatching {
        if (payload.size < 4 + 1 + SALT_LEN + IV_LEN + 16) return null
        if (!payload.copyOfRange(0, 4).contentEquals(MAGIC)) return null
        if (payload[4] != VERSION) return null
        val salt = payload.copyOfRange(5, 5 + SALT_LEN)
        val iv = payload.copyOfRange(5 + SALT_LEN, 5 + SALT_LEN + IV_LEN)
        val body = payload.copyOfRange(5 + SALT_LEN + IV_LEN, payload.size)
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        cipher.doFinal(body)
    }.getOrNull()

    /** 用于校验同一口令是否一致：取密文解密后内容的 SHA-256 前 8 字节。 */
    fun fingerprint(passphrase: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(passphrase.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, ITERATIONS, KEY_BITS)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }
}
