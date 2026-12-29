package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Segment
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlaybackSessionTest {
    private val sponsor = Segment(10.0, 20.0, SegmentCategory.SPONSOR)
    private val skipAll = SegmentCategory.entries.associateWith { SegmentAction.SKIP }

    private fun session() = PlaybackSession(PlayItem("s", "a", ContentType.VIDEO, "t", "u"), startedAtMillis = 0)

    private fun st(
        playing: Boolean,
        pos: Long = 1_000,
        started: Boolean = true,
        loaded: Boolean = true,
        buffering: Boolean = false,
        subs: List<Track> = emptyList(),
    ) = EngineState(loaded = loaded, started = started, playing = playing, buffering = buffering, positionMillis = pos, durationMillis = 60_000, subtitleTracks = subs)

    private fun PlaybackSession.at(es: EngineState, now: Long, live: Boolean = false, actions: Map<SegmentCategory, SegmentAction> = skipAll) = tick(es, now, live, listOf(sponsor), actions)

    @Test fun nothingBeforeTheEngineLoads() {
        assertEquals(Tick(), session().at(st(true, loaded = false), 1_000))
    }

    @Test fun captionsArePickedOncePerLoad() {
        val s = session()
        val subs = listOf(Track("1", "English", "en"))
        assertFalse(s.at(st(false, started = false), 0).pickCaptions)
        assertTrue(s.at(st(false, started = false, subs = subs), 100).pickCaptions)
        assertFalse(s.at(st(false, started = false, subs = subs), 200).pickCaptions)
        s.loaded()
        assertTrue(s.at(st(false, started = false, subs = subs), 300).pickCaptions)
    }

    @Test fun aTrackThatComesLateIsPickedFromOnlyWhileNoCaptionsShow() {
        val inside = Track("1", "English", "en")
        val late = Track("2", "Transcript", "und")
        val s = session()
        assertTrue(s.at(st(true, subs = listOf(inside)), 0).pickCaptions)
        assertTrue(s.at(st(true, subs = listOf(inside, late)), 100).pickCaptions)
        assertFalse(s.at(st(true, subs = listOf(inside, late)), 200).pickCaptions)
        s.loaded()
        assertTrue(s.at(st(true, subs = listOf(inside)), 300).pickCaptions)
        assertFalse(s.at(st(true, subs = listOf(inside, late)).copy(selectedSubtitle = "1"), 400).pickCaptions)
    }

    @Test fun aPickTheAppMadeIsMadeAgainWhenMoreTracksComeAndTheUsersIsLeftAlone() {
        val second = listOf(Track("1", "Português (Portugal)", "pt"))
        val both = listOf(Track("2", "Português (Brasil)", "pt"), Track("1", "Português (Portugal)", "pt"))
        val s = session()
        assertTrue(s.at(st(true, subs = second), 0).pickCaptions)
        s.autoPicked = "1"
        assertTrue(s.at(st(true, subs = both).copy(selectedSubtitle = "1"), 100).pickCaptions)
        s.loaded()
        s.at(st(true, subs = second), 200)
        s.autoPicked = null
        assertFalse(s.at(st(true, subs = both).copy(selectedSubtitle = "1"), 300).pickCaptions)
    }

    @Test fun nothingIsRecordedOrSkippedUntilTheVideoStarts() {
        val s = session()
        val t = s.at(st(true, pos = 12_000, started = false), 6_000)
        assertFalse(t.recordProgress)
        assertFalse(t.saveWatch)
        assertEquals(SkipDecision.None, t.skip)
        assertEquals(0, s.watchedMillis)
    }

    @Test fun recordsEveryFiveSecondsWhilePlaying() {
        val s = session()
        val recorded = listOf(1_000L, 4_999L, 5_000L, 9_999L, 10_000L).filter {
            val t = s.at(st(true), it)
            assertEquals(t.recordProgress, t.saveWatch)
            t.saveWatch
        }
        assertEquals(listOf(5_000L, 10_000L), recorded)
    }

    @Test fun recordsOnPause() {
        val s = session()
        s.at(st(true), 1_000)
        val pause = s.at(st(false), 2_000)
        assertTrue(pause.recordProgress)
        assertTrue(pause.saveWatch)
        val again = s.at(st(false), 3_000)
        assertFalse(again.recordProgress)
        assertFalse(again.saveWatch)
    }

    @Test fun liveSavesTheWatchButNotProgressAndNeverSkips() {
        val t = session().at(st(true, pos = 12_000), 5_000, live = true)
        assertTrue(t.saveWatch)
        assertFalse(t.recordProgress)
        assertEquals(SkipDecision.None, t.skip)
    }

    @Test fun skipsWaitUntilReallyPlaying() {
        val s = session()
        assertEquals(SkipDecision.None, s.at(st(false, pos = 12_000), 1_000).skip)
        assertEquals(SkipDecision.None, s.at(st(true, pos = 12_000, buffering = true), 2_000).skip)
        assertEquals(SkipDecision.Skip(sponsor, 20_000), s.at(st(true, pos = 12_000), 3_000).skip)
    }

    @Test fun eachSegmentIsHandledOncePerPass() {
        val s = session()
        assertEquals(SkipDecision.Skip(sponsor, 20_000), s.at(st(true, pos = 12_000), 1_000).skip)
        assertEquals(SkipDecision.None, s.at(st(true, pos = 12_500), 1_500).skip)
        s.looped()
        assertEquals(SkipDecision.Skip(sponsor, 20_000), s.at(st(true, pos = 12_000), 2_000).skip)
    }

    @Test fun askIsOfferedOnce() {
        val s = session()
        val ask = skipAll + (SegmentCategory.SPONSOR to SegmentAction.ASK)
        assertEquals(SkipDecision.Ask(sponsor), s.at(st(true, pos = 12_000), 1_000, actions = ask).skip)
        assertEquals(SkipDecision.None, s.at(st(true, pos = 12_500), 1_500, actions = ask).skip)
    }

    @Test fun watchTimeCountsPlayingOnly() {
        val s = session()
        var now = 1_000_000L
        for (i in 0..12) {
            s.at(st(true), now)
            now += 1_000
        }
        s.at(st(true, buffering = true), now)
        now += 30_000
        s.at(st(false), now)
        assertEquals(13_000, s.watchedMillis)
    }
}
