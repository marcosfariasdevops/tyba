package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.sharedui.settings.ChangeEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.ChangeType
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.ChangelogRelease
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.Inline
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.changeType
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.inlineRuns
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.parseChangelog
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.parseEntry
import kotlin.test.Test
import kotlin.test.assertEquals

class ChangelogTest {
    @Test
    fun splitsByReleaseKeepingOrderVersionAndDate() {
        val text = "# Changelog\n\n## 0.7.2 - 2026-11-20\n### Fixed\n- ui: a\n\n## 0.7.1 - 2026-11-10\n- b\n"
        val releases = parseChangelog(text)
        assertEquals(listOf("0.7.2", "0.7.1"), releases.map { it.version })
        assertEquals(listOf("2026-11-20", "2026-11-10"), releases.map { it.date })
        assertEquals(listOf(ChangeEntry(ChangeType.FIXED, "ui", "a")), releases[0].entries)
        assertEquals(listOf(ChangeEntry(ChangeType.OTHER, null, "b")), releases[1].entries)
    }

    @Test
    fun noHeadingsGivesNothing() = assertEquals(emptyList(), parseChangelog("just text\n- x"))

    @Test
    fun aTitleWithoutADateKeepsTheVersion() = assertEquals(ChangelogRelease("0.10.0", null, emptyList()), parseChangelog("## 0.10.0\n").single())

    @Test
    fun headingsMapToTypesFromKeepAChangelogAndTheTagNotes() {
        mapOf(
            "Added" to ChangeType.ADDED, "Features" to ChangeType.ADDED, "Changed" to ChangeType.CHANGED, "Fixed" to ChangeType.FIXED, "Fixes" to ChangeType.FIXED,
            "Performance" to ChangeType.PERFORMANCE, "Removed" to ChangeType.REMOVED, "Deprecated" to ChangeType.DEPRECATED, "Security" to ChangeType.SECURITY,
            "Breaking changes" to ChangeType.BREAKING, "Something else" to ChangeType.OTHER,
        ).forEach { (heading, type) -> assertEquals(type, changeType(heading), heading) }
    }

    @Test
    fun theTagNotesBoldScopeIsTheArea() = assertEquals(
        ChangeEntry(ChangeType.FIXED, "extension-api", "1.34.0 book type (#12)"),
        parseChangelog("## 0.10.0 - 2026-11-30\n\n### Fixes\n\n- **extension-api:** 1.34.0 book type (#12)\n").single().entries.single(),
    )

    @Test
    fun aConventionalHeaderGivesItsOwnTypeAndScope() {
        assertEquals(ChangeEntry(ChangeType.PERFORMANCE, "android", "ship profiles"), parseEntry("perf(android): ship profiles", ChangeType.OTHER))
        assertEquals(ChangeEntry(ChangeType.ADDED, null, "a thing"), parseEntry("feat!: a thing", ChangeType.FIXED))
    }

    @Test
    fun anEntryWithoutAnAreaKeepsItsText() {
        assertEquals(ChangeEntry(ChangeType.ADDED, null, "Show the time: 10 s"), parseEntry("Show the time: 10 s", ChangeType.ADDED))
        assertEquals(ChangeEntry(ChangeType.ADDED, null, "Note: a sentence"), parseEntry("Note: a sentence", ChangeType.ADDED))
    }

    @Test
    fun inlineCodeAndLinksAreRunsOfTheirOwn() = assertEquals(
        listOf(
            Inline.Plain("use "),
            Inline.Code("tyba-gradle"),
            Inline.Plain(", see "),
            Inline.Link("the docs", "https://example.org/docs"),
            Inline.Plain(" or "),
            Inline.Link("https://example.org", "https://example.org"),
        ),
        inlineRuns("use `tyba-gradle`, see [the docs](https://example.org/docs) or https://example.org"),
    )

    @Test
    fun aBareUrlLeavesTrailingPunctuationOut() = assertEquals(
        listOf(Inline.Plain("see "), Inline.Link("https://example.org/a", "https://example.org/a"), Inline.Plain(".")),
        inlineRuns("see https://example.org/a."),
    )

    @Test
    fun plainTextIsOneRun() = assertEquals(listOf(Inline.Plain("nothing special")), inlineRuns("nothing special"))
}
