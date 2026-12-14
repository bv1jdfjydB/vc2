package com.example.util

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class CryptoSecurityException(message: String, cause: Throwable? = null) :
    GeneralSecurityException(message, cause)

/**
 * AES-256-GCM encryption manager supporting:
 * 1) Cross-device conversation-scoped AES-256-GCM (`E2EE2::`) via HKDF-SHA256 conversation key
 *    derivation so both sender and recipient decrypt messages seamlessly across devices.
 * 2) Local AndroidKeyStore AES-256-GCM (`E2EE::`) for single-device backward compatibility.
 */
object CryptoEncryptionManager {
    private const val TAG = "CryptoEncryption"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "izexs_local_aes_gcm_key_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val HMAC_ALGORITHM = "HmacSHA256"
    private const val GCM_IV_LENGTH = 12
    private const val GCM_TAG_LENGTH = 128
    private const val PREFIX = "E2EE::"
    private const val PREFIX_CONV = "E2EE2::"
    private const val CONV_HKDF_SALT = "izexs-e2ee-conv-salt-v2"

    private val secureRandom = SecureRandom()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun clearLastError() {
        _lastError.value = null
    }

    internal fun reportError(message: String) {
        _lastError.value = message
    }

    private fun deriveConversationKey(userA: String, userB: String): SecretKey {
        val sorted = listOf(userA.trim(), userB.trim()).sorted()
        val ikm = "izexs:dm:aes256gcm:v2:${sorted[0]}:${sorted[1]}".toByteArray(Charsets.UTF_8)

        val extractMac = Mac.getInstance(HMAC_ALGORITHM).apply {
            init(SecretKeySpec(CONV_HKDF_SALT.toByteArray(Charsets.UTF_8), HMAC_ALGORITHM))
        }
        val prk = extractMac.doFinal(ikm)

        val expandMac = Mac.getInstance(HMAC_ALGORITHM).apply {
            init(SecretKeySpec(prk, HMAC_ALGORITHM))
        }
        val okm = expandMac.doFinal("aes256gcm-key\u0001".toByteArray(Charsets.UTF_8))
        return SecretKeySpec(okm.copyOf(32), "AES")
    }

