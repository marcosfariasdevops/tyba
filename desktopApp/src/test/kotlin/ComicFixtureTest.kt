package io.gitlab.marcosfariasdev.tyba.desktop

import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.openRuntime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.chapterPages
import io.gitlab.marcosfariasdev.tyba.testing.AppFixture
import io.gitlab.marcosfariasdev.tyba.testing.Showcase
import io.gitlab.marcosfariasdev.tyba.testing.Thumbs
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.URI
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ComicFixtureTest {
    // why: the seeded fake-channel comic must open offline in a journey: every page URL a chapter returns is a local file of the size the bundle declares
    @Test fun seededComicPagesAreLocalImagesOfTheDeclaredSize() = runBlocking<Unit> {
        val work = Files.createTempDirectory("comic-fixture").toFile()
        val db = Room.databaseBuilder<TybaDatabase>(File(work, "t.db").path).setDriver(BundledSQLiteDriver()).setJournalMode(RoomDatabase.JournalMode.TRUNCATE).build()
        val f = AppFixture(db, newLibrary = { d, clock -> Library(d, clock = clock) })
        f.seed(Showcase(Thumbs(File(work, "thumbs"))).fixtureExtensions(File("../harness/fixtures"), File(work, "comic")))
        val chapters = listOf("cm1-c1", "cm1-c10.5", "cm2-c1")
        val seen = chapters.flatMap { f.library.chapterPages("fake-channel", it).images }
        assertTrue(seen.any { (it.width ?: 0) > (it.height ?: 0) }, "a wide double-page scan")
        assertTrue(seen.any { it.width == 800 && it.height == 12000 }, "a tall strip")
        seen.forEach { p ->
            val file = File(URI(p.url))
            val img = ImageIO.read(file)
            assertEquals(p.width to p.height, img.width to img.height, p.url)
        }
        f.close()
    }
}
