package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SearchTriggerPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.searchKeyPref
import io.gitlab.marcosfariasdev.tyba.sharedui.testLibrary
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The shared use cases of core (docs/ui.md) over the in-memory repositories of testLibrary(). */
class CoreUseCasesTest {
    private fun source(key: String, audience: Audience = Audience.GENERAL) = BrowseSource(key, null, key, null, emptySet(), audience)

    @Test fun aLinkDomainOpensWithoutAskingOnceTrusted() = runTest {
        val library = testLibrary()
        val links = LinkTrustUseCase(library.linkResolver, library.gatekeeper).events()
        assertFalse(links.isTrusted("https://example.com/watch"))
        links.trust("example.com")
        assertTrue(links.isTrusted("https://example.com/watch"))
    }

    @Test fun theSfwSwitchIsOfferedAboveSuggestiveAndFollowsSfwMode() = runTest {
        val library = testLibrary()
        val gate = ContentGateUseCase(library.prefs, library.gatekeeper)
        library.prefs.set(MaxContentRatingPref, ContentRating.SUGGESTIVE)
        assertFalse(gate.sfw().first().offered)
        library.prefs.set(MaxContentRatingPref, ContentRating.EROTICA)
        library.prefs.set(SfwModePref, true)
        assertEquals(SfwToggle(offered = true, on = true), gate.sfw().first { it.offered })
    }

    @Test fun anEmptyStoredListIsNotHiddenByTheGate() = runTest {
        val library = testLibrary()
        assertNull(ContentGateUseCase(library.prefs, library.gatekeeper).hiddenBy(StoredList.History).first())
    }

    @Test fun aScreensLayoutIsStoredForThatScreen() = runTest {
        val library = testLibrary()
        library.prefs.set(LayoutScreen.FEED.pref, FeedDensity(list = true))
        assertTrue(LayoutDensityUseCase(library.prefs).density(LayoutScreen.FEED).first { it.list }.list)
    }

    @Test fun searchKeysFollowTheTriggerAndTheKeysTheUserSet() = runTest {
        val library = testLibrary()
        library.prefs.set(searchKeyPref("ext"), "yt")
        library.prefs.set(SearchTriggerPref, "!")
        assertEquals(SearchKeys("!", mapOf("ext" to "yt")), SearchKeysUseCase(library.prefs, library.browse).keys().first { it.trigger == "!" && it.overrides.isNotEmpty() })
    }

    @Test fun upNextIsEmptyWithoutRelatedItems() = runTest {
        val library = testLibrary()
        assertTrue(AutoloadUseCase(library.channels).upNext(null, "s").first().items.isEmpty())
    }

    @Test fun theTitlesLanguageCountStartsAtNoChange() = runTest {
        assertEquals(0, TitlesChangesUseCase(testLibrary().titles).changes("s").first())
    }

    @Test fun anAdultSourceShowsOnlyWhereAdultContentDoes() {
        val all = listOf(source("general"), source("adult", Audience.ADULT))
        assertEquals(listOf("general"), browseSources(all, ContentRating.SUGGESTIVE, sfw = false).map { it.key })
        assertEquals(listOf("general"), browseSources(all, ContentRating.PORNOGRAPHIC, sfw = true).map { it.key })
        assertEquals(listOf("general", "adult"), browseSources(all, ContentRating.PORNOGRAPHIC, sfw = false).map { it.key })
    }

    @Test fun sourceIconsKeepTheExtensionIconsAndAddNoneForASourceWithout() {
        val icon = byteArrayOf(1)
        assertEquals(setOf("ext"), sourceIcons(mapOf("ext" to icon), listOf(source("ext#a"))).keys)
        val none = installedSources(emptyList(), ContentRating.SAFE, sfw = false)
        assertEquals(emptyList(), none.browseSources)
        assertTrue(none.names.isEmpty())
    }
}
