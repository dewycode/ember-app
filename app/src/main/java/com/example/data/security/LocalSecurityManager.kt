package com.example.data.security

import android.content.Context
import android.content.ContextWrapper
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

private val Context.localSecurityDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ember_local_security"
)

private val Context.sessionPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ember_session"
)

enum class PersistedSessionMode {
    NONE,
    GUEST
}

/**
 * Persists whether the user deliberately entered Guest Mode so restarts restore Guest Mode offline
 * without requiring Firebase Authentication or creating a fake Firebase user.
 */
class AppSessionStore internal constructor(
    private val dataStore: DataStore<Preferences>
) {
    constructor(context: Context) : this(context.applicationContext.sessionPreferencesDataStore)

    private val modeKey = stringPreferencesKey("session_mode")

    val sessionMode: Flow<PersistedSessionMode> = dataStore.data.map { prefs ->
        when (prefs[modeKey]) {
            PersistedSessionMode.GUEST.name -> PersistedSessionMode.GUEST
            else -> PersistedSessionMode.NONE
        }
    }

    suspend fun setGuestMode(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[modeKey] = if (enabled) PersistedSessionMode.GUEST.name else PersistedSessionMode.NONE.name
        }
    }

    suspend fun clear() {
        dataStore.edit { prefs -> prefs.clear() }
    }
}

/**
 * Deliberately slow, per-PIN salted PBKDF2 hashing utility for device-local custom PINs.
 * Never persisted to Firestore or shared across devices.
 */
object PinHashUtil {
    private const val PREFIX_SHA256 = "pbkdf2_sha256"
    private const val PREFIX_SHA1 = "pbkdf2_sha1"
    private const val ALGORITHM_SHA256 = "PBKDF2WithHmacSHA256"
    private const val ALGORITHM_SHA1 = "PBKDF2WithHmacSHA1"
    const val DEFAULT_ITERATIONS = 120_000
    private const val MIN_ITERATIONS = 10_000
    private const val SALT_BYTES = 16
    private const val KEY_LENGTH_BITS = 256

    private val secureRandom = SecureRandom()

    fun hashPin(pin: String, iterations: Int = DEFAULT_ITERATIONS): String {
        require(pin.length == 4 && pin.all { it.isDigit() }) { "PIN must be 4 digits" }
        val effectiveIterations = iterations.coerceAtLeast(MIN_ITERATIONS)
        val salt = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(salt)

        val (prefix, derived) = deriveKeyWithPreferredAlgorithm(
            pin = pin,
            salt = salt,
            iterations = effectiveIterations
        )
        return "$prefix$$effectiveIterations$${salt.toHex()}$${derived.toHex()}"
    }

    fun verifyPin(pin: String, encodedRecord: String?): Boolean {
        if (encodedRecord.isNullOrBlank() || pin.length != 4 || !pin.all { it.isDigit() }) {
            return false
        }
        val parts = encodedRecord.split('$')
        if (parts.size != 4) return false

        val prefix = parts[0]
        val algorithm = when (prefix) {
            PREFIX_SHA256 -> ALGORITHM_SHA256
            PREFIX_SHA1 -> ALGORITHM_SHA1
            else -> return false
        }
        val iterations = parts[1].toIntOrNull()?.takeIf { it >= MIN_ITERATIONS } ?: return false
        val salt = parts[2].hexToBytesOrNull()?.takeIf { it.size >= SALT_BYTES } ?: return false
        val expectedHash = parts[3].hexToBytesOrNull()?.takeIf { it.isNotEmpty() } ?: return false

        val candidate = deriveKey(
            algorithm = algorithm,
            pin = pin,
            salt = salt,
            iterations = iterations,
            keyLengthBits = expectedHash.size * 8
        ) ?: return false

        return MessageDigest.isEqual(expectedHash, candidate)
    }

    private fun deriveKeyWithPreferredAlgorithm(
        pin: String,
        salt: ByteArray,
        iterations: Int
    ): Pair<String, ByteArray> {
        return try {
            val bytes = deriveKeyStrict(ALGORITHM_SHA256, pin, salt, iterations, KEY_LENGTH_BITS)
            PREFIX_SHA256 to bytes
        } catch (_: NoSuchAlgorithmException) {
            // API 24-25 fallback when PBKDF2WithHmacSHA256 is unavailable in the platform JCA provider.
            val bytes = deriveKeyStrict(ALGORITHM_SHA1, pin, salt, iterations, KEY_LENGTH_BITS)
            PREFIX_SHA1 to bytes
        }
    }

