package com.example.engine.security

import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

data class EgressValidationResult(
    val allowed: Boolean,
    val reason: String,
    val normalizedHost: String
)

object ZeroTrustGuard {

    private val secureRandom = SecureRandom()

    /**
     * Generates a cryptographically strong 256-bit (64 hex chars) bearer session token.
     */
    fun generateSessionToken(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    /**
     * Constant-time token comparison to mitigate timing attacks.
     */
    fun verifyTokenConstantTime(provided: String?, expected: String): Boolean {
        if (provided.isNullOrBlank() || expected.isBlank()) return false
        val a = provided.trim().toByteArray(Charsets.UTF_8)
        val b = expected.toByteArray(Charsets.UTF_8)
        return MessageDigest.isEqual(a, b)
    }

    /**
     * Sanitizes a workspace relative file path, blocking path traversal, backslashes,
     * leading slashes, null bytes, and empty segments.
     */
    fun sanitizeRelativePath(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > 240) return null
        if (trimmed.contains('\u0000') || trimmed.contains('\\')) return null
        if (trimmed.startsWith("/") || trimmed.endsWith("/")) return null
        val segments = trimmed.split('/')
        if (segments.any { it.isEmpty() || it == "." || it == ".." }) return null
        val validSegment = Regex("^[a-zA-Z0-9._\\- ]+$")
        if (segments.any { !validSegment.matches(it) }) return null
        return segments.joinToString("/")
    }

    /**
     * Enforces Zero-Trust Egress Firewall policy before any outbound HTTP call is made.
     * - Blocks all traffic when Air-Gap mode is enabled.
     * - Restricts schemes to http/https.
     * - Always blocks cloud metadata IP 169.254.169.254 and link-local 169.254.x.x.
     * - Enforces user host allowlist + loopback/LAN policy so zero code can leak to third-party clouds.
     */
    fun validateEgressUrl(
        rawUrl: String,
        airGapEnforced: Boolean,
        allowLanLlm: Boolean,
        hostAllowlistCsv: String
    ): EgressValidationResult {
        if (airGapEnforced) {
            return EgressValidationResult(
                allowed = false,
                reason = "Blocked by Master Air-Gap Switch (Zero Outbound Egress).",
                normalizedHost = rawUrl
            )
        }

        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull()
            ?: return EgressValidationResult(false, "Malformed endpoint URL.", rawUrl)

        val scheme = uri.scheme?.lowercase(Locale.US)
        if (scheme != "http" && scheme != "https") {
            return EgressValidationResult(false, "Only http:// or https:// endpoints are permitted.", rawUrl)
        }

        val host = uri.host?.lowercase(Locale.US)?.trim()
            ?: return EgressValidationResult(false, "Endpoint URL is missing a valid host.", rawUrl)

        // Always block link-local / cloud instance metadata ranges
        if (host.startsWith("169.254.") || host == "metadata.google.internal") {
            return EgressValidationResult(false, "Blocked link-local / metadata address ($host).", host)
        }

        val allowlist = hostAllowlistCsv
            .split(',', ';', '\n')
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.isNotEmpty() }
            .toSet()

        val isLoopback = host == "127.0.0.1" || host == "localhost" || host == "::1"
        val isPrivateLan = isRfc1918PrivateIpv4(host) || host.endsWith(".local")

        if (isLoopback) {
            return if (allowlist.isEmpty() || host in allowlist || "127.0.0.1" in allowlist || "localhost" in allowlist) {
                EgressValidationResult(true, "Loopback local runtime authorized ($host).", host)
            } else {
                EgressValidationResult(false, "Loopback host $host is not in your explicit allowlist.", host)
            }
        }

        if (isPrivateLan) {
            if (!allowLanLlm) {
                return EgressValidationResult(
                    false,
                    "LAN host $host blocked because LAN LLM Bridge is disabled.",
                    host
                )
            }
            return if (host in allowlist || allowlist.any { it == "lan" || it == "192.168.*" || it == "10.*" }) {
                EgressValidationResult(true, "Private LAN endpoint authorized ($host).", host)
            } else {
                EgressValidationResult(
                    false,
                    "LAN host $host must be added to the Zero-Trust Host Allowlist before connecting.",
                    host
                )
            }
        }

        // Public internet hosts are strictly blocked by default unless explicitly allowlisted AND LAN/External permitted
        return EgressValidationResult(
            allowed = false,
            reason = "Blocked external host ($host) to prevent third-party telemetry or code siphoning. Use localhost or an allowlisted private LAN IP.",
            normalizedHost = host
        )
    }

    fun isRfc1918PrivateIpv4(host: String): Boolean {
        val parts = host.split('.')
        if (parts.size != 4) return false
        val nums = parts.map { it.toIntOrNull() ?: return false }
        if (nums.any { it !in 0..255 }) return false
        return when {
            nums[0] == 10 -> true
            nums[0] == 172 && nums[1] in 16..31 -> true
            nums[0] == 192 && nums[1] == 168 -> true
            else -> false
        }
    }

    /**
     * Discovers the Samsung device's local Wi-Fi/LAN IPv4 address without making external network calls.
     */
    fun detectLocalLanIpv4(): String? {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            val candidates = mutableListOf<String>()
            while (interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                if (!nif.isUp || nif.isLoopback || nif.isVirtual) continue
                val addrs = nif.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        if (isRfc1918PrivateIpv4(ip)) {
                            if (nif.name.startsWith("wlan") || nif.name.startsWith("eth")) {
                                return ip
                            }
                            candidates.add(ip)
                        }
                    }
                }
            }
            candidates.firstOrNull()
        }.getOrNull()
    }
}
