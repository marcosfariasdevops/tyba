package io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSecretPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewCookiesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockSecretKindPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockSecretPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPasswordPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyUserPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelProviderCurrentPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelProviderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelServersPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.AllPrefs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.SAMPLE_ID
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.IdentityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramKeyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramSessionPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerAccountPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.translationKeyPref
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SecretKeysTest {
    private val secret: Set<String> = (
        listOf(TunnelServersPref, TunnelProviderPref, ProxyUserPref, ProxyPasswordPref, IdentityPref, extensionSecretPref(SAMPLE_ID, "password"), webViewCookiesPref(SAMPLE_ID), translationKeyPref("sample-1"), TelegramKeyPref, TelegramSessionPref) +
            TrackerService.entries.map(::trackerAccountPref)
        ).map { it.key }.toSet()

    // why: words that name a credential; a new setting with one of them in its key is sealed, or says here why it need not be
    private val credentialWords = setOf("password", "secret", "token", "account", "identity", "credential", "login", "user", "servers", "provider")
    private val notSecret = setOf(
        // why: a PBKDF2 hash, which file access cannot turn back into the PIN (ADR 0012)
        LockSecretPref.key,
        LockSecretKindPref.key,
        // why: the hostname of the relay in use, not the account
        TunnelProviderCurrentPref.key,
        // why: the id of who translates each kind of text, not its key, which is a setting of its own
        TranslatedField.TITLE.provider.key,
        TranslatedField.DESCRIPTION.provider.key,
    )

    @Test fun theSecretSettingsAreExactlyTheListedOnes() {
        for (p in AllPrefs) assertEquals(p.key in secret, isSecretKey(p.key), p.key)
    }

    @Test fun aSettingNamedLikeACredentialIsSecretOrSaysWhyNot() {
        for (p in AllPrefs) {
            if (p.key.split('.').any { it.lowercase() in credentialWords }) assertTrue(isSecretKey(p.key) || p.key in notSecret, p.key)
        }
    }

    @Test fun theFamiliesMatchAnyIdButNothingAround() {
        assertTrue(isSecretKey("device.trackers.anilist.account"))
        assertTrue(isSecretKey("device.ext.some-ext.secret.apiKey"))
        assertTrue(isSecretKey("device.ext.some-ext.webview.cookies"))
        assertTrue(isSecretKey("device.translation.key.0f3a-1"))
        assertFalse(isSecretKey("device.translation.health.0f3a-1"))
        assertFalse(isSecretKey("device.translation.providers"))
        assertFalse(isSecretKey("device.translation.account"))
        assertFalse(isSecretKey("device.ext.some-ext.webview.userAgent"))
        assertFalse(isSecretKey("device.trackers.anilist.pushed"))
        assertFalse(isSecretKey("device.net.proxy"))
        assertFalse(isSecretKey("device.net.tunnel.servers.x"))
        assertFalse(isSecretKey("ext.some-ext.setting.password"))
    }

    @Test fun aKeyOfAProviderIsNeverASettingInPlainText() {
        assertFailsWith<IllegalArgumentException> { translationKeyPref("Some id") }
    }
}