    private fun deriveKey(
        algorithm: String,
        pin: String,
        salt: ByteArray,
        iterations: Int,
        keyLengthBits: Int
    ): ByteArray? {
        return try {
            deriveKeyStrict(algorithm, pin, salt, iterations, keyLengthBits)
        } catch (_: Exception) {
            null
        }
    }

    private fun deriveKeyStrict(
        algorithm: String,
        pin: String,
        salt: ByteArray,
        iterations: Int,
        keyLengthBits: Int
    ): ByteArray {
        val factory = SecretKeyFactory.getInstance(algorithm)
        val chars = pin.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, keyLengthBits)
        return try {
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.hexToBytesOrNull(): ByteArray? {
        if (length == 0 || length % 2 != 0) return null
        return try {
            ByteArray(length / 2) { index ->
                substring(index * 2, index * 2 + 2).toInt(16).toByte()
            }
        } catch (_: NumberFormatException) {
            null
        }
    }
}

/**
 * Local-only DataStore persistence for hashed custom PIN records, keyed by ownerKey ("local_guest" or UID).
 * Keeps PIN credentials strictly on the current device and out of Firestore and cloud backups.
 */
class LocalSecurityStore internal constructor(
    private val dataStore: DataStore<Preferences>
) {
    constructor(context: Context) : this(context.applicationContext.localSecurityDataStore)

    private fun pinKey(uid: String) = stringPreferencesKey("pin_record_$uid")

    fun observeHasLocalPin(uid: String): Flow<Boolean> {
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(false)
        val key = pinKey(uid)
        return dataStore.data.map { prefs -> !prefs[key].isNullOrBlank() }
    }

    suspend fun hasLocalPin(uid: String): Boolean {
        if (uid.isBlank()) return false
        return observeHasLocalPin(uid).first()
    }

    suspend fun savePin(uid: String, pin: String) {
        require(uid.isNotBlank()) { "User ID required to store local PIN" }
        val encoded = withContext(Dispatchers.Default) {
            PinHashUtil.hashPin(pin)
        }
        val key = pinKey(uid)
        dataStore.edit { prefs ->
            prefs[key] = encoded
        }
    }

    suspend fun verifyPin(uid: String, pin: String): Boolean {
        if (uid.isBlank()) return false
        val encoded = dataStore.data.first()[pinKey(uid)] ?: return false
        return withContext(Dispatchers.Default) {
            PinHashUtil.verifyPin(pin, encoded)
        }
    }

    suspend fun migratePinIfTargetEmpty(fromOwnerKey: String, toOwnerKey: String) {
        if (fromOwnerKey.isBlank() || toOwnerKey.isBlank() || fromOwnerKey == toOwnerKey) return
        val fromKey = pinKey(fromOwnerKey)
        val toKey = pinKey(toOwnerKey)
        dataStore.edit { prefs ->
            val sourcePin = prefs[fromKey]
            val targetPin = prefs[toKey]
            if (!sourcePin.isNullOrBlank() && targetPin.isNullOrBlank()) {
                prefs[toKey] = sourcePin
            }
        }
    }

    suspend fun clearPin(uid: String) {
        if (uid.isBlank()) return
        val key = pinKey(uid)
        dataStore.edit { prefs ->
            prefs.remove(key)
        }
    }

    internal suspend fun readRawPinRecord(uid: String): String? {
        if (uid.isBlank()) return null
        return dataStore.data.first()[pinKey(uid)]
    }

    internal suspend fun restoreRawPinRecord(uid: String, encodedRecord: String) {
        if (uid.isBlank() || encodedRecord.isBlank()) return
        val key = pinKey(uid)
        dataStore.edit { prefs ->
            prefs[key] = encodedRecord
        }
    }

    suspend fun clearAll() {
        dataStore.edit { prefs ->
            prefs.clear()
        }
    }
}

/**
 * Determines whether in-app safeguard locks should prompt on this device without locking out
 * users who migrated from legacy cloud PINs or signed into a second device without a local PIN.
 */
object LockPolicy {
    fun hasActiveLock(
        inAppSettingsLock: Boolean,
        biometricLockEnabled: Boolean,
        hasLocalPin: Boolean,
        canUseDeviceAuth: Boolean
    ): Boolean {
        if (!inAppSettingsLock) return false
        return (biometricLockEnabled && canUseDeviceAuth) || hasLocalPin
    }

