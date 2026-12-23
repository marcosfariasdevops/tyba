package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Post
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.ComicWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.MusicArtist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfVolume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.Volume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.VolumeKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.VolumeTitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.byEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedui.NoMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.feed.ComicWorkCard
import io.gitlab.marcosfariasdev.tyba.sharedui.feed.ComicWorkCardSkeleton
import io.gitlab.marcosfariasdev.tyba.sharedui.feed.MusicArtistCard
import io.gitlab.marcosfariasdev.tyba.sharedui.feed.MusicArtistCardSkeleton
import io.gitlab.marcosfariasdev.tyba.sharedui.feed.MusicCard
import io.gitlab.marcosfariasdev.tyba.sharedui.feed.MusicCardSkeleton
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.CollectionCard
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.CollectionCardSkeleton
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.PostCard
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.PostCardSkeleton
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testLinkEvents
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Skeletons take the real card's shape for every [CardShape], and [DelayedSkeleton] waits before it shows (#1425). */
@OptIn(ExperimentalTestApi::class)
class SkeletonShapeTest : UiTest() {
    private fun item(type: ContentType) = PlayItem("test", "i", type, "Title", "https://x/i")

    private fun ComposeUiTest.assertSkeletonCardMatchesMediaCard(shape: CardShape, type: ContentType) {
        setContent {
            TestHost(testGraph()) {
                Column(Modifier.width(200.dp)) {
                    SkeletonCard(shape = shape)
                    MediaCard(MediaItemUi(item(type)), NoMenu, {})
                }
            }
        }
        waitForIdle()
        val skeleton = onNodeWithTag("skeleton-thumb", useUnmergedTree = true).getBoundsInRoot()
        val card = onNodeWithTag("card-thumb", useUnmergedTree = true).getBoundsInRoot()
        assertEquals(card.width.value, skeleton.width.value, 0.5f)
        assertEquals(card.height.value, skeleton.height.value, 0.5f)
        assertEquals(card.height.value / card.width.value, skeleton.height.value / skeleton.width.value, 0.01f)
    }

    private fun ComposeUiTest.assertSkeletonRowMatchesMediaRow(shape: CardShape, type: ContentType) {
        setContent {
            TestHost(testGraph()) {
                Column(Modifier.width(400.dp)) {
                    SkeletonRow(shape = shape)
                    MediaRow(MediaItemUi(item(type)), NoMenu, {})
                }
            }
        }
        waitForIdle()
        val skeleton = onNodeWithTag("skeleton-thumb", useUnmergedTree = true).getBoundsInRoot()
        val row = onNodeWithTag("row-thumb", useUnmergedTree = true).getBoundsInRoot()
        assertEquals(row.width.value, skeleton.width.value, 0.5f)
        assertEquals(row.height.value, skeleton.height.value, 0.5f)
        assertEquals(row.height.value / row.width.value, skeleton.height.value / skeleton.width.value, 0.01f)
    }

    @Test fun aLandscapeSkeletonCardMatchesAMediaCard() = runComposeUiTest {
        assertSkeletonCardMatchesMediaCard(CardShape.LANDSCAPE, ContentType.VIDEO)
    }

    @Test fun aPortraitSkeletonCardMatchesAMediaCard() = runComposeUiTest {
        assertSkeletonCardMatchesMediaCard(CardShape.PORTRAIT, ContentType.COMIC)
    }

    @Test fun aSquareSkeletonCardMatchesAMediaCard() = runComposeUiTest {
        assertSkeletonCardMatchesMediaCard(CardShape.SQUARE, ContentType.MUSIC)
    }

    @Test fun aLandscapeSkeletonRowMatchesAMediaRow() = runComposeUiTest {
        assertSkeletonRowMatchesMediaRow(CardShape.LANDSCAPE, ContentType.VIDEO)
    }

    @Test fun aPortraitSkeletonRowMatchesAMediaRow() = runComposeUiTest {
        assertSkeletonRowMatchesMediaRow(CardShape.PORTRAIT, ContentType.COMIC)
    }

    @Test fun aSquareSkeletonRowMatchesAMediaRow() = runComposeUiTest {
        assertSkeletonRowMatchesMediaRow(CardShape.SQUARE, ContentType.MUSIC)
    }

    @Test fun aPlaylistsSkeletonRowMatchesItsRows() = runComposeUiTest {
        setContent {
            TestHost(testGraph()) {
                val layout = gridLayout(FeedDensity(list = true), 400.dp, multiColumnList = false)
                Column(Modifier.width(400.dp)) {
                    PlaylistMediaRow(MediaItemUi(item(ContentType.VIDEO)), NoMenu, layout, current = false, {})
                    MediaGrid(layout) { playlistSkeletons(layout, count = 1) }
                }
            }
        }
        waitForIdle()
        val skeleton = onNodeWithTag("playlist-skeleton", useUnmergedTree = true).getBoundsInRoot()
        val row = onNodeWithTag("playlist-row", useUnmergedTree = true).getBoundsInRoot()
        assertEquals(row.height.value, skeleton.height.value, 0.5f)
        assertEquals(row.width.value, skeleton.width.value, 0.5f)
    }

