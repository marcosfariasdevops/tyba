package io.gitlab.marcosfariasdev.tyba.sharedlogic.reader

import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.children
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.deleteTree
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.exists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.mkdirs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.readText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.writeBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.fileUriPath
import io.gitlab.marcosfariasdev.tyba.sharedlogic.testZipBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.zipOf
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import okio.Buffer
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Where the bytes of a first entry with a name of five letters start in a zip. */
private const val LOCAL_HEADER = 35

/** #1650: a comic that is one zip file, which anyone may have made. */
class ComicArchiveTest {
    private val folder = (FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tyba-comic-${Random.nextLong().toULong()}").also { it.mkdirs() }
    private val pages = folder / "pages"

    @AfterTest fun clean() {
        folder.deleteTree()
    }

    private suspend fun unpack(bytes: ByteArray, limits: ComicLimits = ComicLimits()): List<String> {
        val archive = folder / "comic.cbz"
        archive.writeBytes(bytes)
        pages.deleteTree()
        pages.mkdirs()
        return unpackComic(archive, pages, limits)
    }

    /** What each page unpacked from [bytes] holds, in reading order. */
    private suspend fun read(bytes: ByteArray): List<String> = unpack(bytes).map { (pages / it).readText() }

    private suspend fun refusal(bytes: ByteArray, limits: ComicLimits = ComicLimits()): ComicRejection = assertFailsWith<ComicRejected> { unpack(bytes, limits) }.reason

    @Test fun pagesAreInNaturalOrder() = runTest {
        assertEquals(listOf("one", "two", "ten"), read(zipOf("page10.jpg" to "ten", "Page2.jpg" to "two", "page1.jpg" to "one")))
        assertEquals(listOf("001.jpg", "002.png", "003.webp"), unpack(zipOf("a1.jpg" to "", "a2.PNG" to "", "a3.webp" to "")))
    }

    @Test fun foldersAreReadOneAfterTheOther() = runTest {
        assertEquals(
            listOf("1/1", "1/12", "2/a/3", "10/1"),
            read(zipOf("Vol/ch10/1.jpg" to "10/1", "Vol/ch2/a/3.jpg" to "2/a/3", "Vol/ch1/12.jpg" to "1/12", "Vol/ch1/1.jpg" to "1/1")),
        )
    }

    @Test fun whatIsNoPictureIsLeftOut() = runTest {
        assertEquals(listOf("page"), read(zipOf("ComicInfo.xml" to "<a/>", "__MACOSX/._1.jpg" to "x", ".hidden/1.jpg" to "x", "._1.jpg" to "x", "Thumbs.db" to "x", "1.jpg" to "page")))
    }

    @Test fun aNameNeverBecomesAPath() = runTest {
        assertEquals(listOf("001.jpg", "002.png"), unpack(zipOf("../../escape.jpg" to "a", "/etc/page.png" to "b")).sorted())
        assertEquals(setOf("comic.cbz", "pages"), folder.children().map { it.name }.toSet())
        assertTrue(!(checkNotNull(folder.parent) / "escape.jpg").exists())
    }

    @Test fun aFileWithoutPagesOrThatIsNoZipIsRefused() = runTest {
        assertEquals(ComicRejection.EMPTY, refusal(zipOf("readme.txt" to "nothing")))
        assertEquals(ComicRejection.BROKEN, refusal(ByteArray(0)))
        assertEquals(ComicRejection.BROKEN, refusal("not a zip at all".encodeToByteArray()))
        val whole = testZipBytes(listOf("1.jpg" to Random(1).nextBytes(4_000)))
        assertEquals(ComicRejection.BROKEN, refusal(whole.copyOf(whole.size / 2)))
        // why: the list of entries is at the end, so damage where a page starts is found while it unpacks
        assertEquals(ComicRejection.BROKEN, refusal(whole.copyOf().also { it.fill(-1, LOCAL_HEADER, LOCAL_HEADER + 20) }))
    }

    @Test fun whatIsPastALimitIsRefused() = runTest {
        val bomb = testZipBytes(List(3) { "$it.jpg" to ByteArray(100_000) })
        assertEquals(3, unpack(bomb).size)
        assertEquals(ComicRejection.TOO_LARGE, refusal(bomb, ComicLimits(unpacked = 250_000)))
        assertEquals(ComicRejection.TOO_LARGE, refusal(bomb, ComicLimits(page = 99_999)))
        assertEquals(ComicRejection.TOO_LARGE, refusal(bomb, ComicLimits(entries = 2)))
        assertEquals(ComicRejection.TOO_LARGE, refusal(bomb, ComicLimits(file = bomb.size - 1L)))
        assertEquals(3, unpack(bomb, ComicLimits(bomb.size.toLong(), 3, 100_000, 300_000)).size)
    }

    @Test fun aListOfFilesThatFillsTheMemoryIsRefused() = runTest {
        val deep = zipOf("${"a/".repeat(500)}1.jpg" to "x", "2.jpg" to "y")
        assertEquals(2, unpack(deep).size)
        assertEquals(ComicRejection.TOO_LARGE, refusal(deep, ComicLimits(folders = 499)))
        assertEquals(ComicRejection.TOO_LARGE, refusal(deep, ComicLimits(list = 1_000)))
        assertEquals(2, unpack(deep, ComicLimits(folders = 500, list = deep.size.toLong())).size)
        val backslashes = zipOf("${"a\\".repeat(500)}1.jpg" to "x")
        assertEquals(ComicRejection.TOO_LARGE, refusal(backslashes, ComicLimits(folders = 499)))
    }

    @Test fun aNameOfTooManyFoldersInsideEachOtherIsRefused() = runTest {
        assertEquals(1, unpack(zipOf("${"a/".repeat(1_000)}1.jpg" to "x")).size)
        assertEquals(ComicRejection.TOO_LARGE, refusal(zipOf("${"a/".repeat(8_000)}1.jpg" to "x")))
    }

    // why: Okio does not look for a wide end there, so a file could show one list to the check and another to Okio
    @Test fun aWideEndAnnouncedByTheFirstByteIsNotFollowed() {
        folder.mkdirs()
        val name = "a/1.jpg"
        val bytes = Buffer()
            .writeIntLe(0x07064b50).writeIntLe(0).writeLongLe(42).writeIntLe(1)
            .writeIntLe(0x06054b50).writeIntLe(0).writeShortLe(1).writeShortLe(1).writeIntLe(46 + name.length).writeIntLe(98).writeShortLe(56 + 46 + name.length)
            .writeIntLe(0x06064b50).write(ByteArray(44)).writeLongLe(98)
            .writeIntLe(0x02014b50).write(ByteArray(24)).writeShortLe(name.length).write(ByteArray(16)).writeUtf8(name)
        val archive = folder / "two-lists.cbz"
        archive.writeBytes(bytes.readByteArray())
        assertEquals(1, zipDirectory(archive) { false }.entries)
    }

    @Test fun theListIsReadAsTheFileHasIt() {
        folder.mkdirs()
        val archive = folder / "list.cbz"
        archive.writeBytes(zipOf("a/b/1.jpg" to "x", "2.jpg" to "y"))
        val list = zipDirectory(archive) { false }
        assertEquals(2, list.entries)
        assertEquals(2, list.folders)
        assertTrue(list.bytes >= 2 * 46 + "a/b/1.jpg2.jpg".length)
    }

    @Test fun numbersOfAnyLengthCompareByValue() {
        val digits = "9".repeat(40)
        assertEquals(listOf("a", "a2", "a02b", "a10", "a$digits", "b"), listOf("b", "a$digits", "a10", "a", "a02b", "a2").sortedWith(::compareNaturally))
    }

    private class Whole(private val bytes: ByteArray, override val size: Long = bytes.size.toLong()) : SourceFile {
        override val detail: Detail? = null
        override val extension: String = COMIC_ARCHIVE
        override val mayBeKept: Boolean = true
        var saves = 0

        override suspend fun save(into: Path, onProgress: (done: Long) -> Unit) {
            saves++
            onProgress(size / 2)
            into.writeBytes(bytes)
            onProgress(size)
        }
    }

    private fun archives(now: Long = 0, io: CoroutineDispatcher = Dispatchers.Unconfined) = ComicArchives(folder, io, { now })

    @Test fun anOpenedChapterGoesWhenItCloses() = runTest {
        val file = Whole(zipOf("1.jpg" to "one", "2.jpg" to "two"))
        val told = mutableListOf<Pair<Long, Long>>()
        val opened = archives().open(file) { done, total -> told += done to total }
        assertEquals(listOf(file.size / 2 to file.size, file.size to file.size), told)
        val paths = opened.pages.images.map { fileUriPath(it.url).toPath() }
        assertEquals(listOf("one", "two"), paths.map { it.readText() })
        assertEquals(2, checkNotNull(paths.first().parent).children().size)
        opened.close()
        assertEquals(emptyList(), (folder / "chapters").children())
    }

    @Test fun aRefusedChapterLeavesNothing() = runTest {
        assertFailsWith<ComicRejected> { archives().open(Whole("no zip".encodeToByteArray())) { _, _ -> } }
        assertEquals(emptyList(), (folder / "chapters").children())
        val huge = Whole(ByteArray(1), Long.MAX_VALUE)
        assertEquals(ComicRejection.TOO_LARGE, assertFailsWith<ComicRejected> { archives().open(huge) { _, _ -> } }.reason)
        assertEquals(0, huge.saves)
    }

    @Test fun whatACrashLeftGoesAndAnOpenChapterStays() = runTest {
        val opened = archives().open(Whole(zipOf("1.jpg" to "one"))) { _, _ -> }
        archives(now = 0).prune()
        assertTrue(fileUriPath(opened.pages.images.single().url).toPath().exists())
        archives(now = Long.MAX_VALUE).prune()
        assertEquals(emptyList(), (folder / "chapters").children())
    }
}
