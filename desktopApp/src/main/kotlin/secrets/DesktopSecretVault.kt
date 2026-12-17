package io.gitlab.marcosfariasdev.tyba.desktop.secrets

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.desktopDataDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault

/** The secret store of the OS named [os] (ADR 0023), or null where tyba has none: secret settings then stay plain text. */
internal fun desktopSecretVault(
    os: String = System.getProperty("os.name").orEmpty(),
    mac: () -> SecretVault? = { keychainVault() },
    // why: the DPAPI-protected key sits next to the database it unlocks
    windows: () -> SecretVault? = { dpapiVault(desktopDataDir()) },
    linux: () -> SecretVault? = ::linuxSecretVault,
): SecretVault? = when {
    os.startsWith("Linux") -> linux()
    os.startsWith("Mac") -> mac()
    os.startsWith("Windows") -> windows()
    else -> null
}
