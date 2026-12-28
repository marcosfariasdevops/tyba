package io.gitlab.marcosfariasdev.tyba.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals

class DownloadNotificationTest {
    private fun row(title: String, rating: ContentRating) = DownloadEntry("s", title, ContentType.VIDEO, title, "u", kind = DownloadKind.MANUAL, createdAtMillis = 0, contentRating = rating)
    private val secret = row("Secret title", ContentRating.EROTICA)
    private val open = row("Open title", ContentRating.SAFE)

    @Test
    fun aBlurredDownloadIsCountedAndNotNamed() {
        val gate = ContentGate(sfwMode = true, style = SfwStyle.BLUR)
        assertEquals(DownloadTitle(1, null), downloadTitle(listOf(secret), gate))
        assertEquals(DownloadTitle(2, null), downloadTitle(listOf(secret, open), gate))
    }

    @Test
    fun aHiddenDownloadIsNeitherCountedNorNamed() {
        val gate = ContentGate(sfwMode = true, style = SfwStyle.HIDE)
        assertEquals(DownloadTitle(0, null), downloadTitle(listOf(secret), gate))
        assertEquals(DownloadTitle(1, "Open title"), downloadTitle(listOf(secret, open), gate))
    }

    @Test
    fun withSfwModeOffASingleDownloadIsNamed() {
        assertEquals(DownloadTitle(1, "Secret title"), downloadTitle(listOf(secret), ContentGate()))
        assertEquals(DownloadTitle(2, null), downloadTitle(listOf(secret, open), ContentGate()))
    }

    @Test
    fun theStatesEndOnceNothingIsPendingThoughTheGateNeverDoes() = runBlocking {
        val pending = MutableStateFlow(true)
        val states = downloadStates(MutableStateFlow(listOf(open)), pending, MutableStateFlow(false), MutableStateFlow(ContentGate()))
        withTimeout(5_000) {
            val collected = launch { states.toList() }
            yield()
            pending.value = false
            collected.join()
        }
    }
}
