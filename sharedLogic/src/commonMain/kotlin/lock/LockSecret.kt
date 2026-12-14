package io.gitlab.marcosfariasdev.tyba.sharedlogic.lock

import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.constantTimeEquals
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.pbkdf2HmacSha256
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.secureRandom
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.enumPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.optionalStringPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import kotlinx.coroutines.withContext
import kotlin.io.encoding.Base64

/** What the desktop lock asks for. */
public enum class SecretKind {
    PIN,
    PASSWORD,
    ;

    public fun accepts(secret: String): Boolean = when (this) {
        PIN -> secret.length in PIN_LENGTH && secret.all { it in '0'..'9' }
        PASSWORD -> secret.length >= PASSWORD_MIN
    }
}

public val PIN_LENGTH: IntRange = 4..12
public const val PASSWORD_MIN: Int = 6
public const val RECOVERY_LENGTH: Int = 12

// why: OWASP's 2023 count for PBKDF2-HMAC-SHA256; it is stored with each hash, so raising it later keeps old hashes valid
internal const val PBKDF2_ITERATIONS = 600_000
private const val SALT_BYTES = 16
private const val KEY_BITS = 256
private const val HASH_SCHEME = "pbkdf2-sha256"

// why: from the 5th failure in a row each one waits 30 s, doubling, so guessing 4 digits takes days
internal const val FREE_FAILURES = 4
private const val FIRST_WAIT_MILLIS = 30_000L
private const val MAX_WAIT_MILLIS = 3_600_000L

// why: no 0/O, 1/I/L or U, so a code copied by hand reads back the same
private const val RECOVERY_ALPHABET = "23456789ABCDEFGHJKMNPQRSTVWXYZ"

internal val LockSecretPref: Pref<String?> = optionalStringPref("device.lock.secret", PrefScope.DEVICE)
internal val LockSecretKindPref: Pref<SecretKind> = enumPref("device.lock.kind", PrefScope.DEVICE, SecretKind.PIN)
internal val LockRecoveryPref: Pref<String?> = optionalStringPref("device.lock.recovery", PrefScope.DEVICE)
internal val LockFailuresPref: Pref<Int> = Pref("device.lock.failures", PrefScope.DEVICE, 0, Int::toString) { v -> v.toIntOrNull()?.takeIf { it >= 0 } }
internal val LockRetryAtPref: Pref<Long> = Pref("device.lock.retryAt", PrefScope.DEVICE, 0L, Long::toString) { v -> v.toLongOrNull()?.takeIf { it >= 0 } }

private val random = secureRandom()

internal fun hashSecret(secret: String, iterations: Int = PBKDF2_ITERATIONS): String {
    val salt = random.nextBytes(SALT_BYTES)
    val b64 = Base64
    return "$HASH_SCHEME\$$iterations\$${b64.encode(salt)}\$${b64.encode(pbkdf2HmacSha256(secret, salt, iterations, KEY_BITS))}"
}

// why: a stored value it cannot read is false, never an exception, so a damaged hash cannot open the lock
internal fun verifySecret(secret: String, stored: String?): Boolean {
    val parts = stored?.split('$') ?: return false
    if (parts.size != 4 || parts[0] != HASH_SCHEME) return false
    val iterations = parts[1].toIntOrNull()?.takeIf { it > 0 } ?: return false
    val b64 = Base64.withPadding(Base64.PaddingOption.PRESENT_OPTIONAL)
    val (salt, expected) = runCatching { b64.decode(parts[2]) to b64.decode(parts[3]) }.getOrNull() ?: return false
    return constantTimeEquals(pbkdf2HmacSha256(secret, salt, iterations, KEY_BITS), expected)
}

// why: capped at an hour, since the recovery code shares this count
internal fun waitAfter(failures: Int): Long {
    if (failures <= FREE_FAILURES) return 0
    val doublings = (failures - FREE_FAILURES - 1).coerceAtMost(8)
    return (FIRST_WAIT_MILLIS shl doublings).coerceAtMost(MAX_WAIT_MILLIS)
}

