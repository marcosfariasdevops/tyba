package io.gitlab.marcosfariasdev.tyba.player

import android.app.Application
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ArrivingFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ArrivingReader
import kotlinx.coroutines.CompletableDeferred
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlin.random.Random
import kotlin.test.assertContains
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

private const val SIZE = 200_000

/** Media3's source over a file that is still arriving, as the engine opens it. */
@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ServedDataSourceTest {
    private val bytes = Random(1629).nextBytes(SIZE)
    private val arrived = CompletableDeferred<Unit>()
    private val waiting = CountDownLatch(1)
    private val opened = mutableListOf<LongRange>()
    private var closed = 0
    private var reads = 0
    private val files = Media3Files()
    private val served = files.serve(object : ArrivingFile {
        override val size = SIZE.toLong()

        override suspend fun open(range: LongRange): ArrivingReader {
            opened += range
            return object : ArrivingReader {
                override suspend fun read(position: Long, into: ByteArray): Int {
                    reads++
                    waiting.countDown()
                    arrived.await()
                    val count = minOf(into.size, SIZE - position.toInt())
                    bytes.copyInto(into, 0, position.toInt(), position.toInt() + count)
                    return count
                }

                override fun close() {
                    closed++
                }
            }
        }
    })

    private fun source(): DataSource = mediaUpstream(RuntimeEnvironment.getApplication()) { ServedDataSource(files) }.createDataSource()

    private fun readFrom(position: Long): ByteArray {
        val source = source()
        val out = ByteArray(source.open(DataSpec(served.url.toUri(), position, C.LENGTH_UNSET.toLong())).toInt())
        var read = 0
        while (read < out.size) read += source.read(out, read, out.size - read)
        assertEquals(C.RESULT_END_OF_INPUT, source.read(ByteArray(1), 0, 1))
        source.close()
        return out
    }

    /** What a read that waits for its bytes throws once [end] ran. */
    private fun endOfAWait(end: (Thread) -> Unit): Throwable? {
        val failure = AtomicReference<Throwable>()
        val reading = thread {
            val source = source()
            failure.set(runCatching { source.open(DataSpec(served.url.toUri())).also { source.read(ByteArray(10), 0, 10) } }.exceptionOrNull())
            source.close()
        }
        assertTrue(waiting.await(10, TimeUnit.SECONDS))
        end(reading)
        reading.join(10_000)
        assertEquals(1, closed)
        return failure.get()
    }

    @Test fun aSeekAsksForItsBytesAndWaitsForThem() {
        val from = SIZE - 70_000
        thread {
            waiting.await()
            arrived.complete(Unit)
        }
        assertContentEquals(bytes.copyOfRange(from, SIZE), readFrom(from.toLong()))
        assertContentEquals(bytes, readFrom(0))
        assertEquals(listOf(from.toLong() until SIZE, 0L until SIZE), opened)
        assertEquals(2, closed)
    }

    @Test fun smallReadsShareOneReadOfTheFile() {
        arrived.complete(Unit)
        val source = source()
        source.open(DataSpec(served.url.toUri()))
        val out = ByteArray(1000)
        for (at in out.indices) assertEquals(1, source.read(out, at, 1))
        source.close()
        assertContentEquals(bytes.copyOf(1000), out)
        assertEquals(1, reads)
    }

    // why: Media3 interrupts the thread that loads when the user seeks, and waits for it before it loads from the new place
    @Test fun aSeekEndsTheReadItReplaces() {
        assertIs<InterruptedIOException>(endOfAWait { it.interrupt() })
    }

    @Test fun aFileThatIsNoLongerServedEndsItsReadsAndItsAddress() {
        assertContains(endOfAWait { served.close() }?.message.orEmpty(), "no longer served")
        assertFailsWith<IOException> { source().open(DataSpec(served.url.toUri())) }
    }

    // why: what the file names must not leave past the proxy, the DNS-over-HTTPS and the tunnel of the app (ADR 0009)
    @Test fun noOtherAddressOpens() {
        listOf("https://h.example/a.ts", "http://127.0.0.1:1/a", "${files.origin}/other", "${served.url}/a").forEach { url ->
            val refusal = assertFailsWith<IOException>(url) { source().open(DataSpec(url.toUri())) }
            assertContains(refusal.message.orEmpty(), "not a file this app serves")
        }
        assertEquals(emptyList(), opened)
    }
}
