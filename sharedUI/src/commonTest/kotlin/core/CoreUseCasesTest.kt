package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SearchTriggerPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.searchKeyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.FakeBuiltInSources
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.hiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The shared use cases of core (docs/ui.md) over the in-memory repositories of testGraph(). */
class CoreUseCasesTest {
    private fun source(key: String, audience: Audience = Audience.GENERAL) = BrowseSource(key, null, key, null, emptySet(), audience)

    @Test fun aLinkDomainOpensWithoutAskingOnceTrusted() = runTest {
        val graph = testGraph()
        val links = LinkTrustUseCase(graph.linkResolver, graph.gatekeeper).events()
        assertFalse(links.isTrusted("https://example.com/watch"))
        links.trust("example.com")
        assertTrue(links.isTrusted("https://example.com/watch"))
    }

    @Test fun theSfwSwitchIsOfferedAboveSuggestiveAndFollowsSfwMode() = runTest {
        val graph = testGraph()
        val gate = ContentGateUseCase(graph.prefs, graph.gatekeeper)
        graph.prefs.set(MaxContentRatingPref, ContentRating.SUGGESTIVE)
        assertFalse(gate.sfw().first().offered)
        graph.prefs.set(MaxContentRatingPref, ContentRating.EROTICA)
        graph.prefs.set(SfwModePref, true)
        assertEquals(SfwToggle(offered = true, on = true), gate.sfw().first { it.offered })
    }

    @Test fun anEmptyStoredListIsNotHiddenByTheGate() = runTest {
        val graph = testGraph()
        assertNull(ContentGateUseCase(graph.prefs, graph.gatekeeper).hiddenBy(StoredList.History).first())
    }

    @Test fun aScreensLayoutIsStoredForThatScreen() = runTest {
        val graph = testGraph()
        graph.prefs.set(LayoutScreen.FEED.pref, FeedDensity(list = true))
        assertTrue(LayoutDensityUseCase(graph.prefs).density(LayoutScreen.FEED).first { it.list }.list)
    }

    @Test fun searchKeysFollowTheTriggerAndTheKeysTheUserSet() = runTest {
        val graph = testGraph()
        graph.prefs.set(searchKeyPref("ext"), "yt")
        graph.prefs.set(SearchTriggerPref, "!")
        assertEquals(SearchKeys("!", mapOf("ext" to "yt")), SearchKeysUseCase(graph.prefs, graph.browse).keys().first { it.trigger == "!" && it.overrides.isNotEmpty() })
    }

    @Test fun theTitlesLanguageCountStartsAtNoChange() = runTest {
        assertEquals(0, TitlesChangesUseCase(testGraph().titles).changes("s").first())
    }

    @Test fun anAdultSourceShowsOnlyWhereAdultContentDoes() {
        val all = listOf(source("general"), source("adult", Audience.ADULT))
        assertEquals(listOf("general"), browseSources(all, ContentRating.SUGGESTIVE, sfw = false).map { it.key })
        assertEquals(listOf("general"), browseSources(all, ContentRating.PORNOGRAPHIC, sfw = true).map { it.key })
        assertEquals(listOf("general", "adult"), browseSources(all, ContentRating.PORNOGRAPHIC, sfw = false).map { it.key })
    }

    @Test fun theAppsOwnSourcesAreListedAndAnAdultOneHidesInSfwMode() = runTest {
        val own = FakeBuiltInSources("@own").apply { sources.value = listOf(listed("calm"), listed("night", Audience.ADULT)) }
        val graph = testGraph(builtInSources = listOf(own))
        graph.prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC)
        val sources = InstalledSourcesUseCase(graph.extensions, graph.prefs, graph.get())
        assertEquals(listOf("@own#calm", "@own#night"), sources.sources().first().browseSources.orEmpty().map { it.key })
        graph.prefs.set(SfwModePref, true)
        val safe = sources.sources().first { it.browseSources.orEmpty().size == 1 }
        assertEquals("@own#calm", safe.browseSources.orEmpty().single().key)
        assertEquals(HiddenBy.SFW_MODE, safe.hiddenBy("@own#night", sfwOffered = true))
        assertNull(safe.hiddenBy("@own#calm", sfwOffered = true))
    }

    @Test fun sourceIconsKeepTheExtensionIconsAndAddNoneForASourceWithout() {
        val icon = byteArrayOf(1)
        assertEquals(setOf("ext"), sourceIcons(mapOf("ext" to icon), listOf(source("ext#a"))).keys)
        val none = installedSources(emptyList(), emptyList(), ContentRating.SAFE, sfw = false)
        assertEquals(emptyList(), none.browseSources)
        assertTrue(none.names.isEmpty())
    }
}
