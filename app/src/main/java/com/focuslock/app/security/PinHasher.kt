package com.focuslock.app.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Salted PBKDF2-HMAC-SHA256 hashing for the 4–6 digit PIN. Pure JVM code so it is unit-testable.
 * The encoded hash is additionally encrypted with an Android Keystore key before it is stored
 * (see [KeystoreCipher]), so a copied database alone is not enough to brute-force the PIN offline.
 */
object PinHasher {
    private const val VERSION = "v1"
    const val DEFAULT_ITERATIONS = 60_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private val random = SecureRandom()

    fun isValidPin(pin: String): Boolean = pin.length in 4..6 && pin.all { it in '0'..'9' }

    /** Rejects PINs like 1111, 1234, 9876 that are guessed first. */
    fun isWeak(pin: String): Boolean {
        if (pin.toSet().size == 1) return true
        val digits = pin.map { it - '0' }
        val ascending = digits.zipWithNext().all { (a, b) -> b == a + 1 }
        val descending = digits.zipWithNext().all { (a, b) -> b == a - 1 }
        return ascending || descending
    }

    fun hash(pin: String, iterations: Int = DEFAULT_ITERATIONS): String {
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val derived = pbkdf2(pin, salt, iterations)
        return listOf(VERSION, iterations.toString(), b64(salt), b64(derived)).joinToString(":")
    }

    fun verify(pin: String, encoded: String): Boolean {
        val parts = encoded.split(":")
        if (parts.size != 4 || parts[0] != VERSION) return false
        val iterations = parts[1].toIntOrNull() ?: return false
        val salt = unb64(parts[2]) ?: return false
        val expected = unb64(parts[3]) ?: return false
        val actual = pbkdf2(pin, salt, iterations)
        return MessageDigest.isEqual(expected, actual)
    }

    private fun pbkdf2(pin: String, salt: ByteArray, iterations: Int): ByteArray {
        val chars = pin.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, KEY_LENGTH_BITS)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }

    private fun b64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    private fun unb64(text: String): ByteArray? = try {
        Base64.getDecoder().decode(text)
    } catch (e: IllegalArgumentException) {
        null
    }
}
