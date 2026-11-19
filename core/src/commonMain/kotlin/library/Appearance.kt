package io.gitlab.marcosfariasdev.tyba.core.library

// why: the system accent and light/dark belong to the device, and backups skip device.* keys
public const val THEME_PALETTE_SETTING: String = "device.theme.palette"
public const val THEME_MODE_SETTING: String = "device.theme.mode"

/** DYNAMIC uses the system's colours where it has them (Android 12+, a Linux accent); TYBA is the app's purple. */
public enum class ThemePalette { DYNAMIC, TYBA }

/** SYSTEM follows the OS light/dark preference. */
public enum class ThemeMode { SYSTEM, LIGHT, DARK }

public val ThemePalettePref: Pref<ThemePalette> = enumPref(THEME_PALETTE_SETTING, ThemePalette.DYNAMIC)
public val ThemeModePref: Pref<ThemeMode> = enumPref(THEME_MODE_SETTING, ThemeMode.SYSTEM)
