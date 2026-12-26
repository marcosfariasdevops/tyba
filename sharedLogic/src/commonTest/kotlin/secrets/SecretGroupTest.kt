package io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSecretPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewCookiesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPasswordPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyUserPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelProviderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelServersPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.SAMPLE_ID
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.IdentityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramKeyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramSessionPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerAccountPref
import kotlin.test.Test
import kotlin.test.assertEquals

class SecretGroupTest {
    @Test fun networkKeysMapToNetwork() {
        listOf(TunnelServersPref, TunnelProviderPref, ProxyUserPref, ProxyPasswordPref).forEach {
            assertEquals(SecretGroup.NETWORK, secretGroup(it.key), it.key)
        }
    }

    @Test fun trackerKeysMapToTrackers() {
        TrackerService.entries.forEach {
            assertEquals(SecretGroup.TRACKERS, secretGroup(trackerAccountPref(it).key))
        }
    }

    @Test fun extensionSecretsAndCookiesMapToExtensions() {
        listOf(extensionSecretPref(SAMPLE_ID, "password"), webViewCookiesPref(SAMPLE_ID)).forEach {
            assertEquals(SecretGroup.EXTENSIONS, secretGroup(it.key), it.key)
        }
    }

    @Test fun theTelegramKeyAndSessionMapToTelegram() {
        listOf(TelegramKeyPref, TelegramSessionPref).forEach { assertEquals(SecretGroup.TELEGRAM, secretGroup(it.key), it.key) }
    }

    @Test fun otherAndUnknownKeysMapToOther() {
        assertEquals(SecretGroup.OTHER, secretGroup(IdentityPref.key))
        assertEquals(SecretGroup.OTHER, secretGroup("device.other.value"))
        assertEquals(SecretGroup.OTHER, secretGroup(""))
    }
}
