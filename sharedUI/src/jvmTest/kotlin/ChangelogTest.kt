package io.gitlab.marcosfariasdev.tyba.sharedui

import kotlin.test.Test
import kotlin.test.assertEquals

class ChangelogTest {
    @Test
    fun splitsBySectionKeepingOrder() {
        val text = "# Changelog\n\n## 0.7.2 - 2026-11-20\n### Fixed\n- a\n\n## 0.7.1 - 2026-11-10\n- b\n"
        val releases = parseChangelog(text)
        assertEquals(listOf("0.7.2 - 2026-11-20", "0.7.1 - 2026-11-10"), releases.map { it.title })
        assertEquals(listOf("### Fixed", "- a", ""), releases[0].lines)
        assertEquals(listOf("- b", ""), releases[1].lines)
    }

    @Test
    fun noHeadingsGivesNothing() = assertEquals(emptyList(), parseChangelog("just text\n- x"))
}
