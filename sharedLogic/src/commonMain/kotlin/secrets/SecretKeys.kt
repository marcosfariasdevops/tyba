package io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.isExtensionSecretKey

// why: the one list of settings sealed at rest (ADR 0023); SecretKeysTest fails a setting named like a credential that is not on it
private val SECRET_KEYS = setOf(
    "device.net.tunnel.servers",
    "device.net.tunnel.provider",
    "device.net.proxy.user",
    "device.net.proxy.password",
    "device.sync.identity",
    "device.telegram.key",
    "device.translation.account",
    "device.telegram.session",
)
private val WEBVIEW_COOKIES = Regex("device\\.ext\\.[a-z0-9][a-z0-9.-]{0,63}\\.webview\\.cookies")
private val TRANSLATION_KEY = Regex("device\\.translation\\.key\\.[a-z0-9-]+")
private val TRACKER_ACCOUNT = Regex("device\\.trackers\\.[a-z0-9-]+\\.account")

/** Whether the setting [key] holds a secret: the tunnel's configs and provider account, the proxy login, tracker accounts, the keys of translation providers, extension secrets and WebView cookies, the sync identity, and the Telegram key and session. */
public fun isSecretKey(key: String): Boolean = key in SECRET_KEYS || TRACKER_ACCOUNT.matches(key) || TRANSLATION_KEY.matches(key) || isExtensionSecretKey(key) || WEBVIEW_COOKIES.matches(key)

/** Where a saved sign-in is entered again when its sealed value no longer opens. */
public enum class SecretGroup {
    NETWORK,
    TRACKERS,
    EXTENSIONS,
    TELEGRAM,
    OTHER,
}

/** The [SecretGroup] of the secret setting [key], by its prefix; an unknown prefix is [SecretGroup.OTHER]. */
public fun secretGroup(key: String): SecretGroup = when {
    key.startsWith("device.net.") -> SecretGroup.NETWORK
    key.startsWith("device.trackers.") -> SecretGroup.TRACKERS
    key.startsWith("device.ext.") -> SecretGroup.EXTENSIONS
    key.startsWith("device.telegram.") -> SecretGroup.TELEGRAM
    else -> SecretGroup.OTHER
}