    private fun encryptWithAesGcmKey(plainText: String, key: SecretKey, prefix: String): String {
        val iv = ByteArray(GCM_IV_LENGTH)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH, iv))
        val cipherText = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + cipherText.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(cipherText, 0, combined, iv.size, cipherText.size)
        return prefix + Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decryptWithAesGcmKey(payloadWithPrefix: String, prefix: String, key: SecretKey): String {
        val base64Payload = payloadWithPrefix.removePrefix(prefix)
        val combined = Base64.decode(base64Payload, Base64.NO_WRAP)
        if (combined.size <= GCM_IV_LENGTH) {
            throw CryptoSecurityException("Encrypted payload is truncated or invalid")
        }
        val iv = ByteArray(GCM_IV_LENGTH)
        val rawCipher = ByteArray(combined.size - GCM_IV_LENGTH)
        System.arraycopy(combined, 0, iv, 0, GCM_IV_LENGTH)
        System.arraycopy(combined, GCM_IV_LENGTH, rawCipher, 0, rawCipher.size)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH, iv))
        val decryptedBytes = cipher.doFinal(rawCipher)
        return String(decryptedBytes, Charsets.UTF_8)
    }

    @Synchronized
    private fun getOrCreateKey(): SecretKey {
        try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply {
                load(null)
            }
            val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) {
                return existing
            }
            val keyGenerator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                ANDROID_KEYSTORE
            )
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
            keyGenerator.init(spec)
            return keyGenerator.generateKey()
        } catch (e: Exception) {
            val msg = "تعذر تهيئة مفتاح التشفير في Android Keystore: ${e.message}"
            Log.e(TAG, msg, e)
            _lastError.value = msg
            throw CryptoSecurityException(msg, e)
        }
    }

    /**
     * Encrypts plaintext for cross-device 1-to-1 messaging using the shared conversation key.
     */
    fun encryptForConversation(plainText: String, senderId: String, receiverId: String): String {
        if (plainText.isEmpty() || isEncrypted(plainText)) return plainText
        if (senderId.isBlank() || receiverId.isBlank()) {
            return encrypt(plainText)
        }
        return try {
            val key = deriveConversationKey(senderId, receiverId)
            encryptWithAesGcmKey(plainText, key, PREFIX_CONV)
        } catch (e: Exception) {
            val msg = "فشل تشفير الرسالة: ${e.message}"
            Log.e(TAG, msg, e)
            throw CryptoSecurityException(msg, e)
        }
    }

    /**
     * Decrypts cross-device `E2EE2::` payloads or legacy single-device `E2EE::` payloads.
     */
    fun decryptForConversation(cipherText: String, senderId: String, receiverId: String): String {
        return when {
            cipherText.startsWith(PREFIX_CONV) -> {
                if (senderId.isBlank() || receiverId.isBlank()) {
                    throw CryptoSecurityException("Missing participant IDs for conversation decryption")
                }
                try {
                    val key = deriveConversationKey(senderId, receiverId)
                    decryptWithAesGcmKey(cipherText, PREFIX_CONV, key)
                } catch (e: CryptoSecurityException) {
                    throw e
                } catch (e: Exception) {
                    throw CryptoSecurityException("تعذر فك تشفير الرسالة: ${e.message}", e)
                }
            }
            cipherText.startsWith(PREFIX) -> {
                try {
                    val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
                    val key = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
                        ?: throw CryptoSecurityException("Legacy Keystore key unavailable on this device")
                    decryptWithAesGcmKey(cipherText, PREFIX, key)
                } catch (e: CryptoSecurityException) {
                    throw e
                } catch (e: Exception) {
                    throw CryptoSecurityException("Legacy Keystore decryption mismatch: ${e.message}", e)
                }
            }
            else -> cipherText
        }
    }

    fun decryptResultForConversation(
        cipherText: String,
        senderId: String,
        receiverId: String
    ): Result<String> {
        return runCatching { decryptForConversation(cipherText, senderId, receiverId) }
    }

    /**
     * Encrypts plaintext into [IV + Ciphertext] Base64 string prefixed with "E2EE::".
     * Throws [CryptoSecurityException] on any Keystore or cipher failure without plaintext fallback.
     */
    fun encrypt(plainText: String): String {
        if (plainText.isEmpty()) return plainText
        return try {
            val key = getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
                ?: throw CryptoSecurityException("Android Keystore failed to provide GCM IV")
            if (iv.size != GCM_IV_LENGTH) {
                throw CryptoSecurityException("Unexpected GCM IV length: ${iv.size}")
            }
            val cipherText = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + cipherText.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(cipherText, 0, combined, iv.size, cipherText.size)
            PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (e: CryptoSecurityException) {
            throw e
        } catch (e: Exception) {
            val msg = "فشل التشفير المحلي عبر Android Keystore: ${e.message}"
            Log.e(TAG, msg, e)
            _lastError.value = msg
            throw CryptoSecurityException(msg, e)
        }
    }

    /**
     * Decrypts [E2EE::] AES-GCM payloads using Android Keystore.
     * Throws [CryptoSecurityException] on any integrity, key, or format error without plaintext fallback.
     */
    fun decrypt(cipherText: String): String {
        if (!cipherText.startsWith(PREFIX)) {
            return cipherText
        }
        return try {
            val key = getOrCreateKey()
            decryptWithAesGcmKey(cipherText, PREFIX, key)
        } catch (e: CryptoSecurityException) {
            throw e
        } catch (e: Exception) {
            val msg = "فشل فك التشفير المحلي — المفتاح غير مطابق أو البيانات تالفة: ${e.message}"
            Log.e(TAG, msg, e)
            _lastError.value = msg
            throw CryptoSecurityException(msg, e)
        }
    }

    fun decryptResult(cipherText: String): Result<String> {
        return runCatching { decrypt(cipherText) }
    }

    fun isEncrypted(content: String): Boolean =
        content.startsWith(PREFIX) || content.startsWith(PREFIX_CONV)
}