    fun shouldUseDeviceCredentialFirst(
        biometricLockEnabled: Boolean,
        canUseDeviceAuth: Boolean
    ): Boolean = biometricLockEnabled && canUseDeviceAuth
}

enum class DeviceAuthCapability {
    BIOMETRIC_READY,
    BIOMETRIC_UNENROLLED,
    DEVICE_CREDENTIAL_ONLY,
    UNAVAILABLE;

    val canAuthenticate: Boolean
        get() = this == BIOMETRIC_READY || this == DEVICE_CREDENTIAL_ONLY

    val hasEnrolledBiometric: Boolean
        get() = this == BIOMETRIC_READY
}

object DeviceAuthHelper {
    private const val ALLOWED_AUTHENTICATORS =
        BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL

    private const val BIOMETRIC_ONLY_AUTHENTICATORS =
        BiometricManager.Authenticators.BIOMETRIC_WEAK

    private const val DEVICE_CREDENTIAL_ONLY_AUTHENTICATORS =
        BiometricManager.Authenticators.DEVICE_CREDENTIAL

    fun resolveCapability(
        biometricResult: Int,
        deviceCredentialResult: Int
    ): DeviceAuthCapability = when {
        biometricResult == BiometricManager.BIOMETRIC_SUCCESS ->
            DeviceAuthCapability.BIOMETRIC_READY
        deviceCredentialResult == BiometricManager.BIOMETRIC_SUCCESS ->
            DeviceAuthCapability.DEVICE_CREDENTIAL_ONLY
        biometricResult == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ->
            DeviceAuthCapability.BIOMETRIC_UNENROLLED
        else ->
            DeviceAuthCapability.UNAVAILABLE
    }

    fun probeCapability(context: Context): DeviceAuthCapability {
        return runCatching {
            val manager = BiometricManager.from(context)
            val biometricResult = manager.canAuthenticate(BIOMETRIC_ONLY_AUTHENTICATORS)
            val deviceCredentialResult = manager.canAuthenticate(DEVICE_CREDENTIAL_ONLY_AUTHENTICATORS)
            resolveCapability(biometricResult, deviceCredentialResult)
        }.getOrDefault(DeviceAuthCapability.UNAVAILABLE)
    }

    fun canUseBiometrics(context: Context): Boolean =
        probeCapability(context) == DeviceAuthCapability.BIOMETRIC_READY

    fun canUseDeviceCredential(context: Context): Boolean {
        return runCatching {
            BiometricManager.from(context).canAuthenticate(DEVICE_CREDENTIAL_ONLY_AUTHENTICATORS) ==
                BiometricManager.BIOMETRIC_SUCCESS
        }.getOrDefault(false)
    }

    fun canUseDeviceAuthentication(context: Context): Boolean {
        return probeCapability(context).canAuthenticate
    }

    fun authenticateWithDeviceCredential(
        context: Context,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onFallbackToPin: () -> Unit,
        onCancel: () -> Unit = {},
        onError: (String) -> Unit
    ) {
        val activity = context.findFragmentActivity()
        if (activity == null || !canUseDeviceAuthentication(context)) {
            onFallbackToPin()
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    when (errorCode) {
                        BiometricPrompt.ERROR_USER_CANCELED,
                        BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                        BiometricPrompt.ERROR_CANCELED -> onCancel()

                        BiometricPrompt.ERROR_HW_NOT_PRESENT,
                        BiometricPrompt.ERROR_HW_UNAVAILABLE,
                        BiometricPrompt.ERROR_NO_BIOMETRICS,
                        BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL -> onFallbackToPin()

                        else -> onError(errString.toString())
                    }
                }
            }
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(ALLOWED_AUTHENTICATORS)
            .build()

        prompt.authenticate(promptInfo)
    }
}

tailrec fun Context?.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}
