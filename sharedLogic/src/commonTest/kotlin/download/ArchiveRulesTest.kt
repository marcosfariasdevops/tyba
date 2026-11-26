package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ArchiveRulesTest {
    private fun item(source: String = "yt", type: ContentType = ContentType.VIDEO, seconds: Long? = 600) =
        PlayItem(source, "i", type, "T", "u", durationSeconds = seconds)

    @Test fun noRuleKeepsTheRequest() {
        assertEquals(ArchivePlan(720, false), emptyList<ArchiveRule>().plan(item(), 720, false))
    }

    @Test fun firstMatchWins() {
        val rules = listOf(ArchiveRule(source = "bili", action = ArchiveAction.ARCHIVE), ArchiveRule(action = ArchiveAction.NEVER))
        assertEquals(ArchivePlan(720, false), rules.plan(item("bili"), 720, false))
        assertNull(rules.plan(item("yt"), 720, false))
    }

    @Test fun lengthMatchesOnlyLongerKnownItems() {
        val rules = listOf(ArchiveRule(longerThanSeconds = 3600))
        assertNull(rules.plan(item(seconds = 3601), 720, false))
        assertEquals(ArchivePlan(720, false), rules.plan(item(seconds = 3600), 720, false))
        assertEquals(ArchivePlan(720, false), rules.plan(item(seconds = null), 720, false))
    }

    @Test fun typeAudioOnlyAndQualityCap() {
        val rules = listOf(
            ArchiveRule(type = ContentType.MUSIC, action = ArchiveAction.AUDIO_ONLY),
            ArchiveRule(action = ArchiveAction.MAX_QUALITY, maxHeight = 480),
        )
        assertEquals(ArchivePlan(1080, true), rules.plan(item(type = ContentType.MUSIC), 1080, false))
        assertEquals(ArchivePlan(480, false), rules.plan(item(), 1080, false))
        assertEquals(ArchivePlan(360, false), rules.plan(item(), 360, false))
        assertEquals(ArchivePlan(480, false), rules.plan(item(), null, false))
    }
}
