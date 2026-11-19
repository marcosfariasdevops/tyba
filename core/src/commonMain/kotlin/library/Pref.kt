package io.gitlab.marcosfariasdev.tyba.core.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** One stored setting. [decode] returns null for a value it cannot read; that reads as [default]. */
public class Pref<T>(
    public val key: String,
    public val default: T,
    public val encode: (T) -> String,
    public val decode: (String) -> T?,
)

/** Unset or undecodable reads as the default. */
public fun <T> Library.pref(p: Pref<T>): Flow<T> = db.settings().observe(p.key).map { v -> v?.let(p.decode) ?: p.default }

public suspend fun <T> Library.prefValue(p: Pref<T>): T = db.settings().get(p.key)?.let(p.decode) ?: p.default

/** The default deletes the key. */
public suspend fun <T> Library.set(p: Pref<T>, value: T) {
    if (value == p.default) db.settings().delete(p.key) else db.settings().put(Setting(p.key, p.encode(value)))
}

public fun boolPref(key: String, default: Boolean): Pref<Boolean> = Pref(key, default, Boolean::toString) { it.toBooleanStrictOrNull() }

public fun stringPref(key: String, default: String = ""): Pref<String> = Pref(key, default, { it }) { it }

/** Null (the default) deletes the key. */
public fun optionalStringPref(key: String): Pref<String?> = Pref(key, null, { it.orEmpty() }) { it }

public inline fun <reified E : Enum<E>> enumPref(key: String, default: E): Pref<E> =
    Pref(key, default, { it.name }) { v -> enumValues<E>().firstOrNull { it.name == v } }

/** Keys under this prefix stay on the device: backups neither export nor restore them. */
public const val DEVICE_PREFIX: String = "device."
public fun isDeviceKey(key: String): Boolean = key.startsWith(DEVICE_PREFIX)
public val Pref<*>.deviceOnly: Boolean get() = isDeviceKey(key)
