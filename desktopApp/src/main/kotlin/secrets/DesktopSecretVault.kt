package io.gitlab.marcosfariasdev.tyba.desktop.secrets

import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault

/** The secret store of the OS named [os] (ADR 0023), or null where tyba has none: secret settings then stay plain text. */
internal fun desktopSecretVault(os: String = System.getProperty("os.name").orEmpty(), linux: () -> SecretVault? = ::linuxSecretVault): SecretVault? = when {
    os.startsWith("Linux") -> linux()

    // why: macOS (Keychain, #808) and Windows (DPAPI, #809) add their own vaults here; until then they keep plain text
    else -> null
}
