package io.gitlab.marcosfariasdev.tyba.player

import android.app.Application
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import io.gitlab.marcosfariasdev.tyba.R
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.OkHttpNetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MediaSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.PlayingTitle
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What the media notification and the lock screen say of what plays while the content gate blurs or hides it (docs/ui.md, "SFW toggle"). */
@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class MediaSessionNameTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val secret = PlayItem("s", "v", ContentType.VIDEO, "Secret title", "https://e/v", "c", "Secret creator", "https://e/cover.jpg", contentRating = ContentRating.EROTICA)
    private val open = ContentGate(max = ContentRating.PORNOGRAPHIC)

    private fun engine(block: Media3Engine.() -> Unit) = Media3Engine(app, AppNetwork(OkHttpNetworkEngine)).run {
        try {
            block()
        } finally {
            release()
        }
    }

    private fun Media3Engine.start(item: PlayItem) {
        load(MediaSource("file:///none.mp4", StreamKind.PROGRESSIVE, title = item.title, artist = item.creatorName, artworkUrl = item.thumbnail, startMillis = 1_500, item = item))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun Media3Engine.assertNamed() {
        val said = sessionPlayer.mediaMetadata
        assertEquals("Secret title", said.title.toString())
        assertEquals("Secret creator", said.artist.toString())
        assertEquals("https://e/cover.jpg", said.artworkUri.toString())
    }

    private fun Media3Engine.assertMasked() {
        val said = sessionPlayer.mediaMetadata
        assertEquals(app.getString(R.string.app_name), said.title.toString())
        assertEquals(app.getString(R.string.app_name), said.displayTitle.toString())
        assertNull(said.artworkUri)
        // why: a value that is not set lets the tags inside the file through, which name it too
        for (tag in listOf(said.artist, said.albumTitle, said.albumArtist, said.subtitle, said.description, said.writer, said.composer, said.conductor, said.discSubtitle, said.genre, said.station)) assertEquals("", tag?.toString())
        assertEquals(0, said.artworkData?.size)
    }

    @Test fun anItemIsNamedWithSfwModeOff() = engine {
        follow(open, NowPlaying(secret))
        start(secret)
        assertNamed()
    }

    @Test fun aBlurredOrHiddenItemIsNotNamed() {
        for (style in SfwStyle.entries) {
            engine {
                follow(open.copy(sfwMode = true, style = style), NowPlaying(secret))
                start(secret)
                assertMasked()
            }
        }
    }

    @Test fun aTranslatedTitleIsMaskedTooAndIsBackWithSfwModeOff() = engine {
        val now = NowPlaying(secret)
        val translation = PlayingTitle("Secret title", "Translated secret")
        follow(open.copy(sfwMode = true), now)
        start(secret)
        showTitle(translation)
        assertMasked()
        follow(open, now)
        assertEquals("Translated secret", sessionPlayer.mediaMetadata.title.toString())
        follow(open.copy(sfwMode = true), now)
        assertMasked()
        // it may also come while the item is masked, or change there
        showTitle(null)
        assertMasked()
        showTitle(translation)
        assertMasked()
    }

    @Test fun nothingIsNamedBeforeTheGateIsKnown() = engine {
        start(secret)
        assertMasked()
        follow(open, NowPlaying(secret))
        assertNamed()
    }

    @Test fun turningSfwModeOnAndOffWhileItPlaysDoesNotLoadItAgain() = engine {
        val now = NowPlaying(secret)
        follow(open, now)
        start(secret)
        follow(open.copy(sfwMode = true), now)
        shadowOf(Looper.getMainLooper()).idle()
        assertMasked()
        assertEquals(1_500, exo.currentPosition)
        follow(open, now)
        assertNamed()
        assertEquals(1, exo.mediaItemCount)
    }

    @Test fun theRatingOfALateDetailCountsAlsoWhileTheNextItemLoads() = engine {
        val unrated = secret.copy(contentRating = null)
        val gate = open.copy(sfwMode = true)
        follow(gate, NowPlaying(unrated))
        start(unrated)
        assertNamed()
        follow(gate, NowPlaying(unrated, detail = Detail(Item("v", ContentType.VIDEO, "Secret title", "https://e/v", contentRating = ContentRating.EROTICA))))
        assertMasked()
        follow(gate, NowPlaying(PlayItem("s", "next", ContentType.VIDEO, "Next", "https://e/next")))
        assertMasked()
    }
}
