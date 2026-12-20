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
    /** PBKDF2-HMAC-SHA256 rounds for new codes. Hashing runs off the main thread. */
    const val ITERATIONS = 210_000
    /** Rounds used before 20 Dec 2026; such codes still open and are re-hashed with [ITERATIONS]. */
    const val LEGACY_ITERATIONS = 10_000
    private const val SALT_BYTES = 16
    private const val KEY_BITS = 256

    /** What is stored: Base64 salt, Base64 hash and the rounds used. */
    data class Stored(val salt: String, val hash: String, val iterations: Int = LEGACY_ITERATIONS)

    enum class Problem { TOO_SHORT, NOT_THE_SAME }

    /** Checks a new password and its second typing; null means it can be saved. */
    fun check(password: String, again: String): Problem? = when {
        password.length < MIN_LENGTH -> Problem.TOO_SHORT
        password != again -> Problem.NOT_THE_SAME
        else -> null
    }

    fun create(password: String, random: SecureRandom = SecureRandom(), iterations: Int = ITERATIONS): Stored {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        return Stored(b64(salt), b64(hash(password, salt, iterations)), iterations)
    }

    /** True when [stored] was made with fewer rounds than new codes get (re-hash after a match). */
    fun needsUpgrade(stored: Stored): Boolean = stored.iterations < ITERATIONS

    fun matches(password: String, stored: Stored): Boolean {
        val salt = runCatching { Base64.getDecoder().decode(stored.salt) }.getOrNull() ?: return false
        val expected = runCatching { Base64.getDecoder().decode(stored.hash) }.getOrNull() ?: return false
        if (salt.isEmpty() || expected.isEmpty()) return false
        if (stored.iterations <= 0) return false
        val actual = runCatching { hash(password, salt, stored.iterations) }.getOrNull() ?: return false
        return MessageDigest.isEqual(actual, expected)
    }

    private fun hash(password: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun b64(bytes: ByteArray) = Base64.getEncoder().encodeToString(bytes)
}

/**
 * Wrong-code lockout for the grown-up door: the first [FREE_TRIES] wrong codes cost nothing, then
 * every further wrong code makes the pad wait, doubling from [FIRST_WAIT_MS] up to [MAX_WAIT_MS].
 * A right code resets it. Kept on the phone so closing the app does not reset it. Pure logic.
 */
object CodeLockout {
    const val FREE_TRIES = 5
    const val FIRST_WAIT_MS = 30_000L
    const val MAX_WAIT_MS = 15L * 60_000L

    /** How long the pad stays locked after [failures] wrong codes in a row. */
    fun waitAfter(failures: Int): Long {
        if (failures < FREE_TRIES) return 0L
        val steps = (failures - FREE_TRIES).coerceAtMost(10)
        return (FIRST_WAIT_MS shl steps).coerceAtMost(MAX_WAIT_MS)
    }

    /** Milliseconds left before another code may be tried (0 = may try now). */
    fun remaining(failures: Int, lastFailMs: Long, nowMs: Long): Long {
        val wait = waitAfter(failures)
        if (wait == 0L) return 0L
        // A clock set backwards must not lock the parent out forever.
        if (nowMs < lastFailMs) return wait
        return (lastFailMs + wait - nowMs).coerceAtLeast(0L)
    }

    /**
     * Same as above, but also uses time since boot ([nowElapsedMs], SystemClock.elapsedRealtime),
     * which the phone's clock setting can't change. While the phone has not restarted since the
     * last wrong code ([lastFailElapsedMs] <= now), only real elapsed time counts, so moving the
     * clock forward no longer ends the wait. After a restart the wall clock is all there is.
     */
    fun remaining(failures: Int, lastFailMs: Long, nowMs: Long, lastFailElapsedMs: Long, nowElapsedMs: Long): Long {
        val wait = waitAfter(failures)
        if (wait == 0L) return 0L
        if (lastFailElapsedMs > 0L && nowElapsedMs >= lastFailElapsedMs) {
            return (lastFailElapsedMs + wait - nowElapsedMs).coerceAtLeast(0L)
        }
        return remaining(failures, lastFailMs, nowMs)
    }
}
