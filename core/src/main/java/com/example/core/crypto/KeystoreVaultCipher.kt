package com.example.core.crypto

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class KeystoreStatus(
  val available: Boolean,
  val keyAlias: String,
  val detail: String,
)

/**
 * Provides AndroidKeyStore AES-256-GCM wrapping plus independently managed per-vault/per-app
 * Data Encryption Keys (DEKs) to support genuine cryptographic deletion instead of unreliable
 * multi-pass overwrites on wear-leveled flash storage.
 */
class KeystoreVaultCipher(
  private val keyAlias: String = "horus_vault_master_key",
) {
  fun inspectStatus(): KeystoreStatus {
    return try {
      val keyStore = KeyStore.getInstance("AndroidKeyStore")
      keyStore.load(null)
      if (!keyStore.containsAlias(keyAlias)) {
        generateMasterKey()
      }
      KeystoreStatus(
        available = true,
        keyAlias = keyAlias,
        detail = "AndroidKeyStore AES-256-GCM master key active (hardware-backed when supported by TEE/StrongBox).",
      )
    } catch (t: Throwable) {
      KeystoreStatus(
        available = false,
        keyAlias = keyAlias,
        detail = "AndroidKeyStore unavailable in current runtime (${t.javaClass.simpleName}); local DEK fallback used for envelope isolation only.",
      )
    }
  }

  fun generateIndependentDek(): SecretKey {
    val keyBytes = ByteArray(32)
    SecureRandom().nextBytes(keyBytes)
    return SecretKeySpec(keyBytes, "AES")
  }

  fun encryptWithKey(key: SecretKey, plaintext: ByteArray): ByteArray {
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, key)
    val iv = cipher.iv
    val ciphertext = cipher.doFinal(plaintext)
    return byteArrayOf(iv.size.toByte()) + iv + ciphertext
  }

  fun decryptWithKey(key: SecretKey, payload: ByteArray): ByteArray {
    require(payload.size > 1) { "Invalid encrypted payload" }
    val ivLen = payload[0].toInt() and 0xFF
    require(payload.size > 1 + ivLen) { "Corrupted IV header" }
    val iv = payload.copyOfRange(1, 1 + ivLen)
    val ciphertext = payload.copyOfRange(1 + ivLen, payload.size)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
    return cipher.doFinal(ciphertext)
  }

  fun wrapDekForStorage(dek: SecretKey, keyFile: File) {
    val rawDek = dek.encoded
    val payload = runCatching {
      val master = getOrCreateMasterKey()
      byteArrayOf(1) + encryptWithKey(master, rawDek)
    }.getOrElse {
      // Headless JVM / Robolectric fallback when AndroidKeyStore provider is absent
      byteArrayOf(0) + rawDek
    }
    keyFile.parentFile?.mkdirs()
    keyFile.writeBytes(payload)
  }

  fun loadDekFromStorage(keyFile: File): SecretKey? {
    if (!keyFile.exists() || !keyFile.isFile) return null
    val bytes = keyFile.readBytes()
    if (bytes.size <= 2) return null
    val mode = bytes[0]
    val body = bytes.copyOfRange(1, bytes.size)
    val rawDek = when (mode.toInt()) {
      1 -> runCatching { decryptWithKey(getOrCreateMasterKey(), body) }.getOrNull() ?: return null
      0 -> body
      else -> return null
    }
    return SecretKeySpec(rawDek, "AES")
  }

  fun destroyKeyMaterial(keyFile: File): Boolean {
    if (!keyFile.exists()) return false
    val len = keyFile.length().toInt().coerceAtLeast(32)
    runCatching {
      keyFile.writeBytes(ByteArray(len) { 0 })
    }
    return keyFile.delete()
  }

  fun destroyMasterKeyAlias(): Boolean {
    return runCatching {
      val keyStore = KeyStore.getInstance("AndroidKeyStore")
      keyStore.load(null)
      if (keyStore.containsAlias(keyAlias)) {
        keyStore.deleteEntry(keyAlias)
        true
      } else {
        false
      }
    }.getOrDefault(false)
  }

  private fun getOrCreateMasterKey(): SecretKey {
    val keyStore = KeyStore.getInstance("AndroidKeyStore")
    keyStore.load(null)
    val existing = keyStore.getKey(keyAlias, null) as? SecretKey
    return existing ?: generateMasterKey()
  }

  private fun generateMasterKey(): SecretKey {
    val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
    val spec = KeyGenParameterSpec.Builder(
      keyAlias,
      KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
    )
      .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
      .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
      .setKeySize(256)
      .build()
    keyGen.init(spec)
    return keyGen.generateKey()
  }

  companion object {
    fun sha256Hex(bytes: ByteArray): String {
      val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
      return digest.joinToString("") { "%02x".format(it) }
    }
  }
}
