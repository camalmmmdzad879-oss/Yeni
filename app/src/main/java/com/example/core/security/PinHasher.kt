package com.example.core.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class DerivedSecret(
    val saltBase64: String,
    val hashBase64: String,
    val iterations: Int
)

/**
 * Salted PBKDF2WithHmacSHA256 derivation with constant-time verification.
 * Plaintext PINs and recovery codes are never persisted.
 */
object PinHasher {
    const val DEFAULT_ITERATIONS = 100_000
    private const val SALT_BYTES = 16
    private const val KEY_LENGTH_BITS = 256
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private val RECOVERY_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray()
    private val secureRandom = SecureRandom()

    fun isValidPinFormat(pin: String): Boolean = pin.length in 4..8 && pin.all { it.isDigit() }

    fun generateRecoveryCode(): String {
        val raw = CharArray(12) {
            RECOVERY_ALPHABET[secureRandom.nextInt(RECOVERY_ALPHABET.size)]
        }
        return "${String(raw, 0, 4)}-${String(raw, 4, 4)}-${String(raw, 8, 4)}"
    }

    fun normalizeRecoveryCode(code: String): String =
        code.uppercase().filter { it.isLetterOrDigit() }

    fun hashSecret(secret: CharArray, iterations: Int = DEFAULT_ITERATIONS): DerivedSecret {
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val hash = pbkdf2(secret, salt, iterations)
        return DerivedSecret(
            saltBase64 = Base64.getEncoder().encodeToString(salt),
            hashBase64 = Base64.getEncoder().encodeToString(hash),
            iterations = iterations
        )
    }

    fun verifySecret(candidate: CharArray, stored: DerivedSecret): Boolean {
        return runCatching {
            val salt = Base64.getDecoder().decode(stored.saltBase64)
            val expectedHash = Base64.getDecoder().decode(stored.hashBase64)
            val actualHash = pbkdf2(candidate, salt, stored.iterations)
            MessageDigest.isEqual(expectedHash, actualHash)
        }.getOrDefault(false)
    }

    private fun pbkdf2(secret: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(secret, salt, iterations, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
