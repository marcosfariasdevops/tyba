package io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.isExtensionSecretKey

// why: the one list of settings sealed at rest (ADR 0023); SecretKeysTest fails a setting named like a credential that is not on it
private val SECRET_KEYS = setOf(
    "device.net.tunnel.servers",
    "device.net.tunnel.provider",
    "device.net.proxy.user",
    "device.net.proxy.password",
    "device.sync.identity",
)
private val WEBVIEW_COOKIES = Regex("device\\.ext\\.[a-z0-9][a-z0-9.-]{0,63}\\.webview\\.cookies")
private val TRACKER_ACCOUNT = Regex("device\\.trackers\\.[a-z0-9-]+\\.account")

/** Whether the setting [key] holds a secret: the tunnel's configs and provider account, the proxy login, tracker accounts, extension secrets and WebView cookies, and the sync identity. */
public fun isSecretKey(key: String): Boolean = key in SECRET_KEYS || TRACKER_ACCOUNT.matches(key) || isExtensionSecretKey(key) || WEBVIEW_COOKIES.matches(key)
