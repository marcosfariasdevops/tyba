package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import okio.Path.Companion.toOkioPath
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class IndexFilesTest {
    private fun folder(index: String, text: String?): okio.Path {
        val dir = Files.createTempDirectory("index").toFile().also { it.deleteOnExit() }
        if (text != null) File(dir, index).writeText(text)
        return dir.toOkioPath()
    }

    private fun folderWithADirectoryAsIndex(index: String): okio.Path = folder(index, null).also { File(it.toFile(), index).mkdirs() }

    @Test fun aChapterIndexThatCannotBeReadOrDecodedIsAbsent() {
        assertNotNull(readChapterIndex(folder(CHAPTER_INDEX, """{"pages":[]}""")))
        assertNull(readChapterIndex(folder(CHAPTER_INDEX, null)), "no file")
        assertNull(readChapterIndex(folderWithADirectoryAsIndex(CHAPTER_INDEX)), "a folder where the file should be")
        assertNull(readChapterIndex(folder(CHAPTER_INDEX, "not json")))
        assertNull(readChapterIndex(folder(CHAPTER_INDEX, """{"pages":"x"}""")), "another shape")
    }

    @Test fun aBookIndexThatCannotBeReadOrDecodedIsAbsent() {
        assertNotNull(readBookIndex(folder(BOOK_INDEX, "{}")))
        assertNull(readBookIndex(folder(BOOK_INDEX, null)), "no file")
        assertNull(readBookIndex(folderWithADirectoryAsIndex(BOOK_INDEX)), "a folder where the file should be")
        assertNull(readBookIndex(folder(BOOK_INDEX, "not json")))
        assertNull(readBookIndex(folder(BOOK_INDEX, """{"images":"x"}""")), "another shape")
    }

    @Test fun anAudiobookIndexThatCannotBeReadOrDecodedIsAbsent() {
        assertNotNull(readAudiobookIndex(folder(AUDIOBOOK_INDEX, """{"parts":[]}""")))
        assertNull(readAudiobookIndex(folder(AUDIOBOOK_INDEX, null)), "no file")
        assertNull(readAudiobookIndex(folderWithADirectoryAsIndex(AUDIOBOOK_INDEX)), "a folder where the file should be")
        assertNull(readAudiobookIndex(folder(AUDIOBOOK_INDEX, "not json")))
        assertNull(readAudiobookIndex(folder(AUDIOBOOK_INDEX, """{"parts":7}""")), "another shape")
    }
}
