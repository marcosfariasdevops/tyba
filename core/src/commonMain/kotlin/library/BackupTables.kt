package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.lock.AppLockPref
import io.gitlab.marcosfariasdev.tyba.core.lock.LockRecoveryPref
import io.gitlab.marcosfariasdev.tyba.core.lock.LockSecretKindPref
import io.gitlab.marcosfariasdev.tyba.core.lock.LockSecretPref
import io.gitlab.marcosfariasdev.tyba.core.lock.LockTimeoutPref
import io.gitlab.marcosfariasdev.tyba.core.network.ProxyPasswordPref
import io.gitlab.marcosfariasdev.tyba.core.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.core.network.ProxyUserPref

internal val PROXY_KEY: String = ProxyPref.key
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
 * The backup section a setting travels in (ADR 0085, 0086): Secrets for the proxy login and the app lock, App settings for a synced key,
 * Personalization or Network for the device keys listed for them, null for one never backed up. Export and restore ask only this.
 */
public fun backupSectionOf(key: String): BackupSection? = when {
    key in PROXY_LOGIN_KEYS || key in LOCK_KEYS -> BackupSection.SECRETS
    PrefScope.of(key) == PrefScope.SYNCED -> BackupSection.SETTINGS
    !key.startsWith(DEVICE_PREFIX) -> null
    key.endsWith(".density") || PERSONALIZATION_KEYS.any { key == it || key.startsWith(if (it.endsWith(".")) it else "$it.") } -> BackupSection.PERSONALIZATION
    key == "${DEVICE_PREFIX}net.proxy" || key.startsWith("${DEVICE_PREFIX}relay.") -> BackupSection.NETWORK
    else -> null
}
