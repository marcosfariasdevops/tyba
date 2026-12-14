package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Where a setting lives: [DEVICE] stays on this device (backups neither export nor restore it); [SYNCED] travels in backups. */
public enum class PrefScope {
    DEVICE,
    SYNCED,
    ;

    public companion object {
        /** The scope of a stored row, read from its key, so rows without a [Pref] (older or unknown keys) follow the same rule. */
        public fun of(key: String): PrefScope = if (key.startsWith(DEVICE_PREFIX)) DEVICE else SYNCED
    }
}

/** Keys of [PrefScope.DEVICE] settings start with this; the stored key is how a row keeps its scope. */
public const val DEVICE_PREFIX: String = "device."

/**
 * One stored setting. [decode] returns null for a value it cannot read; that reads as [default].
 * [scope] must match [key]: device keys start with [DEVICE_PREFIX], synced keys don't.
 */
public class Pref<T>(
    public val key: String,
    public val scope: PrefScope,
    public val default: T,
    public val encode: (T) -> String,
    public val decode: (String) -> T?,
) {
    init {
        require(PrefScope.of(key) == scope) { "$key: scope $scope does not match its key" }
    }
}

/** Unset or undecodable reads as the default. */
public fun <T> Library.pref(p: Pref<T>): Flow<T> = secrets.observe(p.key).map { v -> v?.let(p.decode) ?: p.default }

/**
 * The setting as state whose first value is the stored one, so a screen's first frame shows it with no default flash.
 * Use [pref] where no frame is drawn. The default stands only until the library has loaded its rows, which the first call starts.
 */
public fun <T> Library.prefState(p: Pref<T>): StateFlow<T> {
    fun read(rows: Map<String, String>?): T = rows.read(p)
    // why: WhileSubscribed, so a screen that is gone does not keep a collector on the rows
    return prefRows.map(::read).stateIn(scope, SharingStarted.WhileSubscribed(5_000), read(prefRows.value))
}

internal fun <T> Map<String, String>?.read(p: Pref<T>): T = this?.get(p.key)?.let(p.decode) ?: p.default

/** Whether [prefState] reads the stored values; the first call starts loading them. */
internal val Library.prefsLoaded: Boolean get() = prefRows.value != null

public suspend fun <T> Library.prefValue(p: Pref<T>): T = secrets.get(p.key)?.let(p.decode) ?: p.default

/** Writes [value] only while [p] still holds [expected], in one write transaction; false when it changed meanwhile. */
public suspend fun <T> Library.setIf(p: Pref<T>, expected: T, value: T): Boolean = db.useWriterConnection { tx ->
    tx.immediateTransaction {
        if (prefValue(p) != expected) {
            false
        } else {
            set(p, value)
            true
        }
    }
}

/** The default deletes the key. A secret key is sealed ([SecretSettings]), and throws a SecretVaultException rather than go in plain text where it was sealed. */
public suspend fun <T> Library.set(p: Pref<T>, value: T) {
    if (value == p.default) db.settings().delete(p.key) else secrets.put(p.key, p.encode(value))
}

public fun boolPref(key: String, scope: PrefScope, default: Boolean): Pref<Boolean> = Pref(key, scope, default, Boolean::toString) { it.toBooleanStrictOrNull() }

public fun stringPref(key: String, scope: PrefScope, default: String = ""): Pref<String> = Pref(key, scope, default, { it }) { it }

/** Null (the default) deletes the key. */
public fun optionalStringPref(key: String, scope: PrefScope): Pref<String?> = Pref(key, scope, null, { it.orEmpty() }) { it }

public inline fun <reified E : Enum<E>> enumPref(key: String, scope: PrefScope, default: E): Pref<E> = Pref(key, scope, default, { it.name }) { v -> enumValues<E>().firstOrNull { it.name == v } }

public val Pref<*>.deviceOnly: Boolean get() = scope == PrefScope.DEVICE
