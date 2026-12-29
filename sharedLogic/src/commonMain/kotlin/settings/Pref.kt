package io.gitlab.marcosfariasdev.tyba.sharedlogic.settings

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

internal fun <T> Map<String, String>?.read(p: Pref<T>): T = this?.get(p.key)?.let(p.decode) ?: p.default

public fun boolPref(key: String, scope: PrefScope, default: Boolean): Pref<Boolean> = Pref(key, scope, default, Boolean::toString) { it.toBooleanStrictOrNull() }

public fun stringPref(key: String, scope: PrefScope, default: String = ""): Pref<String> = Pref(key, scope, default, { it }) { it }

/** Null (the default) deletes the key. */
public fun optionalStringPref(key: String, scope: PrefScope): Pref<String?> = Pref(key, scope, null, { it.orEmpty() }) { it }

public inline fun <reified E : Enum<E>> enumPref(key: String, scope: PrefScope, default: E): Pref<E> = Pref(key, scope, default, { it.name }) { v -> enumValues<E>().firstOrNull { it.name == v } }

/** A set of [E], stored as its names; a name an older or newer version stored is left out. */
public inline fun <reified E : Enum<E>> enumSetPref(key: String, scope: PrefScope): Pref<Set<E>> = Pref(key, scope, emptySet(), { set -> set.joinToString(",") { it.name } }) { v -> enumValues<E>().filter { it.name in v.split(",") }.toSet() }

public val Pref<*>.deviceOnly: Boolean get() = scope == PrefScope.DEVICE