    @Test fun delayedSkeletonComposesNothingUntilTheDelayPasses() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent {
            TestHost(testGraph()) {
                DelayedSkeleton(delayMillis = 200) { Text("Ready", Modifier.testTag("delayed")) }
            }
        }
        onNodeWithTag("delayed").assertDoesNotExist()
        mainClock.advanceTimeBy(150)
        onNodeWithTag("delayed").assertDoesNotExist()
        mainClock.advanceTimeBy(100)
        onNodeWithTag("delayed").assertExists()
    }

    @Test fun theLastCardShapePrefIsDeviceLocalAndReadsUnknownAsLandscape() {
        val pref = lastCardShapePref("browse/source")
        assertEquals("device.lastCardShape.browse/source", pref.key)
        assertEquals(PrefScope.DEVICE, pref.scope)
        assertEquals(CardShape.LANDSCAPE, pref.default)
        assertEquals("PORTRAIT", pref.encode(CardShape.PORTRAIT))
        assertEquals(CardShape.PORTRAIT, pref.decode("PORTRAIT"))
        assertNull(pref.decode("DIAGONAL"))
    }

    @Test fun lastShapeStartsAsLandscape() = runComposeUiTest {
        var shape: CardShape? = null
        val graph = testGraph()
        setContent { TestHost(graph) { shape = rememberPref(graph.prefs, lastCardShapePref("browse/source")).value } }
        waitForIdle()
        assertEquals(CardShape.LANDSCAPE, shape)
    }

    private fun ComposeUiTest.assertArtBox(skeletonTag: String, cardTag: String, skeletonIndex: Int = 0) {
        waitForIdle()
        val skeleton = onAllNodesWithTag(skeletonTag, useUnmergedTree = true)[skeletonIndex].getBoundsInRoot()
        val card = onAllNodesWithTag(cardTag, useUnmergedTree = true)[0].getBoundsInRoot()
        assertEquals(card.width.value, skeleton.width.value, 0.5f)
        assertEquals(card.height.value, skeleton.height.value, 0.5f)
    }

    @Test fun workGroupCardSkeletonMatchesWorkGroupCard() = runComposeUiTest {
        val item = PlayItem("test", "i", ContentType.VIDEO, "Title", "https://x/i")
        val group = WorkGroupUi(
            key = "k",
            title = "Title",
            contentType = ContentType.VIDEO,
            primary = MediaItemUi(item),
            countLine = "2 episodes",
            numbersLine = "Ep. 1–2",
            expandLabel = "Show entries",
            collapseLabel = "Hide entries",
        )
        val layout = GridLayout(FeedDensity.AUTO, 200.dp)
        setContent {
            TestHost(testGraph()) {
                Column(Modifier.width(200.dp)) {
                    WorkGroupCardSkeleton(shape = CardShape.PORTRAIT)
                    WorkGroupCard(group, NoMenu, layout, {}, expanded = false, onToggleExpanded = {})
                }
            }
        }
        assertArtBox("skeleton-thumb", "card-thumb")
    }

    @Test fun comicWorkCardSkeletonMatchesComicWorkCard() = runComposeUiTest {
        val chapter = FeedItem(
            "rss", "c1", "w1", "Creator", ContentType.COMIC, "Chapter 1", "https://x/c1",
            publishedAtMillis = 1, fetchedAtMillis = 1, entry = EntryRef("w1", "Work", sectionId = "v1", section = 1, number = 1.0),
        )
        val work = ComicWork(SubKey("rss", "w1"), "Work", null, 1, 1, chapter, newest = chapter)
        setContent {
            TestHost(testGraph()) {
                Column(Modifier.width(200.dp)) {
                    ComicWorkCardSkeleton()
                    ComicWorkCard(work, {}, {})
                }
            }
        }
        assertArtBox("skeleton-thumb", "comic-cover")
    }

    @Test fun musicCardSkeletonMatchesMusicCard() = runComposeUiTest {
        val item = PlayItem("test", "i", ContentType.MUSIC, "Title", "https://x/i", creatorName = "Artist", durationSeconds = 60)
        setContent {
            TestHost(testGraph()) {
                Column(Modifier.width(200.dp)) {
                    MusicCardSkeleton()
                    MusicCard(item, MediaItemUi(item), {})
                }
            }
        }
        assertArtBox("skeleton-thumb", "music-card-thumb")
    }

    @Test fun musicArtistCardSkeletonMatchesMusicArtistCard() = runComposeUiTest {
        val artist = MusicArtist("test", "a", "Artist", null, 1, emptyList())
        setContent {
            TestHost(testGraph()) {
                Column(Modifier.width(200.dp)) {
                    MusicArtistCardSkeleton()
                    MusicArtistCard(artist, {})
                }
            }
        }
        assertArtBox("skeleton-thumb", "music-artist-avatar")
    }

    @Test fun postCardSkeletonMatchesPostCard() = runComposeUiTest {
        val graph = testGraph()
        val post = Post(
            id = "p1",
            url = "https://x/p1",
            creator = CreatorRef("a", "Alpha"),
            text = "Hello",
            images = listOf("https://x/image.jpg"),
        )
        setContent {
            TestHost(graph) {
                Column(Modifier.width(300.dp)) {
                    val links = remember(graph) { testLinkEvents(graph) }
                    PostCardSkeleton()
                    PostCard(post, "rss", NoMenu, links, {})
                }
            }
        }
        assertArtBox("skeleton-thumb", "post-image")
    }

    @Test fun collectionCardSkeletonMatchesCollectionCard() = runComposeUiTest {
        setContent {
            TestHost(testGraph()) {
                Column(Modifier.width(300.dp)) {
                    CollectionCardSkeleton()
                    CollectionCard(
                        title = "Title",
                        line = "Line",
                        description = "Title, Line",
                        onClick = {},
                        modifier = Modifier.fillMaxWidth(),
                        art = { m -> Box(Modifier.testTag("collection-art")) { Box(m) } },
                    )
                }
            }
        }
        assertArtBox("skeleton-thumb", "collection-art")
    }

    private fun comicSeriesBody(): SeriesBody {
        val chapter = Item("c1", ContentType.COMIC, "Chapter 1", "https://x/c1", entry = EntryRef("m", "Manga", sectionId = "v1", section = 1, number = 1.0))
        val volume = Volume("v1", VolumeKind.SOURCE, "Volume 1", 1, emptyList())
        val shelfVolume = ShelfVolume(
            volume = volume,
            title = VolumeTitle.Named("Volume 1"),
            custom = null,
            chapters = listOf(chapter),
            complete = true,
            more = false,
            error = null,
            count = 1,
            numbers = "1",
            finished = 0,
            started = false,
            art = null,
            entries = listOf(chapter).byEntry(emptyList()),
        )
        // why: a shelf shows from two volumes on
        val other = shelfVolume.copy(volume = Volume("v2", VolumeKind.SOURCE, "Volume 2", 2, emptyList()), title = VolumeTitle.Named("Volume 2"))
        val section = Section("v1", "Volume 1", 1, 1)
        val series = Series("m", "Manga", "https://x/m", type = ContentType.COMIC, sections = listOf(section))
        return SeriesBody(
            source = "test",
            info = SeriesInfo("test", series, followed = false),
            comic = true,
            shelved = true,
            sections = listOf(section),
            section = section,
            terms = Terms.of(ContentType.COMIC),
            pages = emptyMap(),
            progress = emptyMap(),
            select = {},
            more = {},
            retry = {},
            shelf = null,
            shelfState = ShelfState(volumes = listOf(shelfVolume, other), open = shelfVolume),
            gate = ContentGate(),
            items = SeriesItemsUi(ItemStatuses.EMPTY, NoMenu, {}, emptyMap()) { _, _, _ -> },
        )
    }

    @Test fun volumeShelfSkeletonMatchesAVolumeCover() = runComposeUiTest {
        val body = comicSeriesBody()
        val layout = GridLayout(FeedDensity.AUTO, 400.dp)
        setContent {
            TestHost(testGraph()) {
                Column(Modifier.width(400.dp)) {
                    VolumeShelfSkeleton()
                    Box(Modifier.height(400.dp)) {
                        MediaGrid(layout) { shelfVolumes(body, layout, {}, null) }
                    }
                }
            }
        }
        assertArtBox("skeleton-thumb", "volume-cover-v1")
    }

    @Test fun chapterSkeletonMatchesAChapter() = runComposeUiTest {
        val body = comicSeriesBody()
        setContent {
            TestHost(testGraph()) {
                val layout = shelfLayout(400.dp)
                Column(Modifier.width(400.dp)) {
                    ChapterSkeleton(layout.inset)
                    Box(Modifier.height(400.dp)) {
                        MediaGrid(layout) { shelfVolumes(body, layout, {}, null) }
                    }
                }
            }
        }
        assertArtBox("chapter-skeleton", "chapter-row")
    }
}
