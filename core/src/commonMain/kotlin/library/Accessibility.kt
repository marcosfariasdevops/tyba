package io.gitlab.marcosfariasdev.tyba.core.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// why: no `device.` prefix, so a backup carries them to the next device
public const val HIGH_CONTRAST_SETTING: String = "accessibility.highContrast"
public const val ANIMATIONS_SETTING: String = "accessibility.animations"

/** SYSTEM follows the OS "remove animations" switch; ON and OFF override it. */
public enum class Animations { SYSTEM, ON, OFF }

public fun Animations.reduced(systemReduced: Boolean): Boolean = when (this) {
    Animations.SYSTEM -> systemReduced
    Animations.ON -> false
    Animations.OFF -> true
}

/** "true" = on; unset or anything else = off. */
public fun Library.highContrast(): Flow<Boolean> = db.settings().observe(HIGH_CONTRAST_SETTING).map { it == "true" }
public suspend fun Library.setHighContrast(on: Boolean): Unit = db.settings().put(Setting(HIGH_CONTRAST_SETTING, on.toString()))

/** Unset or unknown = SYSTEM. */
public fun Library.animations(): Flow<Animations> =
    db.settings().observe(ANIMATIONS_SETTING).map { v -> Animations.entries.firstOrNull { it.name == v } ?: Animations.SYSTEM }

/** SYSTEM deletes the key; ON and OFF store the name. */
public suspend fun Library.setAnimations(a: Animations) {
    if (a == Animations.SYSTEM) db.settings().delete(ANIMATIONS_SETTING) else db.settings().put(Setting(ANIMATIONS_SETTING, a.name))
}
