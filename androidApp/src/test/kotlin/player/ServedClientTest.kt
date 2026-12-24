package io.gitlab.marcosfariasdev.tyba.player

import android.app.Application
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ArrivingFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ArrivingReader
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SocketFileServer
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.concurrent.thread
import kotlin.random.Random
import kotlin.test.assertContains
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private const val SIZE = 200_000

/** Media3's source over the app's file server, as the engine opens a file that is still arriving. */
@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ServedClientTest {
    private val bytes = Random(1629).nextBytes(SIZE)
    private val arrived = CompletableDeferred<Unit>()
    private val opened = mutableListOf<LongRange>()
    private val file = object : ArrivingFile {
        override val size = SIZE.toLong()

        override suspend fun open(range: LongRange): ArrivingReader {
            opened += range
            return object : ArrivingReader {
                override suspend fun read(position: Long, into: ByteArray): Int {
                    arrived.await()
                    val count = minOf(into.size, SIZE - position.toInt())
                    bytes.copyInto(into, 0, position.toInt(), position.toInt() + count)
                    return count
                }

                override fun close() {}
            }
        }
    }
    private val served = SocketFileServer().serve(file)
    private val source = mediaUpstream(RuntimeEnvironment.getApplication(), OkHttpDataSource.Factory(servedClient(served.origin))).createDataSource()

    @After fun close() {
        source.close()
        served.close()
    }

    private fun readFrom(position: Long): ByteArray {
        val length = source.open(DataSpec(served.url.toUri(), position, C.LENGTH_UNSET.toLong()))
        val out = ByteArray(length.toInt())
        var read = 0
        while (read < out.size) read += source.read(out, read, out.size - read)
        source.close()
        return out
    }

    @Test fun aSeekWaitsForItsBytes() {
        val from = SIZE - 70_000
        thread {
            Thread.sleep(200)
            arrived.complete(Unit)
        }
        assertContentEquals(bytes.copyOfRange(from, SIZE), readFrom(from.toLong()))
        assertContentEquals(bytes, readFrom(0))
        assertEquals(listOf(from.toLong() until SIZE, 0L until SIZE), opened)
    }

    // why: what the file names must not leave past the proxy, the DNS-over-HTTPS and the tunnel of the app (ADR 0009)
    @Test fun noOtherAddressOpens() {
        val other = SocketFileServer().serve(file)
        listOf(other.url, "https://h.example/a.ts", "${served.origin}.h.example/a.ts").forEach { url ->
            val refusal = assertFailsWith<HttpDataSource.HttpDataSourceException>(url) { source.open(DataSpec(url.toUri())) }
            assertContains(refusal.cause?.message.orEmpty(), "names another address")
        }
        assertEquals(emptyList(), opened)
        other.close()
    }
}
