package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.encodeSubtitles
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.writeText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ResolvedMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.PlaybackAsk
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.StreamRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiEnabledPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FieldStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.FakeDeviceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.FakeDeviceTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.deviceGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** docs/player.md, "Subtitles": the subtitles AI makes, picked and left like the ones of what plays. */
@OptIn(ExperimentalCoroutinesApi::class)
class AiSubtitlesInPlayerTest {
    private val engine = FakeEngine(loadedState = { source -> EngineState(loaded = true, subtitleTracks = source.subtitles.mapIndexed { i, it -> Track(if (i == 0) "own" else "own$i", it.label, it.language) }) })
    private val item = PlayItem("ext.none", "v1", ContentType.VIDEO, "T", "https://e/v1")

    private class Player(val graph: TestGraph, val controller: PlayerController) {
        val controls get() = assertNotNull(controller.controls.value)

        suspend fun await(status: FieldStatus): AiSubtitles = assertNotNull(assertNotNull(controller.controls.first { it?.ai?.status == status }).ai)
    }

    /** An item with English captions, which its source translates into Japanese alone, plays for somebody who reads Portuguese, with this device for subtitles. */
    private fun playing(automatic: Boolean, block: suspend Player.() -> Unit) = runTest {
        val graph = deviceGraph(TranslatedField.SUBTITLE, automatic, FakeDeviceModels(), FakeDeviceTranslator())
        val dir = tempDirectory()
        val video = (dir / "v.mp4").also { it.writeText("x") }
        val captions = (dir / "v.en.vtt").also { it.writeText("WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nHi\n") }
        graph.db.downloads().upsert(
            DownloadEntry(
                source = item.source, itemId = item.itemId, type = item.type, title = item.title, url = item.url, kind = DownloadKind.MANUAL, status = DownloadStatus.DONE,
                path = video.toString(), subtitlesJson = encodeSubtitles(listOf(Subtitle(captions.toString(), "en"))), createdAtMillis = 1,
            ),
        )
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        // why: a download keeps no translations of its source, and an extension would run on real threads
        val streams = object : StreamRepository by graph.streams {
            override suspend fun resolveMedia(item: PlayItem, part: Int?, reuse: Detail?, forDownload: Boolean, later: CoroutineScope?, playback: PlaybackAsk?): ResolvedMedia = graph.streams.resolveMedia(item, part, reuse, forDownload, later, playback).let { media ->
                media.copy(streams = media.streams.copy(subtitles = media.streams.subtitles.map { it.copy(translateUrl = (dir / "v.{lang}.vtt").toString()) }, translations = listOf("ja")))
            }
        }
        val controller = PlayerController(graph, engine, scope, systemLanguage = { "pt" }, subtitleDir = dir, streams = streams)
        try {
            controller.play(item)
            engine.begin()
            Player(graph, controller).block()
        } finally {
            scope.cancel()
            graph.stop()
            graph.db.close()
        }
    }

    private val aiInUse get() = engine.state.value.let { it.selectedSubtitle != null && it.selectedSubtitle == it.aiTrack?.id }

    @Test fun pickedTheyShowOnceTheyAreThereAndTheirLanguageIsRemembered() = playing(automatic = false) {
        assertEquals("en" to "pt-BR", await(FieldStatus.OFFERED).let { it.from to it.target })
        assertTrue(controls.subtitlesMenu)
        controller.selectSubtitle("own")
        controller.translateSubtitlesWithAi()
        assertTrue(await(FieldStatus.DONE).selected)
        assertTrue(aiInUse)
        // the list has the ones of the item alone
        assertEquals(listOf("own"), controls.subtitles.map { it.id })
        assertEquals("pt-BR", graph.prefs.prefValue(SubtitlesLanguagePref))
        // another one is picked
        controller.selectSubtitle("own")
        assertEquals("own", engine.state.value.selectedSubtitle)
        assertEquals(false, controller.controls.first { it?.ai?.selected == false }?.ai?.selected)
        assertEquals("own", engine.state.value.selectedSubtitle)
    }

