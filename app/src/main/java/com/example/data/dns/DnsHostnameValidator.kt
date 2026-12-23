package com.example.data.dns

/**
 * Pure-JVM validator for DNS-over-TLS hostnames, domain rules, and upstream IPv4/IPv6 addresses.
 */
object DnsHostnameValidator {

    data class ValidationResult(
        val isValid: Boolean,
        val normalized: String = "",
        val errorMessage: String? = null
    )

    private val labelRegex = Regex("^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$")
    private val ipv4Regex = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")

    /**
     * Validates a DNS-over-TLS hostname suitable for Android Private DNS (RFC 1035 / 1123).
     * Rejects URLs, paths, ports, IP literals, single-label names, and malformed labels.
     */
    fun validateDotHostname(raw: String): ValidationResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return ValidationResult(false, errorMessage = "Enter a DNS-over-TLS hostname.")
        }
        if (trimmed.contains("://")) {
            return ValidationResult(false, errorMessage = "Enter only the hostname without http:// or https://.")
        }
        if (trimmed.any { it.isWhitespace() }) {
            return ValidationResult(false, errorMessage = "Hostname cannot contain spaces.")
        }
        if (trimmed.contains('/') || trimmed.contains('?') || trimmed.contains('#')) {
            return ValidationResult(false, errorMessage = "Do not include URL paths, query strings, or fragments.")
        }
        if (trimmed.contains(':')) {
            return ValidationResult(false, errorMessage = "Do not include ports or raw IPv6 addresses. Android Private DNS requires a hostname.")
        }
        val lower = trimmed.lowercase()
        if (isValidIpv4(lower)) {
            return ValidationResult(false, errorMessage = "Android Private DNS requires a domain hostname, not a raw IPv4 address.")
        }
        if (lower.startsWith('.') || lower.endsWith('.')) {
            return ValidationResult(false, errorMessage = "Hostname cannot start or end with a dot.")
        }
        if (lower.length > 253) {
            return ValidationResult(false, errorMessage = "Hostname exceeds the 253-character DNS limit.")
        }
        val labels = lower.split('.')
        if (labels.size < 2) {
            return ValidationResult(false, errorMessage = "Include a valid domain and top-level domain (for example, dns.example.com).")
        }
        for (label in labels) {
            if (label.isEmpty() || label.length > 63 || !labelRegex.matches(label)) {
                return ValidationResult(
                    false,
                    errorMessage = "Invalid label \"$label\". Use letters, digits, or internal hyphens only."
                )
            }
        }
        if (labels.last().all { it.isDigit() }) {
            return ValidationResult(false, errorMessage = "Top-level domain cannot be all numeric.")
        }
        return ValidationResult(true, normalized = lower)
    }

    /**
     * Validates and normalizes a domain for EMBER Local VPN custom blocklist/allowlist rules.
     * Accepts optional leading/trailing dots, `www.` prefix, or pasted URLs by extracting the host.
     */
    fun normalizeAndValidateRuleDomain(raw: String): ValidationResult {
        var cleaned = raw.trim().lowercase()
        if (cleaned.isEmpty()) {
            return ValidationResult(false, errorMessage = "Enter a domain name (for example, example.com).")
        }
        if (cleaned.contains("://")) {
            cleaned = cleaned.substringAfter("://")
        }
        cleaned = cleaned
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringBefore(':')
            .trim()
            .trimEnd('.')
        if (cleaned.startsWith("*.")) {
            cleaned = cleaned.removePrefix("*.")
        }
        if (cleaned.startsWith("www.")) {
            cleaned = cleaned.removePrefix("www.")
        }
        val check = validateDotHostname(cleaned)
        return if (check.isValid) {
            check
        } else {
            ValidationResult(false, errorMessage = check.errorMessage)
        }
    }

    fun isValidIpv4(raw: String): Boolean {
        val trimmed = raw.trim()
        val match = ipv4Regex.matchEntire(trimmed) ?: return false
        return match.groupValues.drop(1).all { octet ->
            if (octet.length > 1 && octet.startsWith('0')) return@all false
            val value = octet.toIntOrNull() ?: return@all false
            value in 0..255
        }
    }

    fun isValidIpv6(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || !trimmed.contains(':') || trimmed.any { it.isWhitespace() }) return false
        if (trimmed.count { it == ':' } > 7) return false
        if (trimmed.contains(":::")) return false
        val doubleColonParts = trimmed.split("::")
        if (doubleColonParts.size > 2) return false
        val hexRegex = Regex("^[0-9a-fA-F]{1,4}$")
        val segments = doubleColonParts.flatMap { part ->
            if (part.isEmpty()) emptyList() else part.split(':')
        }
        if (doubleColonParts.size == 1 && segments.size != 8) return false
        if (doubleColonParts.size == 2 && segments.size >= 8) return false
        return segments.all { hexRegex.matches(it) }
    }

    fun validateUpstreamAddress(raw: String, allowIpv6: Boolean): ValidationResult {
        val trimmed = raw.trim()
        if (isValidIpv4(trimmed)) return ValidationResult(true, normalized = trimmed)
        if (allowIpv6 && isValidIpv6(trimmed)) return ValidationResult(true, normalized = trimmed.lowercase())
        return ValidationResult(
            false,
            errorMessage = if (allowIpv6) {
                "Enter a valid IPv4 or IPv6 DNS server address."
            } else {
                "Enter a valid IPv4 DNS server address (for example, 1.1.1.3)."
            }
        )
    }
}
