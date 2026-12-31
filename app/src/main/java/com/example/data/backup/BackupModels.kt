package com.example.data.backup

import com.example.data.model.AccountabilityConfig
import com.example.data.model.Challenge
import com.example.data.model.CommitmentConfig
import com.example.data.model.DnsProtectionConfig
import com.example.data.model.DnsRuleRecord
import com.example.data.model.HabitDay
import com.example.data.model.JournalEntry
import com.example.data.model.KeywordRuleRecord
import com.example.data.model.StreakRun
import com.example.data.model.StudyChapter
import com.example.data.model.StudyCheckpoint
import com.example.data.model.StudyPaper
import com.example.data.model.StudyPreferences
import com.example.data.model.StudySession
import com.example.data.model.StudySubject
import com.example.data.model.SupportSession
import com.example.data.model.TimeDelayDisableRequest
import com.example.data.model.UserProfile

/**
 * Constants and immutable contracts for WILLGUARD's versioned, encrypted, offline backup format.
 *
 * File container layout:
 *  - Bytes 0..7   : Magic bytes ("WGBKP\u0000\u0001\n")
 *  - Bytes 8..11  : Big-endian int32 header byte length (1..16_384)
 *  - Next N bytes : UTF-8 JSON [BackupHeader] (also passed as AES-256-GCM AAD)
 *  - Remainder    : Raw AES-256-GCM ciphertext + 16-byte authentication tag
 */
object BackupFormatConstants {
    val CONTAINER_MAGIC = byteArrayOf(
        'W'.code.toByte(),
        'G'.code.toByte(),
        'B'.code.toByte(),
        'K'.code.toByte(),
        'P'.code.toByte(),
        0x00,
        0x01,
        '\n'.code.toByte()
    )

    const val HEADER_MAGIC = "WILLGUARD_BACKUP"
    const val CURRENT_FORMAT_VERSION = 1
    const val CURRENT_APP_BACKUP_VERSION = 2
    const val CURRENT_DB_SCHEMA_VERSION = 5
    const val MIN_SUPPORTED_DB_SCHEMA_VERSION = 1

    const val PAYLOAD_ENCODING = "UTF-8/JSON"
    const val FILE_EXTENSION = "wgb"
    const val MIME_TYPE = "application/octet-stream"

    const val MAX_HEADER_BYTES = 16 * 1024
    const val MAX_BACKUP_FILE_BYTES = 32 * 1024 * 1024
    const val MAX_PAYLOAD_BYTES = 32 * 1024 * 1024

    const val KDF_SHA256 = "PBKDF2WithHmacSHA256"
    const val KDF_SHA1_LEGACY = "PBKDF2WithHmacSHA1"
    const val DEFAULT_KDF_SHA256_ITERATIONS = 210_000
    const val DEFAULT_KDF_SHA1_ITERATIONS = 310_000
    const val MIN_ACCEPTED_ITERATIONS = 100_000
    const val MAX_ACCEPTED_ITERATIONS = 1_000_000
    const val SALT_BYTES = 16
    const val KEY_LENGTH_BITS = 256

    const val CIPHER_ALGORITHM = "AES/GCM/NoPadding"
    const val NONCE_BYTES = 12
    const val GCM_TAG_BITS = 128

    const val MIN_PASSWORD_LENGTH = 8
    const val MAX_PASSWORD_LENGTH = 128
}

data class BackupKdfParams(
    val algorithm: String,
    val iterations: Int,
    val saltBase64: String,
    val keyLengthBits: Int
)

data class BackupCipherParams(
    val algorithm: String,
    val nonceBase64: String,
    val tagLengthBits: Int
)

data class BackupHeader(
    val magic: String = BackupFormatConstants.HEADER_MAGIC,
    val formatVersion: Int = BackupFormatConstants.CURRENT_FORMAT_VERSION,
    val appBackupVersion: Int = BackupFormatConstants.CURRENT_APP_BACKUP_VERSION,
    val appVersionName: String,
    val createdAtMs: Long,
    val dbSchemaVersion: Int = BackupFormatConstants.CURRENT_DB_SCHEMA_VERSION,
    val kdf: BackupKdfParams,
    val cipher: BackupCipherParams,
    val payloadEncoding: String = BackupFormatConstants.PAYLOAD_ENCODING
)

/**
 * Fully validated, immutable backup payload held strictly in memory before any database write.
 * Sensitive user fields ([StreakRun.reflectionNote], [JournalEntry.title]/[body]/[mood]/[dueTimeLabel],
 * [SupportSession.outcomeNote]) are stored in plaintext strictly inside this transient object
 * (which came from decrypting the backup envelope) and are immediately re-encrypted with the
 * destination installation's [com.example.data.security.FieldCipher] during transactional restore.
 */