    @Test fun theShortcutTurnsThemOffAndOnAgain() = playing(automatic = false) {
        await(FieldStatus.OFFERED)
        controller.translateSubtitlesWithAi()
        await(FieldStatus.DONE)
        controller.toggleSubtitles()
        assertNull(engine.state.value.selectedSubtitle)
        assertEquals("", graph.prefs.prefValue(SubtitlesLanguagePref))
        controller.toggleSubtitles()
        await(FieldStatus.DONE)
        assertTrue(aiInUse)
        // turned off after others, the others come back
        controller.selectSubtitle("own")
        controller.toggleSubtitles()
        controller.toggleSubtitles()
        assertEquals("own", engine.state.value.selectedSubtitle)
    }

    @Test fun theOnesTheSourceTranslatesTakeTheirPlace() = playing(automatic = true) {
        graph.prefs.set(SubtitlesLanguagePref, "pt")
        controller.play(item)
        engine.begin()
        await(FieldStatus.DONE)
        assertTrue(aiInUse)
        val loads = engine.loaded.size
        controller.translateSubtitles("ja")
        engine.loadCount.first { it > loads }
        engine.begin()
        assertEquals("ja", engine.state.value.ownSubtitles.first { it.id == engine.state.value.selectedSubtitle }.language)
        assertEquals(false, controls.ai?.selected)
    }

    @Test fun nobodyChosenMeanwhileGivesBackTheOnesThatWereInUse() = playing(automatic = false) {
        await(FieldStatus.OFFERED)
        controller.selectSubtitle("own")
        controller.translateSubtitlesWithAi()
        await(FieldStatus.DONE)
        assertTrue(aiInUse)
        graph.get<TranslationProviders>().choose(null, listOf(TranslatedField.SUBTITLE))
        controller.controls.first { it?.ai?.providerId == null }
        assertEquals("own", engine.state.value.selectedSubtitle)
    }

    @Test fun theShortcutBringsBackOnlyWhatCanBe() = playing(automatic = false) {
        await(FieldStatus.OFFERED)
        controller.translateSubtitlesWithAi()
        await(FieldStatus.DONE)
        controller.toggleSubtitles()
        // others are picked and turned off in the panel since
        controller.selectSubtitle("own")
        controller.selectSubtitle(null)
        controller.toggleSubtitles()
        assertEquals("own", engine.state.value.selectedSubtitle)
        // nobody makes them any more
        controller.translateSubtitlesWithAi()
        await(FieldStatus.DONE)
        controller.toggleSubtitles()
        graph.prefs.set(AiEnabledPref, false)
        controller.controls.first { it?.ai == null }
        controller.toggleSubtitles()
        assertEquals("own", engine.state.value.selectedSubtitle)
    }

    @Test fun aReloadShowsThemAgain() = playing(automatic = false) {
        await(FieldStatus.OFFERED)
        controller.translateSubtitlesWithAi()
        await(FieldStatus.DONE)
        controller.setAudioOnly(true)
        assertEquals(2, engine.loaded.size)
        engine.begin()
        assertTrue(aiInUse)
        // mpv gives a track that it reads again another id
        engine.state.update { es -> es.copy(subtitleTracks = es.subtitleTracks.map { if (it.id == es.aiTrack?.id) it.copy(id = "9") else it }) }
        assertEquals("9", engine.state.value.selectedSubtitle)
    }

    @Test fun anotherItemStartsWithoutThem() = playing(automatic = false) {
        await(FieldStatus.OFFERED)
        controller.translateSubtitlesWithAi()
        await(FieldStatus.DONE)
        controller.play(item)
        assertEquals(false, await(FieldStatus.OFFERED).selected)
        assertNull(engine.state.value.aiTrack)
        controller.close()
        assertNull(controller.controls.first { it == null })
    }

    @Test fun byThemselvesTheyWaitForCaptionsToBeWanted() = playing(automatic = true) {
        await(FieldStatus.OFFERED)
        graph.prefs.set(SubtitlesLanguagePref, "en")
        controller.play(item)
        engine.begin()
        await(FieldStatus.DONE)
        assertTrue(aiInUse)
    }
}
