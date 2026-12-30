package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.isExtensionSecretKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.AppLockPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockRecoveryPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockSecretKindPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockSecretPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockTimeoutPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPasswordPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyUserPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.DEVICE_PREFIX
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramKeyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.isFilmFactsKey

internal val PROXY_LOGIN_KEYS: Set<String> = setOf(ProxyUserPref.key, ProxyPasswordPref.key)

// why: not the failure count or the wait, which belong to the tries made on this device
internal val LOCK_KEYS: Set<String> = setOf(AppLockPref.key, LockTimeoutPref.key, LockSecretPref.key, LockSecretKindPref.key, LockRecoveryPref.key)

// why: an allowlist, so a new device setting stays out of backups until someone decides it belongs to one
private val PERSONALIZATION_KEYS = listOf(
    "${DEVICE_PREFIX}theme.", "${DEVICE_PREFIX}ui.", "${DEVICE_PREFIX}gestures", "${DEVICE_PREFIX}language", "${DEVICE_PREFIX}library.start",
    "${DEVICE_PREFIX}player.anchor", "${DEVICE_PREFIX}player.panelWidth", "${DEVICE_PREFIX}player.keepAwake", "${DEVICE_PREFIX}player.systemBrightness",
    "${DEVICE_PREFIX}player.systemVolume", "${DEVICE_PREFIX}desktop.closeMinimizes",
)

/**
 * The backup section a setting travels in (ADR 0008): Secrets for the proxy login, the app lock and extension secret settings (ADR 0003), Titles for what is kept of a film, App settings for any other synced key,
 * Personalization or Network for the device keys listed for them, null for one never backed up. Export and restore ask only this.
 */
public fun backupSectionOf(key: String): BackupSection? = when {
    key in PROXY_LOGIN_KEYS || key in LOCK_KEYS || key == TelegramKeyPref.key || isExtensionSecretKey(key) -> BackupSection.SECRETS
    isFilmFactsKey(key) -> BackupSection.TITLES
    PrefScope.of(key) == PrefScope.SYNCED -> BackupSection.SETTINGS
    !key.startsWith(DEVICE_PREFIX) -> null
    key.endsWith(".density") || PERSONALIZATION_KEYS.any { key == it || key.startsWith(if (it.endsWith(".")) it else "$it.") } -> BackupSection.PERSONALIZATION
    key == "${DEVICE_PREFIX}net.proxy" || key.startsWith("${DEVICE_PREFIX}relay.") -> BackupSection.NETWORK
    else -> null
}
