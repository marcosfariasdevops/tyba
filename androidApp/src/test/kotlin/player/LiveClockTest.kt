package io.gitlab.marcosfariasdev.tyba.player

import android.app.Application
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.util.SntpClient
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.OkHttpNetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MediaSource
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.io.encoding.Base64
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** Stands in for the request Media3's time client sends over UDP: keeps the host it would ask and gets no answer. */
@OptIn(UnstableApi::class)
@Implements(SntpClient::class)
internal class SilentTimeServer {
    companion object {
        val asked = CopyOnWriteArrayList<String>()

        @Suppress("unused") // why: Robolectric calls it by name in place of SntpClient's own
        @Implementation
        @JvmStatic
        fun loadNtpTimeOffsetMs(): Long {
            asked += SntpClient.getNtpHost()
            throw IOException("no time server")
        }
    }
}

private fun liveManifest(clock: String) = """
    <MPD xmlns="urn:mpeg:dash:schema:mpd:2011" type="dynamic" availabilityStartTime="2026-01-01T00:00:00Z" minBufferTime="PT2S" timeShiftBufferDepth="PT1M">
      $clock
      <Period id="1" start="PT0S">
        <AdaptationSet contentType="video" mimeType="video/mp4">
          <SegmentTemplate timescale="1" duration="4" startNumber="1" initialization="init.mp4" media="${'$'}Number${'$'}.m4s"/>
          <Representation id="v" bandwidth="1000000" codecs="avc1.64001f" width="1280" height="720"/>
        </AdaptationSet>
      </Period>
    </MPD>
""".trimIndent()

/** Where a live DASH stream gets the time from (#1669): never from a server the app's proxy and tunnel do not carry. */
@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, shadows = [SilentTimeServer::class], instrumentedPackages = ["androidx.media3.exoplayer.util"])
class LiveClockTest {
    /** The hosts Media3 asks for the time until the live window of a manifest with [clock] is known. */
    private fun hostsAskedFor(clock: String): List<String> {
        SilentTimeServer.asked.clear()
        val engine = Media3Engine(RuntimeEnvironment.getApplication(), AppNetwork(OkHttpNetworkEngine))
        try {
            val manifest = Base64.encode(liveManifest(clock).encodeToByteArray())
            engine.load(MediaSource(url = "data:application/dash+xml;base64,$manifest", kind = StreamKind.DASH, live = true, title = "Live"))
            val started = TimeSource.Monotonic.markNow()
            while (engine.exo.currentTimeline.let { it.isEmpty || it.getWindow(0, Timeline.Window()).isPlaceholder }) {
                check(started.elapsedNow() < 20.seconds) { "the live window never came: ${engine.exo.playerError}" }
                Thread.sleep(10)
                shadowOf(Looper.getMainLooper()).idle()
            }
        } finally {
            engine.release()
        }
        return SilentTimeServer.asked.toList()
    }

    @Test fun aManifestWithoutAClockAsksNoServerOffTheDevice() {
        assertEquals(listOf("127.0.0.1"), hostsAskedFor(clock = ""))
    }

    @Test fun aManifestThatNamesAnNtpServerAsksNoServerOffTheDevice() {
        listOf("2012", "2014").forEach { version ->
            assertEquals(listOf("127.0.0.1"), hostsAskedFor("""<UTCTiming schemeIdUri="urn:mpeg:dash:utc:ntp:$version" value="pool.ntp.org"/>"""), version)
        }
    }

    @Test fun aManifestWithItsOwnClockAsksForNoTime() {
        assertEquals(emptyList(), hostsAskedFor("""<UTCTiming schemeIdUri="urn:mpeg:dash:utc:direct:2014" value="2026-06-01T00:00:00Z"/>"""))
    }
}
