package io.gitlab.marcosfariasdev.tyba.desktop.secrets

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DesktopOs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.desktopDataDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault

/** The secret store of [os] (ADR 0023), or null where tyba has none: secret settings then stay plain text. */
internal fun desktopSecretVault(
    os: DesktopOs = DesktopOs.current(),
    mac: () -> SecretVault? = { keychainVault() },
    // why: the DPAPI-protected key sits next to the database it unlocks
    windows: () -> SecretVault? = { dpapiVault(desktopDataDir()) },
    linux: () -> SecretVault? = { linuxSecretVault() },
): SecretVault? = when (os) {
    DesktopOs.LINUX -> linux()
    DesktopOs.MACOS -> mac()
    DesktopOs.WINDOWS -> windows()
    DesktopOs.OTHER -> null
}
