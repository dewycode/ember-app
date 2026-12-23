package com.example.data.accountability

import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Generates high-entropy single-use invitation codes and SHA-256 hashes them before
 * storing in Firestore so raw codes are never persisted on the server.
 */
object InviteCodeCodec {
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val CODE_LENGTH = 12
    private const val SHARE_PREFIX = "EMBER"
    private val random = SecureRandom()

    fun generateFormattedCode(): String {
        val raw = buildString {
            for (i in 0 until CODE_LENGTH) {
                if (i > 0 && i % 4 == 0) append('-')
                append(ALPHABET[random.nextInt(ALPHABET.length)])
            }
        }
        return raw
    }

    fun normalizeCode(raw: String): String =
        raw.trim().uppercase().replace(Regex("[^A-Z0-9]"), "")

    fun sha256Hex(rawCode: String): String {
        val normalized = normalizeCode(rawCode)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(normalized.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun formatShareString(linkId: String, formattedCode: String): String =
        "$SHARE_PREFIX:$linkId:$formattedCode"

    data class ParsedShareToken(
        val linkId: String,
        val normalizedCode: String,
        val codeHash: String
    )

    fun parseShareString(raw: String): ParsedShareToken? {
        val trimmed = raw.trim()
        val parts = trimmed.split(':')
        if (parts.size != 3) return null
        if (!parts[0].equals(SHARE_PREFIX, ignoreCase = true)) return null
        val linkId = parts[1].trim()
        val code = normalizeCode(parts[2])
        if (!linkId.matches(Regex("^[a-zA-Z0-9_\\-]{8,128}$"))) return null
        if (code.length != CODE_LENGTH) return null
        return ParsedShareToken(
            linkId = linkId,
            normalizedCode = code,
            codeHash = sha256Hex(code)
        )
    }
}
