package io.gitlab.marcosfariasdev.tyba

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What another app shares as a `.torrent` file (docs/torrents.md): its provider is a stranger's code, and nothing it throws may reach the app. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class OpenedTorrentTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val uri = Uri.parse("content://$AUTHORITY/1")

    private fun share(answer: Shared) {
        shared = answer
        Robolectric.setupContentProvider(SharedFiles::class.java, AUTHORITY)
    }

    @Test fun aFileIsReadWithItsName() {
        val file = File(app.cacheDir, "tide").apply { writeText("d4:infoe") }
        share(Shared({ "tide.torrent" }, { file }))
        val opened = app.contentResolver.torrentFile(uri)
        assertEquals("tide.torrent", opened.name)
        assertEquals("d4:infoe", opened.bytes?.utf8())
    }

    @Test fun whateverTheOtherAppThrowsOnlyMakesAFileThatCannotBeOpened() {
        for (thrown in listOf(UnsupportedOperationException("a"), IllegalStateException("b"), NullPointerException("c"), IllegalArgumentException("d"), SecurityException("e"))) {
            share(Shared({ throw thrown }, { throw thrown }))
            val opened = app.contentResolver.torrentFile(uri)
            assertEquals(".torrent", opened.name)
            assertNull(opened.bytes)
        }
    }

    private class Shared(val name: () -> String, val file: () -> File)

    class SharedFiles : ContentProvider() {
        override fun onCreate(): Boolean = true
        override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?): Cursor = MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply { addRow(arrayOf(shared.name())) }
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor = ParcelFileDescriptor.open(shared.file(), ParcelFileDescriptor.MODE_READ_ONLY)
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?): Int = 0
    }

    private companion object {
        const val AUTHORITY = "a.stranger"

        // why: Android makes the provider itself, so what it answers cannot be passed to it
        lateinit var shared: Shared
    }
}
