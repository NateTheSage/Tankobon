package me.devsaki.hentoid.util

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlin.math.min

private const val HASH_PREFIX = "pbkdf2-sha256"
private const val ITERATIONS = 60_000
private const val SALT_BYTES = 16
private const val HASH_BITS = 256

private const val FREE_ATTEMPTS = 5
private const val FIRST_LOCKOUT_MS = 30_000L
private const val MAX_LOCKOUT_MS = 3_600_000L

/**
 * Hendroid : app lock PIN storage and checks
 *
 * - The PIN is stored as a salted PBKDF2 hash instead of plain text. A 4-digit PIN can still be
 *   brute-forced offline by someone who can read the app's preferences; the hash mainly keeps the
 *   PIN itself out of preference dumps and exports.
 * - Failed attempts are counted across app restarts : after [FREE_ATTEMPTS] failures, each new
 *   failure locks the PIN pad for an increasing delay
 */
object PinHelper {

    sealed class Check {
        data object Ok : Check()
        data object Wrong : Check()
        data class LockedOut(val remainingSeconds: Long) : Check()
    }

    fun hasPin(): Boolean = Settings.appLockPin.isNotEmpty()

    fun setPin(pin: String) {
        Settings.appLockPin = hash(pin)
        resetFailures()
    }

    fun clearPin() {
        Settings.appLockPin = ""
        resetFailures()
    }

    /**
     * Replace a PIN stored in plain text by older versions with its hash
     */
    fun migrateLegacyPin() {
        val stored = Settings.appLockPin
        if (stored.isNotEmpty() && !isHashed(stored)) Settings.appLockPin = hash(stored)
    }

    fun check(pin: String, now: Long = System.currentTimeMillis()): Check {
        lockoutRemainingMs(now).let { if (it > 0) return Check.LockedOut(toSeconds(it)) }

        val stored = Settings.appLockPin
        val isOk = when {
            stored.isEmpty() -> false
            isHashed(stored) -> verify(pin, stored)
            else -> constantTimeEquals(pin.toByteArray(), stored.toByteArray()) // Legacy
        }
        if (isOk) {
            if (!isHashed(stored)) Settings.appLockPin = hash(pin)
            resetFailures()
            return Check.Ok
        }

        val failures = Settings.pinFailedAttempts + 1
        Settings.pinFailedAttempts = failures
        Settings.pinLastFailure = now
        val lockout = lockoutDurationMs(failures)
        return if (lockout > 0) Check.LockedOut(toSeconds(lockout)) else Check.Wrong
    }

    fun lockoutRemainingMs(now: Long = System.currentTimeMillis()): Long {
        val lockout = lockoutDurationMs(Settings.pinFailedAttempts)
        if (lockout <= 0) return 0
        val last = Settings.pinLastFailure
        // Clock set back : count the lockout from now on
        if (now < last) {
            Settings.pinLastFailure = now
            return lockout
        }
        return (last + lockout - now).coerceAtLeast(0)
    }

    internal fun lockoutDurationMs(failures: Int): Long {
        if (failures < FREE_ATTEMPTS) return 0
        val doublings = min(failures - FREE_ATTEMPTS, 20)
        return min(FIRST_LOCKOUT_MS shl doublings, MAX_LOCKOUT_MS)
    }

    private fun resetFailures() {
        Settings.pinFailedAttempts = 0
        Settings.pinLastFailure = 0
    }

    private fun toSeconds(ms: Long) = (ms + 999) / 1000

    internal fun isHashed(stored: String) = stored.startsWith("$HASH_PREFIX$")

    internal fun hash(pin: String): String {
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val hash = pbkdf2(pin, salt, ITERATIONS)
        return listOf(HASH_PREFIX, ITERATIONS.toString(), encode(salt), encode(hash))
            .joinToString("$")
    }

    private fun verify(pin: String, stored: String): Boolean {
        val parts = stored.split("$")
        if (parts.size != 4) return false
        val iterations = parts[1].toIntOrNull() ?: return false
        val salt = decode(parts[2]) ?: return false
        val expected = decode(parts[3]) ?: return false
        return constantTimeEquals(pbkdf2(pin, salt, iterations), expected)
    }

    private fun pbkdf2(pin: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, HASH_BITS)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun constantTimeEquals(a: ByteArray, b: ByteArray) = MessageDigest.isEqual(a, b)

    private fun encode(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)

    private fun decode(s: String): ByteArray? = try {
        Base64.decode(s, Base64.NO_WRAP)
    } catch (_: IllegalArgumentException) {
        null
    }
}
