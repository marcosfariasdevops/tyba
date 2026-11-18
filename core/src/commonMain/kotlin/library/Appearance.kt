package io.gitlab.marcosfariasdev.tyba.core.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// why: the system accent and light/dark belong to the device, and backups skip device.* keys
public const val THEME_PALETTE_SETTING: String = "device.theme.palette"
public const val THEME_MODE_SETTING: String = "device.theme.mode"

/** DYNAMIC uses the system's colours where it has them (Android 12+, a Linux accent); TYBA is the app's purple. */
public enum class ThemePalette { DYNAMIC, TYBA }

/** SYSTEM follows the OS light/dark preference. */
public enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Unset or unknown = DYNAMIC. */
public fun Library.themePalette(): Flow<ThemePalette> =
    db.settings().observe(THEME_PALETTE_SETTING).map { v -> ThemePalette.entries.firstOrNull { it.name == v } ?: ThemePalette.DYNAMIC }

/** DYNAMIC deletes the key; TYBA stores the name. */
public suspend fun Library.setThemePalette(p: ThemePalette) {
    if (p == ThemePalette.DYNAMIC) db.settings().delete(THEME_PALETTE_SETTING) else db.settings().put(Setting(THEME_PALETTE_SETTING, p.name))
}

/** Unset or unknown = SYSTEM. */
public fun Library.themeMode(): Flow<ThemeMode> =
    db.settings().observe(THEME_MODE_SETTING).map { v -> ThemeMode.entries.firstOrNull { it.name == v } ?: ThemeMode.SYSTEM }

/** SYSTEM deletes the key; LIGHT and DARK store the name. */
public suspend fun Library.setThemeMode(m: ThemeMode) {
    if (m == ThemeMode.SYSTEM) db.settings().delete(THEME_MODE_SETTING) else db.settings().put(Setting(THEME_MODE_SETTING, m.name))
}