data class BackupPayload(
    val profile: UserProfile?,
    val habitDays: List<HabitDay>,
    val streakRuns: List<StreakRun>,
    val journalEntries: List<JournalEntry>,
    val supportSessions: List<SupportSession>,
    val challenges: List<Challenge>,
    val commitmentConfig: CommitmentConfig?,
    val dnsProtectionConfig: DnsProtectionConfig?,
    val dnsCustomRules: List<DnsRuleRecord>,
    val keywordRules: List<KeywordRuleRecord>,
    val accountabilityConfig: AccountabilityConfig?,
    val timeDelayRequests: List<TimeDelayDisableRequest>,
    val studySubjects: List<StudySubject> = emptyList(),
    val studyPapers: List<StudyPaper> = emptyList(),
    val studyChapters: List<StudyChapter> = emptyList(),
    val studyCheckpoints: List<StudyCheckpoint> = emptyList(),
    val studySessions: List<StudySession> = emptyList(),
    val studyPreferences: StudyPreferences? = null,
    val pinExcluded: Boolean = true
) {
    val totalRecordCount: Int
        get() = (if (profile != null) 1 else 0) +
            habitDays.size +
            streakRuns.size +
            journalEntries.size +
            supportSessions.size +
            challenges.size +
            (if (commitmentConfig != null) 1 else 0) +
            (if (dnsProtectionConfig != null) 1 else 0) +
            dnsCustomRules.size +
            keywordRules.size +
            (if (accountabilityConfig != null) 1 else 0) +
            timeDelayRequests.size +
            studySubjects.size +
            studyPapers.size +
            studyChapters.size +
            studyCheckpoints.size +
            studySessions.size +
            (if (studyPreferences != null) 1 else 0)
}

data class BackupPreviewSummary(
    val createdAtMs: Long,
    val formatVersion: Int,
    val appBackupVersion: Int,
    val appVersionName: String,
    val dbSchemaVersion: Int,
    val hasProfile: Boolean,
    val displayName: String,
    val habitDayCount: Int,
    val streakRunCount: Int,
    val journalEntryCount: Int,
    val noteCount: Int,
    val taskCount: Int,
    val scheduleCount: Int,
    val supportSessionCount: Int,
    val challengeCount: Int,
    val hasCommitment: Boolean,
    val dnsRuleCount: Int,
    val keywordRuleCount: Int,
    val hasDnsConfig: Boolean,
    val hasAccountabilityConfig: Boolean,
    val timeDelayRequestCount: Int,
    val studySubjectCount: Int = 0,
    val studyPaperCount: Int = 0,
    val studyChapterCount: Int = 0,
    val studyCheckpointCount: Int = 0,
    val studySessionCount: Int = 0,
    val pinExcluded: Boolean,
    val totalRecords: Int
)

/**
 * Validated backup ready for explicit user confirmation and transactional restore.
 */
data class ValidatedBackup(
    val header: BackupHeader,
    val payload: BackupPayload,
    val summary: BackupPreviewSummary
)

data class BackupExportResult(
    val createdAtMs: Long,
    val bytesWritten: Long,
    val totalRecords: Int,
    val kdfAlgorithm: String,
    val kdfIterations: Int,
    val formatVersion: Int,
    val dbSchemaVersion: Int
)

data class BackupRestoreResult(
    val restoredRecords: Int,
    val restoredAtMs: Long,
    val pinExcludedNotice: Boolean
)

data class LastBackupInfo(
    val createdAtMs: Long,
    val fileName: String,
    val totalRecords: Int,
    val formatVersion: Int
)

sealed class BackupException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class InvalidPassword(message: String = "Incorrect password or corrupted backup file.") :
        BackupException(message)

    class CorruptedFile(message: String = "This file is not a valid WILLGUARD backup or is damaged.") :
        BackupException(message)

    class UnsupportedVersion(message: String) : BackupException(message)

    class InvalidPayload(message: String) : BackupException(message)

    class FileTooLarge(message: String = "Backup file exceeds the supported 32 MB limit.") :
        BackupException(message)

    class CryptoUnavailable(message: String, cause: Throwable? = null) :
        BackupException(message, cause)
}

object BackupPasswordValidator {
    fun validateForExport(password: String, confirmation: String): String? {
        if (password.length < BackupFormatConstants.MIN_PASSWORD_LENGTH) {
            return "Use at least ${BackupFormatConstants.MIN_PASSWORD_LENGTH} characters for your backup password."
        }
        if (password.length > BackupFormatConstants.MAX_PASSWORD_LENGTH) {
            return "Backup password must be ${BackupFormatConstants.MAX_PASSWORD_LENGTH} characters or fewer."
        }
        if (password.isBlank()) {
            return "Backup password cannot be only spaces."
        }
        if (password != confirmation) {
            return "Passwords do not match."
        }
        return null
    }

    fun validateForRestore(password: String): String? {
        if (password.isEmpty()) {
            return "Enter your backup password."
        }
        if (password.length > BackupFormatConstants.MAX_PASSWORD_LENGTH) {
            return "Backup password is too long."
        }
        return null
    }

    /**
     * Best-effort check warning users not to reuse a trivial 4-digit PIN pattern.
     */
    fun looksLikeFourDigitPin(password: String): Boolean =
        password.length == 4 && password.all { it.isDigit() }
}
