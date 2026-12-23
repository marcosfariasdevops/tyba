package io.gitlab.marcosfariasdev.tyba.player

import android.app.Application
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException
import kotlin.test.assertContains
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith

@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class MediaUpstreamTest {
    private val source = mediaUpstream(RuntimeEnvironment.getApplication(), DefaultHttpDataSource.Factory()).createDataSource()

    @Test fun anAddressPastTheAppsNetworkIsRefused() {
        listOf("udp://127.0.0.1:0", "UDP://127.0.0.1:0", "rtmp://127.0.0.1/live").forEach { url ->
            val refusal = assertFailsWith<IOException>(url) { source.open(DataSpec(url.toUri())) }
            assertContains(refusal.message.orEmpty(), "does not go through the app's network")
        }
    }

    @Test fun inlineDataStillOpens() {
        source.open(DataSpec("data:text/plain,hi".toUri()))
        val bytes = ByteArray(2)
        source.read(bytes, 0, 2)
        source.close()
        assertContentEquals("hi".encodeToByteArray(), bytes)
    }
}
