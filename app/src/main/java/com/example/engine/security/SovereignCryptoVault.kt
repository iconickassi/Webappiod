package com.example.engine.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

/**
 * Sovereign on-device cryptographic primitives:
 * 1) Hardware-backed Android Keystore AES-256-GCM encryption for Git provider PATs & API tokens.
 * 2) PBKDF2WithHmacSHA256 (120,000 iterations, salted, constant-time) for Master Vault Login.
 * 3) Deterministic SHA-256 chain hashing for the tamper-evident Room Cryptographic Audit Ledger.
 */
object SovereignCryptoVault {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val TOKEN_KEY_ALIAS = "aegis_sovereign_git_token_aes256_v1"
    private const val ENC_PREFIX = "ENC:v1:"
    private const val GCM_TAG_BITS = 128
    private const val PBKDF2_ALGO = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_ITERATIONS = 120_000
    private const val PBKDF2_KEY_BITS = 256
    private val secureRandom = SecureRandom()

    const val GENESIS_HASH = "0000000000000000000000000000000000000000000000000000000000000000"

    private fun getOrCreateAesKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(TOKEN_KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            TOKEN_KEY_ALIAS,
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

    fun isEncrypted(value: String): Boolean = value.startsWith(ENC_PREFIX)

    /**
     * Encrypts a sensitive token using Android Keystore AES-256-GCM with a unique random IV.
     * Returns empty string if input is blank; returns unchanged if already encrypted.
     */
    fun encryptToken(plaintext: String): String {
        val clean = plaintext.trim()
        if (clean.isEmpty()) return ""
        if (isEncrypted(clean)) return clean
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
            val iv = cipher.iv
            val ciphertext = cipher.doFinal(clean.toByteArray(Charsets.UTF_8))
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val ctB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
            "$ENC_PREFIX$ivB64:$ctB64"
        }.getOrElse {
            // Never silently degrade to plaintext if keystore initialization fails on an unsupported runtime
            throw IllegalStateException("Android Keystore AES-256-GCM encryption unavailable: ${it.message}", it)
        }
    }

    /**
     * Decrypts a stored AES-256-GCM token strictly in memory for authorized HTTPS calls.
     * Transparently supports legacy unencrypted values during first migration.
     */
    fun decryptToken(stored: String): String {
        val clean = stored.trim()
        if (clean.isEmpty()) return ""
        if (!isEncrypted(clean)) return clean
        return runCatching {
            val body = clean.removePrefix(ENC_PREFIX)
            val parts = body.split(':')
            if (parts.size != 2) return ""
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val gcmSpec = GCMParameterSpec(GCM_TAG_BITS, iv)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), gcmSpec)
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.getOrDefault("")
    }

    /**
     * Generates a non-sensitive UI label describing token protection status without revealing any token chars.
     */
    fun tokenProtectionBadge(stored: String): String = when {
        stored.isBlank() -> "NO TOKEN"
        isEncrypted(stored) -> "AES-256-GCM SEALED"
        else -> "TOKEN STORED"
    }

    /**
     * Hashes a Master Vault Passphrase with PBKDF2-HMAC-SHA256 (120k iterations + 16-byte random salt).
     * Returns Pair(base64Salt, base64Hash).
     */
    fun hashPassphrase(passphrase: String): Pair<String, String> {
        val salt = ByteArray(16).also { secureRandom.nextBytes(it) }
        val derived = derivePbkdf2(passphrase.toCharArray(), salt)
        return Base64.encodeToString(salt, Base64.NO_WRAP) to Base64.encodeToString(derived, Base64.NO_WRAP)
    }

    /**
     * Verifies a passphrase candidate against stored base64 salt & hash in constant time.
     */
    fun verifyPassphrase(candidate: String, saltB64: String, expectedHashB64: String): Boolean {
        if (candidate.isEmpty() || saltB64.isBlank() || expectedHashB64.isBlank()) return false
        return runCatching {
            val salt = Base64.decode(saltB64, Base64.NO_WRAP)
            val expected = Base64.decode(expectedHashB64, Base64.NO_WRAP)
            val actual = derivePbkdf2(candidate.toCharArray(), salt)
            MessageDigest.isEqual(expected, actual)
        }.getOrDefault(false)
    }

    private fun derivePbkdf2(chars: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(chars, salt, PBKDF2_ITERATIONS, PBKDF2_KEY_BITS)
        return try {
            SecretKeyFactory.getInstance(PBKDF2_ALGO).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun computeLedgerEntryHash(
        sequenceNumber: Long,
        timestamp: Long,
        accountId: Long,
        projectId: Long,
        eventType: String,
        actor: String,
        target: String,
        verdict: String,
        payloadSha256: String,
        previousEntryHash: String
    ): String {
        val canonical = listOf(
            sequenceNumber.toString(),
            timestamp.toString(),
            accountId.toString(),
            projectId.toString(),
            eventType,
            actor,
            target,
            verdict,
            payloadSha256,
            previousEntryHash
        ).joinToString("|")
        return sha256Hex(canonical)
    }
}
