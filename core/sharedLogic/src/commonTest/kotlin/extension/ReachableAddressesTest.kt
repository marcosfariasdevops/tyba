package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_SERVER
import io.gitlab.marcosfariasdev.tyba.extensionapi.SettingSpec
import kotlin.test.Test
import kotlin.test.assertEquals

/** The addresses an extension's page lists, and who added each. */
class ReachableAddressesTest {
    private val open = manifest(domains = listOf("harbor.example", "img.harbor.example"), userDomains = true).copy(settings = listOf(SettingSpec("server", SETTING_SERVER, "Server")))

    private fun signed(host: String) = ReachableAddress(host, addedByUser = false, granted = false)

    private fun granted(host: String) = ReachableAddress(host, addedByUser = true, granted = true)

    private fun server(host: String) = ReachableAddress(host, addedByUser = true, granted = false)

    private fun hosts(m: Manifest, grants: List<String> = emptyList(), server: String? = null) = reachableAddresses(m, grants, mapOf("server" to server))

    @Test fun theManifestsComeFirstThenTheUsers() {
        assertEquals(
            listOf(signed("harbor.example"), signed("img.harbor.example"), granted("mirror.example"), server("nas.example")),
            hosts(open, listOf("mirror.example"), "https://nas.example:8096/base"),
        )
    }

    @Test fun aServerOnTheLocalNetworkIsListed() {
        assertEquals(server("nas"), hosts(open, server = "http://nas:8096").last())
        assertEquals(server("192.168.1.10"), hosts(open, server = "http://192.168.1.10").last())
    }

    @Test fun anAddressIsListedOnce() {
        assertEquals(listOf(signed("harbor.example"), signed("img.harbor.example")), hosts(open, server = "https://img.harbor.example"))
        assertEquals(granted("mirror.example"), hosts(open, listOf("mirror.example"), "https://mirror.example").last())
    }

    @Test fun anAddressTheUserAddedCanBeRemovedWhenTheManifestHasItToo() {
        assertEquals(listOf(signed("harbor.example"), granted("img.harbor.example")), hosts(open, listOf("img.harbor.example")))
    }

    // why: these are what the allowlist leaves out, so listing them would claim more than the extension may reach
    @Test fun whatTheExtensionMayNotUseIsNotListed() {
        assertEquals(listOf(signed("harbor.example"), signed("img.harbor.example")), hosts(open.copy(userDomains = false), listOf("mirror.example"), "https://nas.example"))
        assertEquals(listOf(signed("harbor.example"), signed("img.harbor.example")), hosts(open, listOf("bad host"), "not a url"))
    }
}
