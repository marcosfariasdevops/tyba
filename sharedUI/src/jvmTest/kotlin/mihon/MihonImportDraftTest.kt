package io.gitlab.marcosfariasdev.tyba.sharedui.mihon

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CategoryTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ImportExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourceHosts
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourceMatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourcePick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.sampleMihonBackup
import io.gitlab.marcosfariasdev.tyba.sharedui.testLibrary
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class MihonImportDraftTest {
    private fun draft() = MihonImportDraft(
        runBlocking { testLibrary().backup.previewMihon(sampleMihonBackup()) },
        listOf(ImportExtension("x", "X"), ImportExtension("y", "Y")),
        listOf("Old"),
    )

    @Test fun startsWithEveryCategoryAsATagAndFollowOn() {
        val d = draft()
        assertEquals(mapOf(1L to CategoryTarget.Tag("Reading"), 2L to CategoryTarget.Tag("Favourites"), 3L to CategoryTarget.Tag("Later")), d.categories.toMap())
        assertEquals(true, d.follow)
        assertEquals(0, d.importable)
    }

    @Test fun aPickIsKeptWhenTheMatchesComeIn() {
        val d = draft()
        d.pick(1001, "x")
        assertEquals(SourcePick("x", SourceMatch.PICKED), d.picks[1001L])
        d.matched(
            mapOf(1001L to SourcePick("y", SourceMatch.DOMAIN), 2002L to SourcePick("y", SourceMatch.NAME), 3003L to null),
            SourceHosts(mapOf(1001L to "https://a.test"), emptyList()),
        )
        assertEquals(SourcePick("x", SourceMatch.PICKED), d.picks[1001L])
        assertEquals(SourcePick("y", SourceMatch.NAME), d.picks[2002L])
        d.matched(mapOf(2002L to SourcePick("x", SourceMatch.DOMAIN)), null)
        assertEquals(SourcePick("x", SourceMatch.DOMAIN), d.picks[2002L])
    }

    @Test fun aSkippedSourceStaysSkipped() {
        val d = draft()
        d.pick(1001, null)
        d.matched(mapOf(1001L to SourcePick("y", SourceMatch.NAME)), null)
        assertEquals(null, d.picks[1001L])
    }

    @Test fun worksOfSourcesWithoutAPickAreNotImported() {
        val d = draft()
        d.matched(mapOf(1001L to SourcePick("x", SourceMatch.NAME), 2002L to SourcePick("x", SourceMatch.NAME), 3003L to SourcePick("x", SourceMatch.NAME)), null)
        assertEquals(3, d.importable)
        d.pick(3003, null)
        assertEquals(listOf("Gamma"), d.notImported.map { it.second })
        assertEquals("Gone Site", d.notImported.single().first.name)
        assertEquals(2, d.importable)
    }

    @Test fun theMappingCarriesHostsPicksAndCategories() {
        val d = draft()
        d.matched(mapOf(1001L to SourcePick("x", SourceMatch.DOMAIN)), SourceHosts(mapOf(1001L to "https://a.test"), emptyList()))
        d.categories[3] = CategoryTarget.Skip
        d.follow = false
        val m = d.mapping()
        assertEquals(mapOf(1001L to "https://a.test"), m.baseUrls)
        assertEquals(CategoryTarget.Skip, m.categories[3L])
        assertEquals("x", m.sources[1001L])
        assertEquals(null, m.sources[3003L])
        assertEquals(false, m.follow)
    }
}
