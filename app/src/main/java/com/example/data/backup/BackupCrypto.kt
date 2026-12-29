package com.example.data.backup

import android.util.Base64
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import java.security.NoSuchAlgorithmException
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cryptographic envelope encoder/decoder for WILLGUARD offline backups.
 *
 * Security properties:
 * - Key derivation uses PBKDF2WithHmacSHA256 (210,000 iterations) with a 16-byte CSPRNG salt
 *   (falling back cleanly to PBKDF2WithHmacSHA1 with 310,000 iterations only on API 24-25 devices
 *   where the platform JCA provider lacks SHA-256 PBKDF2).
 * - Encryption uses authenticated AES-256-GCM with a unique 12-byte CSPRNG nonce and 128-bit tag.
 * - The exact serialized UTF-8 header bytes are passed as GCM Additional Authenticated Data (AAD),
 *   so any modification to version, schema, timestamp, or KDF/cipher metadata fails tag verification.
 * - Zero hardcoded keys, zero Android Keystore binding (portable across Android installations),
 *   zero logging of passwords, derived keys, or plaintext contents.
 * - Password character arrays and derived key byte arrays are zeroed in finally blocks.
 */
object BackupCrypto {

    private val secureRandom = SecureRandom()

    data class EncryptOptions(
        val appVersionName: String,
        val createdAtMs: Long,
        val dbSchemaVersion: Int = BackupFormatConstants.CURRENT_DB_SCHEMA_VERSION,
        val kdfIterationsOverride: Int? = null
    )

    data class DecryptedEnvelope(
        val header: BackupHeader,
        val plaintextBytes: ByteArray
    )

    data class WriteResult(
        val header: BackupHeader,
        val bytesWritten: Long
    )

    fun encryptToStream(
        plaintextBytes: ByteArray,
        password: CharArray,
        outputStream: OutputStream,
        options: EncryptOptions
    ): WriteResult {
        if (password.isEmpty()) {
            throw BackupException.InvalidPassword("Backup password cannot be empty.")
        }
        if (plaintextBytes.size > BackupFormatConstants.MAX_PAYLOAD_BYTES) {
            throw BackupException.FileTooLarge("Backup data exceeds the 32 MB limit.")
        }

        val salt = ByteArray(BackupFormatConstants.SALT_BYTES).also { secureRandom.nextBytes(it) }
        val nonce = ByteArray(BackupFormatConstants.NONCE_BYTES).also { secureRandom.nextBytes(it) }

        val (algorithm, iterations, derivedKeyBytes) = try {
            deriveKeyForExport(password, salt, options.kdfIterationsOverride)
        } catch (e: GeneralSecurityException) {
            throw BackupException.CryptoUnavailable("Password key derivation is unavailable on this device.", e)
        }

        val header = BackupHeader(
            magic = BackupFormatConstants.HEADER_MAGIC,
            formatVersion = BackupFormatConstants.CURRENT_FORMAT_VERSION,
            appBackupVersion = BackupFormatConstants.CURRENT_APP_BACKUP_VERSION,
            appVersionName = options.appVersionName.ifBlank { "1.0" }.take(32),
            createdAtMs = options.createdAtMs,
            dbSchemaVersion = options.dbSchemaVersion,
            kdf = BackupKdfParams(
                algorithm = algorithm,
                iterations = iterations,
                saltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP),
                keyLengthBits = BackupFormatConstants.KEY_LENGTH_BITS
            ),
            cipher = BackupCipherParams(
                algorithm = BackupFormatConstants.CIPHER_ALGORITHM,
                nonceBase64 = Base64.encodeToString(nonce, Base64.NO_WRAP),
                tagLengthBits = BackupFormatConstants.GCM_TAG_BITS
            ),
            payloadEncoding = BackupFormatConstants.PAYLOAD_ENCODING
        )

        val headerBytes = encodeHeader(header).toByteArray(Charsets.UTF_8)
        if (headerBytes.size > BackupFormatConstants.MAX_HEADER_BYTES) {
            derivedKeyBytes.fill(0)
            throw BackupException.CryptoUnavailable("Backup header exceeded maximum size.")
        }

        val ciphertext = try {
            val secretKey = SecretKeySpec(derivedKeyBytes, "AES")
            val cipher = Cipher.getInstance(BackupFormatConstants.CIPHER_ALGORITHM)
            cipher.init(
                Cipher.ENCRYPT_MODE,
                secretKey,
                GCMParameterSpec(BackupFormatConstants.GCM_TAG_BITS, nonce)
            )
            // Bind header metadata cryptographically so version/KDF/timestamp tampering fails auth.
            cipher.updateAAD(headerBytes)
            cipher.doFinal(plaintextBytes)
        } catch (e: GeneralSecurityException) {
            throw BackupException.CryptoUnavailable("AES-256-GCM encryption failed on this device.", e)
        } finally {
            derivedKeyBytes.fill(0)
        }

