package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.IndexEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeyCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LOCAL_REPO
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RepoIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RepoPreview
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.Available
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.offersFrom
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.updateFor
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.visibleOffers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ExtensionOffersTest {
    private fun entry(id: String, version: String = "1.0.0") = IndexEntry(id, id, version, "m.json", "b.js", "sig")
    private fun ext(version: String, repo: String = "https://r/index.json") = InstalledExtension("a", repo, "a", version, "{}", "", "sig", 0)

    @Test fun offersSkipChangedKeys() {
        val good = RepoPreview("https://good/index.json", RepoIndex("k", listOf(entry("a"))), KeyCheck.Trusted)
        val bad = RepoPreview("https://bad/index.json", RepoIndex("k", listOf(entry("b"))), KeyCheck.Mismatch)
        val (offers, mismatched) = offersFrom(listOf(good, bad))
        assertEquals(listOf(Available(good.url, entry("a"))), offers)
        assertEquals(listOf(bad.url), mismatched)
    }

    @Test fun onlyAdultOffersDependOnWhetherAdultSourcesAreShown() {
        val url = "https://r/index.json"
        val mixed = Available(url, entry("mixed").copy(audience = Audience.MIXED))
        val general = Available(url, entry("general").copy(audience = Audience.GENERAL))
        val unrated = Available(url, entry("unrated"))
        val adult = Available(url, entry("adult").copy(audience = Audience.ADULT))
        val offers = listOf(mixed, general, unrated, adult)

        assertEquals(listOf(mixed, general, unrated), visibleOffers(offers, adultShown = false))
        assertEquals(offers, visibleOffers(offers, adultShown = true))
    }

    @Test fun updatesOnlyWhenNewer() {
        fun offer(v: String) = listOf(Available("https://r/index.json", entry("a", v)))
        assertEquals("1.1.0", updateFor(ext("1.0.0"), offer("1.1.0"))!!.entry.version)
        assertNull(updateFor(ext("1.0.0"), offer("0.9.0")))
        assertNull(updateFor(ext("1.0.0"), offer("1.0.0")))
        assertNull(updateFor(ext("1.0.0", LOCAL_REPO), offer("1.1.0")))
    }
}
