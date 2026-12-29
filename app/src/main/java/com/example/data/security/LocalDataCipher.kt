package com.example.data.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

sealed class DecryptionResult {
    data class Success(val value: String) : DecryptionResult()
    data class Error(val rawPayload: String) : DecryptionResult()
}

interface FieldCipher {
    fun encrypt(plaintext: String): String
    fun decrypt(payload: String): String
    fun decryptWithStatus(payload: String): DecryptionResult =
        DecryptionResult.Success(decrypt(payload))
}

/**
 * Encrypts sensitive local Room fields (journal titles/bodies/moods, reset reflections, support notes)
 * using a hardware-backed AES-256-GCM key stored in AndroidKeyStore.
 */
class AndroidKeystoreFieldCipher(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) : FieldCipher {

    private val keyLock = Any()

    override fun encrypt(plaintext: String): String {
        if (plaintext.isEmpty()) return ""
        return try {
            val key = getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val ctB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
            "$PREFIX_ANDROID_V1$ivB64:$ctB64"
        } catch (e: Exception) {
            runCatching { Log.e(TAG, "Encryption failed (${e.javaClass.simpleName}); refusing to persist unencrypted payload") }
            throw IllegalStateException("Local encryption unavailable on this device", e)
        }
    }

    override fun decrypt(payload: String): String = when (val res = decryptWithStatus(payload)) {
        is DecryptionResult.Success -> res.value
        is DecryptionResult.Error -> ""
    }

    override fun decryptWithStatus(payload: String): DecryptionResult {
        if (payload.isEmpty()) return DecryptionResult.Success("")
        if (!payload.startsWith(PREFIX_ANDROID_V1)) {
            return if (payload.startsWith(ENCRYPTED_PREFIX_GENERIC)) {
                DecryptionResult.Error(payload)
            } else {
                // Legacy plaintext row stored before field encryption was enabled.
                DecryptionResult.Success(payload)
            }
        }
        val body = payload.removePrefix(PREFIX_ANDROID_V1)
        val sep = body.indexOf(':')
        if (sep <= 0 || sep >= body.lastIndex) return DecryptionResult.Error(payload)
        return try {
            val iv = Base64.decode(body.substring(0, sep), Base64.NO_WRAP)
            val encrypted = Base64.decode(body.substring(sep + 1), Base64.NO_WRAP)
            val key = getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            DecryptionResult.Success(String(cipher.doFinal(encrypted), Charsets.UTF_8))
        } catch (e: GeneralSecurityException) {
            runCatching { Log.w(TAG, "Failed to decrypt local record payload (${e.javaClass.simpleName})") }
            DecryptionResult.Error(payload)
        } catch (e: IllegalArgumentException) {
            runCatching { Log.w(TAG, "Malformed encrypted payload (${e.javaClass.simpleName})") }
            DecryptionResult.Error(payload)
        } catch (e: RuntimeException) {
            runCatching { Log.w(TAG, "Unexpected decryption failure (${e.javaClass.simpleName})") }
            DecryptionResult.Error(payload)
        }
    }

    private fun getOrCreateKey(): SecretKey {
        synchronized(keyLock) {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = keyStore.getKey(keyAlias, null) as? SecretKey
            if (existing != null) return existing

            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
            keyGen.init(spec)
            return keyGen.generateKey()
        }
    }

    companion object {
        private const val TAG = "LocalDataCipher"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val DEFAULT_KEY_ALIAS = "ember_local_field_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        const val PREFIX_ANDROID_V1 = "enc:v1:"
        private const val ENCRYPTED_PREFIX_GENERIC = "enc:"
    }
}

/**
 * Pure-JVM AES-256-GCM cipher for local unit testing where AndroidKeyStore is not mounted.
 */
class SoftwareAesFieldCipher(
    keyBytes: ByteArray = ByteArray(32).also { SecureRandom().nextBytes(it) }
) : FieldCipher {
    private val secretKey = SecretKeySpec(keyBytes.copyOf(32), "AES")
    private val random = SecureRandom()

    override fun encrypt(plaintext: String): String {
        if (plaintext.isEmpty()) return ""
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return "$PREFIX_SW_V1${iv.toHex()}:${encrypted.toHex()}"
    }

    override fun decrypt(payload: String): String = when (val res = decryptWithStatus(payload)) {
        is DecryptionResult.Success -> res.value
        is DecryptionResult.Error -> ""
    }

    override fun decryptWithStatus(payload: String): DecryptionResult {
        if (payload.isEmpty()) return DecryptionResult.Success("")
        if (!payload.startsWith(PREFIX_SW_V1)) {
            return if (payload.startsWith(ENCRYPTED_PREFIX_GENERIC)) {
                DecryptionResult.Error(payload)
            } else {
                DecryptionResult.Success(payload)
            }
        }
        val body = payload.removePrefix(PREFIX_SW_V1)
        val sep = body.indexOf(':')
        if (sep <= 0 || sep >= body.lastIndex) return DecryptionResult.Error(payload)
        return try {
            val iv = body.substring(0, sep).hexToBytes()
            val ct = body.substring(sep + 1).hexToBytes()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
            DecryptionResult.Success(String(cipher.doFinal(ct), Charsets.UTF_8))
        } catch (_: Exception) {
            DecryptionResult.Error(payload)
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
    private fun String.hexToBytes(): ByteArray =
        ByteArray(length / 2) { idx -> substring(idx * 2, idx * 2 + 2).toInt(16).toByte() }

    companion object {
        const val PREFIX_SW_V1 = "enc:sw1:"
        private const val ENCRYPTED_PREFIX_GENERIC = "enc:"
    }
}
