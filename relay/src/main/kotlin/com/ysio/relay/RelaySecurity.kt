package com.ysio.relay

import java.net.InetAddress

internal const val HEADER_RELAY_CREATION_GATE = "X-Relay-Creation-Token"
private val REQUEST_ID_REGEX = Regex("^[A-Za-z0-9._-]{1,64}$")

fun sanitizeRequestId(raw: String?): String? {
    val trimmed = raw?.trim() ?: return null
    return if (REQUEST_ID_REGEX.matches(trimmed)) trimmed else null
}

/**
 * Security boundary configuration for stateless `:relay` operation.
 *
 * Defaults preserve Ktor test compatibility (`trustedProxyCidrs = emptySet()`,
 * `minSecretLength = 8`) while `main()` hardens runtime defaults via environment
 * variables (fail-closed proxy trust, 16-char minimum secret, optional creation token).
 */
data class RelaySecurityConfig(
    val trustedProxyCidrs: Set<String> = emptySet(),
    val minSecretLength: Int = 8,
    val maxActiveRooms: Int = 1_024,
    val maxPartyCodeLength: Int = 64,
    val roomCreationToken: String? = null,
) {
    init {
        require(minSecretLength >= 1) { "minSecretLength must be >= 1" }
        require(maxActiveRooms >= 1) { "maxActiveRooms must be >= 1" }
        require(maxPartyCodeLength >= 1) { "maxPartyCodeLength must be >= 1" }
        require(roomCreationToken == null || roomCreationToken.isNotBlank()) {
            "roomCreationToken must not be blank when set"
        }
        TrustedProxyMatcher(trustedProxyCidrs)
    }
}

/**
 * Zero-dependency IPv4/IPv6 exact-IP and CIDR bitmask matcher for `X-Forwarded-For` trust gating.
 *
 * Operates strictly on numeric IP literals (plus loopback `"localhost"` in embedded test hosts)
 * so untrusted headers or peer strings never trigger external DNS lookups.
 */
class TrustedProxyMatcher(cidrs: Set<String>) {

    private data class CidrBlock(
        val networkBytes: ByteArray,
        val prefixLength: Int,
    ) {
        fun matches(candidateBytes: ByteArray): Boolean {
            if (candidateBytes.size != networkBytes.size) return false
            val fullBytes = prefixLength / 8
            val remBits = prefixLength % 8
            for (i in 0 until fullBytes) {
                if (candidateBytes[i] != networkBytes[i]) return false
            }
            if (remBits > 0) {
                val mask = (0xFF shl (8 - remBits)) and 0xFF
                val candMasked = (candidateBytes[fullBytes].toInt() and 0xFF) and mask
                val netMasked = (networkBytes[fullBytes].toInt() and 0xFF) and mask
                if (candMasked != netMasked) return false
            }
            return true
        }
    }

    private val blocks: List<CidrBlock> = cidrs
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .map { parseCidr(it) }

    val isEmpty: Boolean
        get() = blocks.isEmpty()

    fun isTrusted(remoteAddress: String): Boolean {
        if (blocks.isEmpty()) return false
        val addrBytes = parseIpLiteralBytes(remoteAddress) ?: return false
        return blocks.any { it.matches(addrBytes) }
    }

    /**
     * Resolves the rate-limiting boundary key for an incoming call:
     * - When [remoteAddress] is NOT in [blocks] (including default empty config), ignores
     *   [xForwardedFor] completely and returns canonicalized [remoteAddress].
     * - When [remoteAddress] IS a trusted proxy and [xForwardedFor] is present, walks the
     *   raw comma-split hops strictly right-to-left: any malformed hop OR an all-trusted chain
     *   fails closed to canonicalized [remoteAddress] (preventing forged-hop and IPv6-spelling
     *   bucket-splitting bypasses).
     */
    fun resolveClientKey(remoteAddress: String, xForwardedFor: String?): String {
        val fallback = canonicalizeIpLiteral(remoteAddress) ?: normalizeIpToken(remoteAddress)
        if (!isTrusted(fallback) || xForwardedFor.isNullOrBlank()) {
            return fallback
        }

        val rawHops = xForwardedFor.split(',')
        for (i in rawHops.lastIndex downTo 0) {
            val candidate = canonicalizeIpLiteral(rawHops[i]) ?: return fallback
            if (!isTrusted(candidate)) {
                return candidate
            }
        }
        return fallback
    }

    companion object {
        internal fun canonicalizeIpLiteral(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            val cleaned = normalizeIpToken(trimmed).substringBefore('%')
            val bytes = parseIpLiteralBytes(cleaned) ?: return null
            val canonicalBytes = if (
                bytes.size == 16 &&
                (0..9).all { bytes[it] == 0.toByte() } &&
                bytes[10] == 0xFF.toByte() &&
                bytes[11] == 0xFF.toByte()
            ) {
                bytes.copyOfRange(12, 16)
            } else {
                bytes
            }
            return InetAddress.getByAddress(canonicalBytes).hostAddress.lowercase()
        }
        private fun parseCidr(spec: String): CidrBlock {
            val slashIdx = spec.indexOf('/')
            val ipPart = if (slashIdx >= 0) spec.substring(0, slashIdx).trim() else spec.trim()
            val netBytes = parseIpLiteralBytes(ipPart)
                ?: throw IllegalArgumentException("Invalid IP literal in trusted proxy CIDR: '$spec'")
            val maxBits = netBytes.size * 8
            val prefixLen = if (slashIdx >= 0) {
                val rawPrefix = spec.substring(slashIdx + 1).trim()
                rawPrefix.toIntOrNull()?.takeIf { it in 0..maxBits }
                    ?: throw IllegalArgumentException("Invalid CIDR prefix length in '$spec'")
            } else {
                maxBits
            }
            return CidrBlock(networkBytes = netBytes, prefixLength = prefixLen)
        }

        private fun normalizeIpToken(raw: String): String {
            val trimmed = raw.trim()
            return if (trimmed.startsWith("[") && trimmed.endsWith("]") && trimmed.length > 2) {
                trimmed.substring(1, trimmed.length - 1)
            } else {
                trimmed
            }
        }

        internal fun parseIpLiteralBytes(raw: String): ByteArray? {
            val cleaned = normalizeIpToken(raw).substringBefore('%')
            if (cleaned.isEmpty()) return null
            if (cleaned.equals("localhost", ignoreCase = true)) {
                return byteArrayOf(127, 0, 0, 1)
            }
            if (!looksLikeNumericIpLiteral(cleaned)) {
                return null
            }
            return runCatching { InetAddress.getByName(cleaned).address }.getOrNull()
        }

        private fun looksLikeNumericIpLiteral(s: String): Boolean {
            if (':' in s) {
                // IPv6 literal (including IPv4-mapped ::ffff:a.b.c.d)
                return s.all { c ->
                    c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F' || c == ':' || c == '.'
                }
            }
            // Strict dotted-quad IPv4 literal (prevents InetAddress octal/single-integer quirks & DNS)
            val parts = s.split('.')
            if (parts.size != 4) return false
            for (part in parts) {
                if (part.isEmpty() || part.length > 3 || !part.all { it in '0'..'9' }) return false
                if (part.length > 1 && part.startsWith('0')) return false
                val octet = part.toIntOrNull() ?: return false
                if (octet !in 0..255) return false
            }
            return true
        }
    }
}
