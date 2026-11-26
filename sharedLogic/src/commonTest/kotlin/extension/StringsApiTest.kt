package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.SettingOption
import io.gitlab.marcosfariasdev.tyba.extensionapi.SettingSpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class StringsApiTest {
    private val m = manifest().copy(strings = mapOf("pt-BR" to mapOf("Trending" to "Em alta"), "zh-CN" to mapOf("Trending" to "热门")))

    @Test fun translatesByTagThenLanguage() {
        assertEquals("Em alta", m.translate("Trending", "pt-BR"))
        assertEquals("Em alta", m.translate("Trending", "pt-PT"))
        assertEquals("热门", m.translate("Trending", "zh-CN"))
        assertNull(m.translate("Trending", "en-US"))
        assertNull(m.translate("Recent", "pt-BR"))
    }

    @Test fun refusesBadStringsAndSettings() {
        requireLoadable(m)
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest().copy(strings = mapOf("Portuguese" to emptyMap()))) }
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest().copy(settings = listOf(SettingSpec("hd", "toggle")))) }
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest().copy(settings = listOf(SettingSpec("q", "choice", "Quality")))) }
        assertFailsWith<ExtensionRejected> {
            requireLoadable(manifest().copy(settings = listOf(SettingSpec("q", "choice", "Quality", options = listOf(SettingOption("a", "A")), default = "b"))))
        }
        requireLoadable(manifest().copy(settings = listOf(SettingSpec("q", "choice", "Quality", options = listOf(SettingOption("a", "A")), default = "a"))))
    }
}
