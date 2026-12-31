package io.gitlab.marcosfariasdev.tyba.book

import android.app.Application
import android.app.Notification
import io.gitlab.marcosfariasdev.tyba.R
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookDocument
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What the read-aloud notification says of a book the content gate blurs or hides (docs/ui.md, "SFW toggle"). */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class BookSpeechNotificationTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val open = ContentGate(max = ContentRating.PORNOGRAPHIC)
    private val book = PlayItem("s", "b", ContentType.BOOK, "Secret book", "https://e/b", contentRating = ContentRating.EROTICA)
    private val request = SpeechRequest(BookDocument("Secret book", chapters = emptyList()), "Secret book", book, 0)

    @Test fun itNamesTheBookOnlyWhileTheGateShowsIt() {
        assertTrue(request.mayBeNamed(open))
        for (style in SfwStyle.entries) assertFalse(request.mayBeNamed(open.copy(sfwMode = true, style = style)), "$style")
        assertFalse(request.mayBeNamed(null), "the gate is not known yet")
    }

    @Test fun aMaskedBookIsInNoLineOfTheNotification() {
        // why: only its context is needed, so the service is never started
        val notification = BookSpeechNotification(Robolectric.buildService(BookSpeechService::class.java).get())
        try {
            assertEquals(listOf("Secret book", app.getString(R.string.book_speech_title)), notification.build(request, named = true, starting = false, paused = false).lines())
            assertEquals(listOf(app.getString(R.string.book_speech_title), null), notification.build(request, named = false, starting = false, paused = false).lines())
        } finally {
            notification.close()
        }
    }

    private fun Notification.lines() = listOf(Notification.EXTRA_TITLE, Notification.EXTRA_TEXT).map { extras.getCharSequence(it)?.toString() }
}