internal fun newRecoveryCode(): String = String(CharArray(RECOVERY_LENGTH) { RECOVERY_ALPHABET[random.nextInt(RECOVERY_ALPHABET.length)] })

/** XXXX-XXXX-XXXX, as shown at setup. */
public fun formatRecoveryCode(code: String): String = code.chunked(4).joinToString("-")

internal fun normalizeRecoveryCode(input: String): String = input.uppercase().filter { it.isLetterOrDigit() }

/** One try at the PIN, password or recovery code. */
public sealed interface Attempt {
    public data object Ok : Attempt

    /** [retryAtMillis] is 0 when the next try may come at once. */
    public data class Wrong(val retryAtMillis: Long) : Attempt

    /** Not checked: too many failures, try again at [retryAtMillis]. */
    public data class Wait(val retryAtMillis: Long) : Attempt
}

/** The desktop lock's PIN or password, its recovery code and the failure count (ADR 0012), stored in [library]'s device settings. */
public class LockSecrets(private val library: Library) {
    /** Null while no PIN or password is set. */
    public suspend fun kind(): SecretKind? = if (library.prefValue(LockSecretPref) == null) null else library.prefValue(LockSecretKindPref)

    /** When the next try is allowed; in the past when it is allowed now. */
    public suspend fun retryAt(): Long = library.prefValue(LockRetryAtPref)

    /** Stores [secret] and a new recovery code, replacing both, and returns the code to show once (formatted). */
    public suspend fun setSecret(kind: SecretKind, secret: String): String = setSecret(kind, secret, PBKDF2_ITERATIONS)

    internal suspend fun setSecret(kind: SecretKind, secret: String, iterations: Int): String {
        require(kind.accepts(secret)) { "not a valid ${kind.name.lowercase()}" }
        val code = newRecoveryCode()
        val (secretHash, codeHash) = withContext(library.defaultDispatcher) { hashSecret(secret, iterations) to hashSecret(code, iterations) }
        library.set(LockSecretPref, secretHash)
        library.set(LockSecretKindPref, kind)
        library.set(LockRecoveryPref, codeHash)
        library.set(LockFailuresPref, 0)
        library.set(LockRetryAtPref, 0L)
        return formatRecoveryCode(code)
    }

    public suspend fun check(input: String): Attempt {
        val stored = library.prefValue(LockSecretPref)
        return attempt { verifySecret(input, stored) }
    }

    /** Ok means the user may set a new PIN; the old one and this code stay valid until [setSecret]. */
    public suspend fun checkRecoveryCode(input: String): Attempt {
        val stored = library.prefValue(LockRecoveryPref)
        return attempt { verifySecret(normalizeRecoveryCode(input), stored) }
    }

    /** Turns the lock off and forgets the secret and the recovery code. */
    public suspend fun disableLock() {
        library.set(AppLockPref, false)
        for (p in listOf(LockSecretPref, LockRecoveryPref)) library.set(p, null)
        library.set(LockFailuresPref, 0)
        library.set(LockRetryAtPref, 0L)
    }

    // why: the PIN and the recovery code share one failure count, so the code is no way around the wait
    private suspend fun attempt(check: () -> Boolean): Attempt {
        val retryAt = library.prefValue(LockRetryAtPref)
        if (library.clock() < retryAt) return Attempt.Wait(retryAt)
        if (withContext(library.defaultDispatcher) { check() }) {
            library.set(LockFailuresPref, 0)
            library.set(LockRetryAtPref, 0L)
            return Attempt.Ok
        }
        val failures = library.prefValue(LockFailuresPref) + 1
        val wait = waitAfter(failures)
        val next = if (wait > 0) library.clock() + wait else 0L
        library.set(LockFailuresPref, failures)
        library.set(LockRetryAtPref, next)
        return Attempt.Wrong(next)
    }
}
