package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DownloadPathsTest {
    private fun row(
        id: String,
        path: String? = null,
        subtitles: List<Subtitle> = emptyList(),
    ) = DownloadEntry(
        source = "ext",
        itemId = id,
        type = ContentType.VIDEO,
        title = "Title $id",
        url = "https://e/$id",
        kind = DownloadKind.MANUAL,
        status = DownloadStatus.DONE,
        path = path,
        subtitlesJson = encodeSubtitles(subtitles),
        createdAtMillis = 1,
    )

    @Test fun remapUnderOnlyMatchesDirectoryPrefix() {
        assertEquals("/new/downloads/a.mp4", remapUnder("/old/downloads/a.mp4", "/old", "/new"))
        assertEquals("/new/x", remapUnder("/old/x", "/old", "/new"))
        assertEquals("/new/downloads/a.mp4", remapUnder("/old/downloads/a.mp4", "/old/", "/new/"))
        assertNull(remapUnder("/old2/downloads/a.mp4", "/old", "/new"))
        assertNull(remapUnder("/other/file", "/old", "/new"))
        assertNull(remapUnder("/old", "/old", "/new"))
    }

    @Test fun remapRewritesDownloadChapterAndSubtitlePathsUnderTheOldRootOnly() = runTest {
        val db = Room.inMemoryDatabaseBuilder<TybaDatabase>().setDriver(BundledSQLiteDriver()).build()
        try {
            val dao = db.downloads()
            dao.upsert(row("video", "/old/downloads/a.mp4", listOf(Subtitle("/old/downloads/a.en.vtt", "en"), Subtitle("https://e/sub.vtt", "pt"))))
            dao.upsert(row("chapter", "/old/downloads/Chapter [123]/"))
            dao.upsert(row("outside", "/old2/downloads/b.mp4", listOf(Subtitle("/old2/downloads/b.vtt", "en"))))
            dao.upsert(row("remote", "https://e/v.mp4"))

            remapDownloadPaths(db, "/old", "/new")

            val video = dao.get("ext", "video")!!
            assertEquals("/new/downloads/a.mp4", video.path)
            assertEquals(
                listOf(Subtitle("/new/downloads/a.en.vtt", "en"), Subtitle("https://e/sub.vtt", "pt")),
                decodeSubtitles(video.subtitlesJson),
            )
            assertEquals("/new/downloads/Chapter [123]/", dao.get("ext", "chapter")!!.path)
            assertEquals("/old2/downloads/b.mp4", dao.get("ext", "outside")!!.path)
            assertEquals(listOf(Subtitle("/old2/downloads/b.vtt", "en")), decodeSubtitles(dao.get("ext", "outside")!!.subtitlesJson))
            assertEquals("https://e/v.mp4", dao.get("ext", "remote")!!.path)
        } finally {
            db.close()
        }
    }

    @Test fun remapIsIdempotent() = runTest {
        val db = Room.inMemoryDatabaseBuilder<TybaDatabase>().setDriver(BundledSQLiteDriver()).build()
        try {
            val dao = db.downloads()
            dao.upsert(row("video", "/old/downloads/a.mp4", listOf(Subtitle("/old/downloads/a.en.vtt", "en"))))

            remapDownloadPaths(db, "/old", "/new")
            val once = dao.get("ext", "video")!!
            remapDownloadPaths(db, "/old", "/new")
            val twice = dao.get("ext", "video")!!

            assertEquals("/new/downloads/a.mp4", twice.path)
            assertEquals(listOf(Subtitle("/new/downloads/a.en.vtt", "en")), decodeSubtitles(twice.subtitlesJson))
            assertEquals(once, twice)
        } finally {
            db.close()
        }
    }
}
