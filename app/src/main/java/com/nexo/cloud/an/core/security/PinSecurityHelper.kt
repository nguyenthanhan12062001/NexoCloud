package com.nexo.cloud.an.core.security

import com.nexo.cloud.an.core.model.BackupEnvelopeV2
import com.nexo.cloud.an.core.util.HashUtils
import java.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Security utilities for salted PBKDF2 PIN hashing (with transparent legacy SHA-256 migration),
 * PIN brute-force lockout protection, and AES-GCM encrypted metadata backup envelopes.
 */
object PinSecurityHelper {

    private const val PBKDF2_PREFIX = "pbkdf2_v1"
    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    private val secureRandom = SecureRandom()

    @Volatile
    private var consecutiveFailures = 0

    @Volatile
    private var lockedUntilMs = 0L

    data class PinVerificationResult(
        val matched: Boolean,
        val needsRehash: Boolean,
        val lockoutRemainingSeconds: Int
    )

    fun hashPin(rawPin: String): String {
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val derived = deriveKey(rawPin.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        val saltB64 = Base64.getEncoder().encodeToString(salt)
        val hashB64 = Base64.getEncoder().encodeToString(derived)
        return "$PBKDF2_PREFIX:$saltB64:$hashB64"
    }

    fun isLegacyHash(storedHash: String?): Boolean {
        return !storedHash.isNullOrBlank() && !storedHash.startsWith("$PBKDF2_PREFIX:")
    }

    fun verifyPin(rawPin: String, storedHash: String?, nowMs: Long = System.currentTimeMillis()): PinVerificationResult {
        val remainingMs = (lockedUntilMs - nowMs).coerceAtLeast(0L)
        if (remainingMs > 0L) {
            return PinVerificationResult(
                matched = false,
                needsRehash = false,
                lockoutRemainingSeconds = ((remainingMs + 999L) / 1000L).toInt()
            )
        }
        if (storedHash.isNullOrBlank()) {
            return PinVerificationResult(matched = false, needsRehash = false, lockoutRemainingSeconds = 0)
        }

        val matched: Boolean
        val needsRehash: Boolean
        if (storedHash.startsWith("$PBKDF2_PREFIX:")) {
            needsRehash = false
            val parts = storedHash.split(":")
            matched = if (parts.size == 3) {
                runCatching {
                    val salt = Base64.getDecoder().decode(parts[1])
                    val expected = Base64.getDecoder().decode(parts[2])
                    val actual = deriveKey(rawPin.toCharArray(), salt, PBKDF2_ITERATIONS, expected.size * 8)
                    MessageDigest.isEqual(expected, actual)
                }.getOrDefault(false)
            } else {
                false
            }
        } else {
            // Backward compatibility for legacy unsalted SHA-256 PIN hashes
            needsRehash = true
            val candidateHex = HashUtils.sha256String(rawPin)
            matched = MessageDigest.isEqual(
                candidateHex.toByteArray(Charsets.UTF_8),
                storedHash.toByteArray(Charsets.UTF_8)
            )
        }

        return if (matched) {
            consecutiveFailures = 0
            lockedUntilMs = 0L
            PinVerificationResult(matched = true, needsRehash = needsRehash, lockoutRemainingSeconds = 0)
        } else {
            consecutiveFailures += 1
            val penaltySeconds = when {
                consecutiveFailures >= 8 -> 120
                consecutiveFailures >= 5 -> 30
                consecutiveFailures >= 3 -> 10
                else -> 0
            }
            if (penaltySeconds > 0) {
                lockedUntilMs = nowMs + penaltySeconds * 1000L
            }
            PinVerificationResult(matched = false, needsRehash = false, lockoutRemainingSeconds = penaltySeconds)
        }
    }

    fun getLockoutRemainingSeconds(nowMs: Long = System.currentTimeMillis()): Int {
        val remainingMs = (lockedUntilMs - nowMs).coerceAtLeast(0L)
        return ((remainingMs + 999L) / 1000L).toInt()
    }

    fun resetLockoutForTesting() {
        consecutiveFailures = 0
        lockedUntilMs = 0L
    }

    fun encryptMetadataPayload(plainJson: String, passphrase: String): BackupEnvelopeV2 {
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(GCM_IV_BYTES).also { secureRandom.nextBytes(it) }
        val keyBytes = deriveKey(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))
        return BackupEnvelopeV2(
            schemaVersion = 2,
            encrypted = true,
            saltBase64 = Base64.getEncoder().encodeToString(salt),
            ivBase64 = Base64.getEncoder().encodeToString(iv),
            ciphertextBase64 = Base64.getEncoder().encodeToString(ciphertext)
        )
    }

    fun decryptMetadataPayload(envelope: BackupEnvelopeV2, passphrase: String): String {
        val salt = Base64.getDecoder().decode(envelope.saltBase64)
        val iv = Base64.getDecoder().decode(envelope.ivBase64)
        val ciphertext = Base64.getDecoder().decode(envelope.ciphertextBase64)
        val keyBytes = deriveKey(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        val plain = cipher.doFinal(ciphertext)
        return String(plain, Charsets.UTF_8)
    }

    private fun deriveKey(chars: CharArray, salt: ByteArray, iterations: Int, bits: Int): ByteArray {
        val spec = PBEKeySpec(chars, salt, iterations, bits)
        return try {
            SecretKeyFactory.getInstance(PBKDF2_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
