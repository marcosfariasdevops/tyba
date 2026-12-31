package io.gitlab.marcosfariasdev.tyba.desktop

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DatabaseFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.coreModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.desktopDatabaseModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.decodeSubtitles
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.encodeSubtitles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toOkioPath
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class DataDirMarkerTest {
    @Test
    fun theMoveMarkerIsAppliedAndDeleted() = runBlocking {
        val root = Files.createTempDirectory("tyba-marker").toFile()
        val data = File(root, "new").also { it.mkdirs() }
        val old = File(root, "old")
        val koin = koinApplication {
            modules(
                coreModule,
                desktopDatabaseModule,
                module { single(DatabaseFile) { File(data, "tyba.db").toOkioPath() } },
            )
        }.koin
        val db = koin.get<TybaDatabase>()
        try {
            val dao = db.downloads()
            val moved = old.resolve("downloads/a.mp4").path
            val outside = File("${old.path}2/downloads/b.mp4").path
            dao.upsert(
                DownloadEntry(
                    source = "ext",
                    itemId = "a",
                    type = ContentType.VIDEO,
                    title = "A",
                    url = "https://e/a",
                    kind = DownloadKind.MANUAL,
                    status = DownloadStatus.DONE,
                    path = moved,
                    subtitlesJson = encodeSubtitles(listOf(Subtitle(old.resolve("downloads/a.en.vtt").path, "en"))),
                    createdAtMillis = 1,
                ),
            )
            dao.upsert(
                DownloadEntry(
                    source = "ext",
                    itemId = "b",
                    type = ContentType.VIDEO,
                    title = "B",
                    url = "https://e/b",
                    kind = DownloadKind.MANUAL,
                    status = DownloadStatus.DONE,
                    path = outside,
                    createdAtMillis = 1,
                ),
            )
            val marker = File(data, DATA_MOVE_MARKER)
            marker.writeText("${old.absolutePath}\n${data.absolutePath}\n", Charsets.UTF_8)

            remapMovedDownloads(db, data)

            val a = dao.get("ext", "a")!!
            assertEquals(data.resolve("downloads/a.mp4").path, a.path)
            assertEquals(listOf(Subtitle(data.resolve("downloads/a.en.vtt").path, "en")), decodeSubtitles(a.subtitlesJson))
            assertEquals(outside, dao.get("ext", "b")!!.path)
            assertFalse(marker.exists())
        } finally {
            koin.get<CoroutineScope>(BackgroundScope).cancel()
            db.close()
            koin.close()
            root.deleteRecursively()
        }
    }

    @Test
    fun aMarkerForAnotherFolderIsNotApplied() = runBlocking {
        val root = Files.createTempDirectory("tyba-marker").toFile()
        // why: a marker left in the legacy folder (the process died before the rename) names the target, not the folder in use
        val legacy = File(root, "legacy").also { it.mkdirs() }
        val target = File(root, "target")
        val koin = koinApplication {
            modules(
                coreModule,
                desktopDatabaseModule,
                module { single(DatabaseFile) { File(legacy, "tyba.db").toOkioPath() } },
            )
        }.koin
        val db = koin.get<TybaDatabase>()
        try {
            val dao = db.downloads()
            val stored = legacy.resolve("downloads/a.mp4").path
            dao.upsert(
                DownloadEntry(
                    source = "ext",
                    itemId = "a",
                    type = ContentType.VIDEO,
                    title = "A",
                    url = "https://e/a",
                    kind = DownloadKind.MANUAL,
                    status = DownloadStatus.DONE,
                    path = stored,
                    createdAtMillis = 1,
                ),
            )
            File(legacy, DATA_MOVE_MARKER).writeText("${legacy.absolutePath}\n${target.absolutePath}\n", Charsets.UTF_8)

            remapMovedDownloads(db, legacy)

            assertEquals(stored, dao.get("ext", "a")!!.path)
        } finally {
            koin.get<CoroutineScope>(BackgroundScope).cancel()
            db.close()
            koin.close()
            root.deleteRecursively()
        }
    }
}
