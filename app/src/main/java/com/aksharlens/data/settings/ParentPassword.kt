package com.aksharlens.data.settings

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * The grown-up password for the parent area. Set by the parent on their first visit and kept only
 * on this phone, as a random salt and a PBKDF2 hash (never the password itself). Pure Kotlin
 * (javax.crypto), so it runs in JVM tests.
 *
 * Forgotten password: "Delete all data" in the parent area clears it, and so does clearing the
 * app's data in Android Settings (which also removes the child's progress). The next visit then
 * asks for a new password.
 */
object ParentPassword {
    const val MIN_LENGTH = 4
    const val ITERATIONS = 10_000
    private const val SALT_BYTES = 16
    private const val KEY_BITS = 256

    /** What is stored: Base64 salt and Base64 hash. */
    data class Stored(val salt: String, val hash: String)

    enum class Problem { TOO_SHORT, NOT_THE_SAME }

    /** Checks a new password and its second typing; null means it can be saved. */
    fun check(password: String, again: String): Problem? = when {
        password.length < MIN_LENGTH -> Problem.TOO_SHORT
        password != again -> Problem.NOT_THE_SAME
        else -> null
    }

    fun create(password: String, random: SecureRandom = SecureRandom()): Stored {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        return Stored(b64(salt), b64(hash(password, salt)))
    }

    fun matches(password: String, stored: Stored): Boolean {
        val salt = runCatching { Base64.getDecoder().decode(stored.salt) }.getOrNull() ?: return false
        val expected = runCatching { Base64.getDecoder().decode(stored.hash) }.getOrNull() ?: return false
        if (salt.isEmpty() || expected.isEmpty()) return false
        val actual = runCatching { hash(password, salt) }.getOrNull() ?: return false
        return MessageDigest.isEqual(actual, expected)
    }

    private fun hash(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun b64(bytes: ByteArray) = Base64.getEncoder().encodeToString(bytes)
}