        val out = DataOutputStream(outputStream.buffered())
        out.write(BackupFormatConstants.CONTAINER_MAGIC)
        out.writeInt(headerBytes.size)
        out.write(headerBytes)
        out.write(ciphertext)
        out.flush()

        val totalWritten = BackupFormatConstants.CONTAINER_MAGIC.size.toLong() +
            4L +
            headerBytes.size.toLong() +
            ciphertext.size.toLong()

        return WriteResult(header = header, bytesWritten = totalWritten)
    }

    /**
     * Reads and validates only the unencrypted container header without decrypting the payload.
     * Useful to reject non-backup files or unsupported versions before asking the user for a password.
     */
    fun inspectHeader(inputStream: InputStream): BackupHeader {
        val dataIn = DataInputStream(inputStream.buffered())
        val (header, _) = readAndValidateHeader(dataIn)
        return header
    }

    /**
     * Reads container header, validates version/KDF/cipher metadata, derives the key from [password],
     * verifies the AES-256-GCM authentication tag (over header AAD + ciphertext), and returns plaintext bytes.
     */
    fun decryptFromStream(
        inputStream: InputStream,
        password: CharArray
    ): DecryptedEnvelope {
        if (password.isEmpty()) {
            throw BackupException.InvalidPassword("Enter your backup password.")
        }

        val dataIn = DataInputStream(inputStream.buffered())
        val (header, headerBytes) = readAndValidateHeader(dataIn)

        val maxCiphertextBytes = BackupFormatConstants.MAX_BACKUP_FILE_BYTES -
            BackupFormatConstants.CONTAINER_MAGIC.size - 4 - headerBytes.size
        val ciphertext = readBoundedBytes(dataIn, maxCiphertextBytes)

        val minCiphertextBytes = BackupFormatConstants.GCM_TAG_BITS / 8
        if (ciphertext.size < minCiphertextBytes) {
            throw BackupException.CorruptedFile("Backup file appears truncated or incomplete.")
        }

        val salt = decodeBase64Strict(header.kdf.saltBase64)
            ?: throw BackupException.CorruptedFile("Backup salt metadata is invalid.")
        if (salt.size < BackupFormatConstants.SALT_BYTES) {
            throw BackupException.CorruptedFile("Backup salt metadata is invalid.")
        }

        val nonce = decodeBase64Strict(header.cipher.nonceBase64)
            ?: throw BackupException.CorruptedFile("Backup nonce metadata is invalid.")
        if (nonce.size != BackupFormatConstants.NONCE_BYTES) {
            throw BackupException.CorruptedFile("Backup nonce metadata is invalid.")
        }

        val derivedKeyBytes = try {
            deriveKeyStrict(
                algorithm = header.kdf.algorithm,
                password = password,
                salt = salt,
                iterations = header.kdf.iterations,
                keyLengthBits = header.kdf.keyLengthBits
            )
        } catch (e: NoSuchAlgorithmException) {
            throw BackupException.UnsupportedVersion("This device does not support ${header.kdf.algorithm}.")
        } catch (e: GeneralSecurityException) {
            throw BackupException.CryptoUnavailable("Unable to derive backup decryption key.", e)
        }

        val plaintext = try {
            val secretKey = SecretKeySpec(derivedKeyBytes, "AES")
            val cipher = Cipher.getInstance(BackupFormatConstants.CIPHER_ALGORITHM)
            cipher.init(
                Cipher.DECRYPT_MODE,
                secretKey,
                GCMParameterSpec(header.cipher.tagLengthBits, nonce)
            )
            cipher.updateAAD(headerBytes)
            cipher.doFinal(ciphertext)
        } catch (_: AEADBadTagException) {
            throw BackupException.InvalidPassword("Incorrect password or backup file has been modified.")
        } catch (e: GeneralSecurityException) {
            throw BackupException.CorruptedFile("Backup decryption failed. File may be damaged.")
        } finally {
            derivedKeyBytes.fill(0)
        }

        if (plaintext.size > BackupFormatConstants.MAX_PAYLOAD_BYTES) {
            plaintext.fill(0)
            throw BackupException.FileTooLarge("Decrypted payload exceeds the 32 MB safety limit.")
        }

        return DecryptedEnvelope(header = header, plaintextBytes = plaintext)
    }

    private fun readAndValidateHeader(dataIn: DataInputStream): Pair<BackupHeader, ByteArray> {
        val magic = ByteArray(BackupFormatConstants.CONTAINER_MAGIC.size)
        try {
            dataIn.readFully(magic)
        } catch (_: EOFException) {
            throw BackupException.CorruptedFile("File is too small to be a WILLGUARD backup.")
        } catch (e: IOException) {
            throw BackupException.CorruptedFile("Unable to read backup header.")
        }

        if (!magic.contentEquals(BackupFormatConstants.CONTAINER_MAGIC)) {
            throw BackupException.CorruptedFile("Selected file is not a valid WILLGUARD encrypted backup (.wgb).")
        }

        val headerLen = try {
            dataIn.readInt()
        } catch (_: EOFException) {
            throw BackupException.CorruptedFile("Backup header length is missing.")
        }
        if (headerLen <= 0 || headerLen > BackupFormatConstants.MAX_HEADER_BYTES) {
            throw BackupException.CorruptedFile("Backup header length is invalid.")
        }

        val headerBytes = ByteArray(headerLen)
        try {
            dataIn.readFully(headerBytes)
        } catch (_: EOFException) {
            throw BackupException.CorruptedFile("Backup header is truncated.")
        }

        val header = parseAndValidateHeader(String(headerBytes, Charsets.UTF_8))
        return header to headerBytes
    }

    private fun readBoundedBytes(input: InputStream, maxBytes: Int): ByteArray {
        val buffer = ByteArray(16 * 1024)
        val out = ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw BackupException.FileTooLarge()
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun encodeHeader(header: BackupHeader): String {
        val kdfJson = JSONObject().apply {
            put("algorithm", header.kdf.algorithm)
            put("iterations", header.kdf.iterations)
            put("salt", header.kdf.saltBase64)
            put("keyLengthBits", header.kdf.keyLengthBits)
        }
        val cipherJson = JSONObject().apply {
            put("algorithm", header.cipher.algorithm)
            put("nonce", header.cipher.nonceBase64)
            put("tagLengthBits", header.cipher.tagLengthBits)
        }
        return JSONObject().apply {
            put("magic", header.magic)
            put("formatVersion", header.formatVersion)
            put("appBackupVersion", header.appBackupVersion)
            put("appVersionName", header.appVersionName)
            put("createdAtMs", header.createdAtMs)
            put("dbSchemaVersion", header.dbSchemaVersion)
            put("kdf", kdfJson)
            put("cipher", cipherJson)
            put("payloadEncoding", header.payloadEncoding)
        }.toString()
    }

    internal fun parseAndValidateHeader(jsonText: String): BackupHeader {
        val json = try {
            JSONObject(jsonText)
        } catch (_: Exception) {
            throw BackupException.CorruptedFile("Backup header JSON is malformed.")
        }

        val magic = json.optString("magic", "")
        if (magic != BackupFormatConstants.HEADER_MAGIC) {
            throw BackupException.CorruptedFile("Backup header identifier does not match WILLGUARD.")
        }

        if (!json.has("formatVersion")) {
            throw BackupException.CorruptedFile("Backup format version is missing.")
        }
        val formatVersion = json.optInt("formatVersion", -1)
        if (formatVersion != BackupFormatConstants.CURRENT_FORMAT_VERSION) {
            throw BackupException.UnsupportedVersion(
                "Unsupported backup format version ($formatVersion). Please update WILLGUARD to restore this file."
            )
        }

        val appBackupVersion = json.optInt("appBackupVersion", -1)
        if (appBackupVersion <= 0 || appBackupVersion > BackupFormatConstants.CURRENT_APP_BACKUP_VERSION) {
            throw BackupException.UnsupportedVersion(
                "Unsupported app backup version ($appBackupVersion). Please update WILLGUARD to restore this file."
            )
        }

        val dbSchemaVersion = json.optInt("dbSchemaVersion", -1)
        if (dbSchemaVersion < BackupFormatConstants.MIN_SUPPORTED_DB_SCHEMA_VERSION ||
            dbSchemaVersion > BackupFormatConstants.CURRENT_DB_SCHEMA_VERSION
        ) {
            throw BackupException.UnsupportedVersion(
                "Backup database schema v$dbSchemaVersion is incompatible with this version of WILLGUARD (v${BackupFormatConstants.CURRENT_DB_SCHEMA_VERSION})."
            )
        }

        val payloadEncoding = json.optString("payloadEncoding", "")
        if (payloadEncoding != BackupFormatConstants.PAYLOAD_ENCODING) {
            throw BackupException.UnsupportedVersion("Unsupported payload encoding ($payloadEncoding).")
        }

        val createdAtMs = json.optLong("createdAtMs", -1L)
        if (createdAtMs <= 0L) {
            throw BackupException.CorruptedFile("Backup creation timestamp is invalid.")
        }

        val kdfObj = json.optJSONObject("kdf")
            ?: throw BackupException.CorruptedFile("Backup KDF metadata is missing.")
        val kdfAlgorithm = kdfObj.optString("algorithm", "")
        if (kdfAlgorithm != BackupFormatConstants.KDF_SHA256 &&
            kdfAlgorithm != BackupFormatConstants.KDF_SHA1_LEGACY
        ) {
            throw BackupException.UnsupportedVersion("Unsupported key derivation algorithm ($kdfAlgorithm).")
        }
        val iterations = kdfObj.optInt("iterations", -1)
        if (iterations < BackupFormatConstants.MIN_ACCEPTED_ITERATIONS ||
            iterations > BackupFormatConstants.MAX_ACCEPTED_ITERATIONS
        ) {
            throw BackupException.CorruptedFile("Backup KDF iteration parameter is outside safe bounds.")
        }
        val saltBase64 = kdfObj.optString("salt", "")
        val keyLengthBits = kdfObj.optInt("keyLengthBits", -1)
        if (keyLengthBits != BackupFormatConstants.KEY_LENGTH_BITS) {
            throw BackupException.UnsupportedVersion("Unsupported backup key length ($keyLengthBits bits).")
        }

        val cipherObj = json.optJSONObject("cipher")
            ?: throw BackupException.CorruptedFile("Backup cipher metadata is missing.")
        val cipherAlgorithm = cipherObj.optString("algorithm", "")
        if (cipherAlgorithm != BackupFormatConstants.CIPHER_ALGORITHM) {
            throw BackupException.UnsupportedVersion("Unsupported backup cipher ($cipherAlgorithm).")
        }
        val nonceBase64 = cipherObj.optString("nonce", "")
        val tagLengthBits = cipherObj.optInt("tagLengthBits", -1)
        if (tagLengthBits != BackupFormatConstants.GCM_TAG_BITS) {
            throw BackupException.UnsupportedVersion("Unsupported GCM tag length ($tagLengthBits bits).")
        }

        return BackupHeader(
            magic = magic,
            formatVersion = formatVersion,
            appBackupVersion = appBackupVersion,
            appVersionName = json.optString("appVersionName", "1.0").take(32),
            createdAtMs = createdAtMs,
            dbSchemaVersion = dbSchemaVersion,
            kdf = BackupKdfParams(
                algorithm = kdfAlgorithm,
                iterations = iterations,
                saltBase64 = saltBase64,
                keyLengthBits = keyLengthBits
            ),
            cipher = BackupCipherParams(
                algorithm = cipherAlgorithm,
                nonceBase64 = nonceBase64,
                tagLengthBits = tagLengthBits
            ),
            payloadEncoding = payloadEncoding
        )
    }

    private fun deriveKeyForExport(
        password: CharArray,
        salt: ByteArray,
        iterationsOverride: Int?
    ): Triple<String, Int, ByteArray> {
        val sha256Iterations = iterationsOverride ?: BackupFormatConstants.DEFAULT_KDF_SHA256_ITERATIONS
        return try {
            val key = deriveKeyStrict(
                algorithm = BackupFormatConstants.KDF_SHA256,
                password = password,
                salt = salt,
                iterations = sha256Iterations,
                keyLengthBits = BackupFormatConstants.KEY_LENGTH_BITS
            )
            Triple(BackupFormatConstants.KDF_SHA256, sha256Iterations, key)
        } catch (_: NoSuchAlgorithmException) {
            // API 24-25 compatibility fallback when PBKDF2WithHmacSHA256 is absent.
            val sha1Iterations = iterationsOverride ?: BackupFormatConstants.DEFAULT_KDF_SHA1_ITERATIONS
            val key = deriveKeyStrict(
                algorithm = BackupFormatConstants.KDF_SHA1_LEGACY,
                password = password,
                salt = salt,
                iterations = sha1Iterations,
                keyLengthBits = BackupFormatConstants.KEY_LENGTH_BITS
            )
            Triple(BackupFormatConstants.KDF_SHA1_LEGACY, sha1Iterations, key)
        }
    }

    private fun deriveKeyStrict(
        algorithm: String,
        password: CharArray,
        salt: ByteArray,
        iterations: Int,
        keyLengthBits: Int
    ): ByteArray {
        val factory = SecretKeyFactory.getInstance(algorithm)
        val spec = PBEKeySpec(password, salt, iterations, keyLengthBits)
        return try {
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun decodeBase64Strict(encoded: String): ByteArray? {
        if (encoded.isBlank()) return null
        return try {
            Base64.decode(encoded, Base64.NO_WRAP)
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
